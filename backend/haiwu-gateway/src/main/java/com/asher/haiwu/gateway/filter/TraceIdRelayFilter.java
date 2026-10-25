package com.asher.haiwu.gateway.filter;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * P5 · 网关是整条链路 traceId 的源头（API接口文档.md R2 / §1.3）。
 *
 * <p>做三件事，顺序即口径：
 * <ol>
 *   <li><b>定 id</b>：取值规则全部交给 {@link TraceIdSupport}（当前 span 优先）；</li>
 *   <li><b>往下传</b>：把定下来的值写进入站请求头，下游 {@code TraceIdFilter} 直接续用；</li>
 *   <li><b>往回报</b>：写响应头 {@code X-Trace-Id}（CORS 已 expose，前端读得到，R2 要求
 *       错误提示必须展示它），并记进 exchange attribute 供 {@link AuthGlobalFilter}
 *       与 429 block handler 取。</li>
 * </ol>
 *
 * <p><b>为什么整段包在 {@link Mono#deferContextual}</b>：本类是 {@link WebFilter}，
 * {@code filter} 方法在 Reactor **组装**阶段被调用，此时 Micrometer 的 span 还没挂到
 * ThreadLocal（observation 的作用域是在订阅与信号处理时激活的），
 * {@code tracer.currentSpan()} 必为 null —— 早先就是在这里退化成自造 UUID，
 * 于是「响应里的 traceId 在 Zipkin 查不到（404）」，恰好是 P5 退出标准要验的那条。
 * {@code deferContextual} 把取值推迟到**订阅时**，此时 span 已就绪，取到的是
 * Zipkin 里那个 id；顺带还能从 Reactor Context 读到 trace 上下文，作为 ThreadLocal 的兜底。
 *
 * <p>用 {@code put} 而不是 {@code add}：SCG 会把下游响应的 {@code X-Trace-Id} 也并进来，
 * {@code add} 会得到「两个值逗号拼接」，前端与验收脚本都会读错。{@code put} 直接覆盖。
 */
@Slf4j
@Component
public class TraceIdRelayFilter implements WebFilter, Ordered {

    public static final String HEADER_TRACE_ID = TraceIdSupport.HEADER_TRACE_ID;

    /** exchange attribute 键：reject / block 分支从这里取，响应已提交时也不依赖 ThreadLocal。 */
    public static final String ATTRIBUTE_TRACE_ID = TraceIdSupport.ATTRIBUTE_TRACE_ID;

    private final TraceIdSupport traceIdSupport;

    public TraceIdRelayFilter(TraceIdSupport traceIdSupport) {
        this.traceIdSupport = traceIdSupport;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return Mono.deferContextual(contextView -> {
            // 订阅时取值：span 已建立，attribute 里落的是与 Zipkin 一致的那个 id。
            // 后面的 AuthGlobalFilter（401）与 Sentinel block handler（429）都读这个 attribute，
            // 因此三处出口天然同一个号，不会出现「头对得上、包对不上」。
            String traceId = traceIdSupport.resolve(exchange);
            if (log.isDebugEnabled()) {
                log.debug("traceId 落定 path={} traceId={}", exchange.getRequest().getURI().getPath(), traceId);
            }
            ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(HEADER_TRACE_ID);
                    headers.add(HEADER_TRACE_ID, traceId);
                })
                .build();
            // 响应提交前再定一次：正常转发路径到这里 span 仍然在，取到的值与上面一致；
            // 若上游被提前中断（客户端断开等）也不至于写出一个空头。
            exchange.getResponse().beforeCommit(() -> {
                String committed = traceIdSupport.resolve(exchange);
                exchange.getResponse().getHeaders().put(HEADER_TRACE_ID, List.of(committed));
                return Mono.empty();
            });
            return chain.filter(exchange.mutate().request(mutated).build());
        });
    }
}
