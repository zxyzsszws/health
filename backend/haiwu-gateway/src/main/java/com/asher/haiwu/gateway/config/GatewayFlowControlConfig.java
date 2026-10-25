package com.asher.haiwu.gateway.config;

import com.alibaba.csp.sentinel.adapter.gateway.common.rule.GatewayFlowRule;
import com.alibaba.csp.sentinel.adapter.gateway.common.rule.GatewayRuleManager;
import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.BlockRequestHandler;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.gateway.filter.TraceIdSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * P5 · 网关流控（后端完整路线 §P5「Sentinel 1.8.6：网关流控 + 商品详情热点参数限流」）。
 *
 * <p>规则**代码装载**，不以 dashboard 为配置源：本地用的 {@code bladex/sentinel-dashboard}
 * 不是官方镜像，规则在它那里只进内存、重启即丢，把它当事实源会让「阈值」变成不可复现的环境状态。
 * 阈值全部做成配置项（{@code haiwu.gateway.flow.*}），上线要调由 Nacos 覆盖同一批 key。
 *
 * <p>资源名按 SCG 适配器约定取 **route id**（application.yml 里那五条），逐路由一个 QPS。
 * 这是最粗也最稳的一层：单个下游被打死时不会顺着网关把其他域一起拖下去。
 * 商品详情的**热点参数限流**落在 haiwu-shop 侧（参数在服务自己手里，见 {@code ProductFlowControlConfig}）。
 *
 * <p>被限流的响应走统一包（§1.3）：{@code code=429} 且真实 HTTP 429——R1 明确
 * 「非 200 只留给网关/基础设施故障（连接失败、502、429 限流）」，限流正是这一类。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class GatewayFlowControlConfig {

    /**
     * 详情是匿名读、首页会并发打，限它等于限首页可用性，所以 shop 路由给的是**写链路**口径；
     * 下单默认 50 QPS 已远高于本地验收量级。
     */
    @Value("${haiwu.gateway.flow.default-qps:100}")
    private double defaultQps;

    @Value("${haiwu.gateway.flow.shop-qps:50}")
    private double shopQps;

    @Value("${haiwu.gateway.flow.enabled:true}")
    private boolean enabled;

    /**
     * 装载逐路由 QPS 规则。
     *
     * <p>在 bean 构造期一次性装载而不是监听 {@code RefreshRoutesEvent}：路由表是本仓库的静态配置，
     * 没有运行时增删路由的场景，接事件要多维护一份去重，收益为零。
     */
    @Bean
    public GatewayRuleLoader gatewayRuleLoader(RouteDefinitionLocator routeLocator) {
        return new GatewayRuleLoader(routeLocator);
    }

    /** 限流响应：统一包 + 真实 429 + traceId，业务代码不需要再接一遍。 */
    @Bean
    public BlockRequestHandler blockRequestHandler(ObjectMapper objectMapper, TraceIdSupport traceIdSupport) {
        return (exchange, throwable) -> {
            ApiResponse<Void> body = ApiResponse.fail(ErrorCode.TOO_MANY_REQUESTS);
            // 429 是最需要链路号的一类响应（用户会拿着它来问「为什么被拦」）。
            // 取值交给 TraceIdSupport：这里已在 observation 作用域内，
            // 拿到的就是 Zipkin 里能查到的 trace id；取不到才退回 attribute。
            body.setTraceId(traceIdSupport.resolve(exchange));
            log.info("网关限流命中 path={} err={}", exchange.getRequest().getURI().getPath(),
                throwable == null ? "-" : throwable.getClass().getSimpleName());
            return ServerResponse.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(toBytes(objectMapper, body));
        };
    }

    private static byte[] toBytes(ObjectMapper objectMapper, ApiResponse<Void> body) {
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (Exception e) {
            // 限流分支不能再抛一次：手写一个最小可用包，至少让客户端拿到 429 而不是空 500
            return ("{\"code\":429,\"message\":\"请求过于频繁，请稍后再试\",\"data\":null}")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** 规则装载器：构造即注册，dashboard 在不在都不影响这条链路生效。 */
    class GatewayRuleLoader {
        GatewayRuleLoader(RouteDefinitionLocator routeLocator) {
            if (!enabled) {
                log.warn("haiwu.gateway.flow.enabled=false，网关流控未装载（只用于本地排障）");
                return;
            }
            List<String> routeIds = routeLocator.getRouteDefinitions()
                .map(definition -> definition.getId())
                .toStream()
                .toList();
            if (routeIds.isEmpty()) {
                log.error("网关流控装载失败：路由表为空，检查 spring.cloud.gateway.routes");
                return;
            }
            Set<GatewayFlowRule> rules = new HashSet<>();
            for (String routeId : routeIds) {
                double qps = routeId.contains("shop") ? shopQps : defaultQps;
                rules.add(new GatewayFlowRule(routeId).setCount(qps).setIntervalSec(1));
            }
            GatewayRuleManager.loadRules(rules);
            log.info("网关流控规则装载完成 routes={} defaultQps={} shopQps={}",
                routeIds, defaultQps, shopQps);
        }
    }
}
