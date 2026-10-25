package com.asher.haiwu.shop.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * P5 · 商品详情热点参数限流（后端完整路线 §P5「Sentinel 1.8.6：商品详情热点参数限流」）。
 *
 * <p>网关那层是按 route 的粗 QPS（{@code GatewayFlowControlConfig}），挡的是「整条 shop 路由被打爆」。
 * 本类挡的是**单个爆款商品**被刷：详情读按 {@code productId}（参数索引 0）限流，
 * 一个 SKU 火了自己把数据库连接吃满，不该连累同一秒里别人家的详情页。
 *
 * <p>规则同样代码装载、阈值走配置项（{@code haiwu.flow.product-detail-qps}），
 * dashboard 只观测——理由与网关一致：bladex 镜像规则不落盘，当配置源会让阈值不可复现。
 *
 * <p>{@code ParamFlowRule} 的参数类型 {@code Long} 要和被拦截方法的一致；
 * {@code resource} 名字必须与 {@code ProductController#detail} 上 {@code @SentinelResource}
 * 的 value 完全相同，差一个字符规则就匹配不到（Sentinel 按资源名查规则，不按注解签名反查）。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "haiwu.flow", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ProductFlowControlConfig {

    /** 与 {@code @SentinelResource(value = ...)} 同一个常量，两处引用同一个值防止漂移。 */
    public static final String PRODUCT_DETAIL_RESOURCE = "shop:product:detail";

    private final HaiwuShopProperties properties;

    @PostConstruct
    public void loadRules() {
        double qps = properties.getFlow().getProductDetailQps();
        ParamFlowRule rule = new ParamFlowRule(PRODUCT_DETAIL_RESOURCE)
            .setParamIdx(0)
            .setGrade(RuleConstant.FLOW_GRADE_QPS)
            .setCount(qps)
            // 参数级流控的统计窗口（键名是 durationInSec，没有 setDuration）。
            // 取 1 秒与网关口径一致，别让详情限流用分钟窗——响应慢、限不准。
            .setDurationInSec(1);
        // 空 exceptions：所有 productId 用同一个阈值。将来要「首页推荐位那几个爆款单独放宽」
        // 就往 items 里加 ParamFlowItem(count + 具体 value)，接口已经在这，不改逻辑。
        rule.setParamFlowItemList(new ArrayList<ParamFlowItem>());
        ParamFlowRuleManager.loadRules(List.of(rule));
        log.info("商品详情热点参数限流规则装载完成 resource={} qps={}", PRODUCT_DETAIL_RESOURCE, qps);
    }
}
