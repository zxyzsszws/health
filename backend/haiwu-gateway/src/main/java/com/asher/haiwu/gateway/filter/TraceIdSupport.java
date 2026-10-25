package com.asher.haiwu.gateway.filter;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.handler.TracingObservationHandler;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

/**
 * P5 · 网关 traceId 的唯一取值口径（API接口文档.md R2 / §1.3）。
 *
 * <p>网关里有三处会写 traceId：{@link TraceIdRelayFilter}（正常链路）、
 * {@link AuthGlobalFilter}（401/403 reject）、{@code GatewayFlowControlConfig}
 * （429 block handler）。三处各写一套取值逻辑，结果就是「有的响应能和 Zipkin 对上、
 * 有的对不上」。所以取值集中在这里。
 *
 * <p>取值顺序固定为：
 * <ol>
 *   <li><b>server observation 里已经建立的 span</b>——这才是 Zipkin 里能查到的那个 id；</li>
 *   <li>Micrometer ThreadLocal 上的当前 span（同一条链路的另一种读取途径）；</li>
 *   <li>exchange attribute（本请求已经定过的值，保证同一请求内多次读取一致）；</li>
 *   <li>入站 {@code X-Trace-Id}（前端为写操作自带，§1.3）；</li>
 *   <li>都没有才自造 32 位十六进制。</li>
 * </ol>
 *
 * <p><b>为什么不能只靠 {@code tracer.currentSpan()}</b>：WebFlux 下 span 的作用域
 * （{@code CurrentTraceContext.Scope}）是在 Reactor 信号处理时挂到线程上的，
 * {@link org.springframework.web.server.WebFilter} 的组装阶段、以及响应提交之后，
 * ThreadLocal 都可能为空 —— 早先只读 ThreadLocal，于是退化成自造 UUID，
 * 响应里的号在 Zipkin 查不到（404），正好是 P5 退出标准要验的那一条。
 *
 * <p>{@link ServerRequestObservationContext} 由 {@code HttpWebHandlerAdapter} 在
 * 创建 exchange 时放进 attributes（{@code CURRENT_OBSERVATION_CONTEXT_ATTRIBUTE}），
 * 它本身就是 Micrometer 的 {@code Observation.Context}，tracing handler 把
 * {@link TracingObservationHandler.TracingContext}（含 span）存在它里面。
 * 因此从这里取 span 不依赖任何线程绑定，组装阶段、提交阶段、异常分支都读得到。
 */
@Slf4j
@Component
public class TraceIdSupport {

    /** 对外契约头：前端读它展示链路号，R2 要求错误提示必须带。 */
    public static final String HEADER_TRACE_ID = "X-Trace-Id";

    /** exchange attribute 键：reject / block 分支从这里取，不依赖 ThreadLocal。 */
    public static final String ATTRIBUTE_TRACE_ID = "haiwu.traceId";

    private final ObjectProvider<Tracer> tracerProvider;

    public TraceIdSupport(ObjectProvider<Tracer> tracerProvider) {
        this.tracerProvider = tracerProvider;
    }

    /**
     * 当前请求的 traceId，取不到返回 {@code null}。
     *
     * <p>先看 observation 里的 span（跨线程可靠），再看 ThreadLocal。
     */
    public String currentTraceId(ServerWebExchange exchange) {
        String fromObservation = traceIdFromObservation(exchange);
        if (fromObservation != null) {
            return fromObservation;
        }
        return traceIdFromThreadLocal();
    }

    /**
     * 从 {@code ServerRequestObservationContext} 里读 span 的 traceId。
     *
     * <p>observation 还没 start 时 context 存在但 {@code TracingContext} 为空，
     * 这时返回 {@code null} 让调用方走下一档，而不是把 null 当成「链路没采到」。
     */
    private static String traceIdFromObservation(ServerWebExchange exchange) {
        Object raw = exchange.getAttributes()
            .get(ServerRequestObservationContext.CURRENT_OBSERVATION_CONTEXT_ATTRIBUTE);
        if (!(raw instanceof ServerRequestObservationContext context)) {
            return null;
        }
        TracingObservationHandler.TracingContext tracing =
            context.get(TracingObservationHandler.TracingContext.class);
        if (tracing == null) {
            return null;
        }
        return traceIdOf(tracing.getSpan());
    }

    private String traceIdFromThreadLocal() {
        Tracer tracer = tracerProvider.getIfAvailable();
        if (tracer == null) {
            return null;
        }
        return traceIdOf(tracer.currentSpan());
    }

    private static String traceIdOf(Span span) {
        if (span == null || span.context() == null) {
            return null;
        }
        String traceId = span.context().traceId();
        return traceId == null || traceId.isBlank() ? null : traceId;
    }

    /**
     * 定 id 并把结果记进 exchange attribute（口径见类注释）。
     *
     * <p>attribute 只在「本次拿到了更好的值」时覆盖：后续调用若因为离开 observation
     * 作用域而读不到 span，不能把已经定好的真实 id 冲掉。
     */
    public String resolve(ServerWebExchange exchange) {
        String current = currentTraceId(exchange);
        if (current != null) {
            exchange.getAttributes().put(ATTRIBUTE_TRACE_ID, current);
            return current;
        }
        Object existing = exchange.getAttribute(ATTRIBUTE_TRACE_ID);
        if (existing instanceof String value && !value.isBlank()) {
            return value;
        }
        String incoming = exchange.getRequest().getHeaders().getFirst(HEADER_TRACE_ID);
        if (incoming != null && !incoming.isBlank()) {
            exchange.getAttributes().put(ATTRIBUTE_TRACE_ID, incoming);
            return incoming;
        }
        String fresh = newTraceId();
        exchange.getAttributes().put(ATTRIBUTE_TRACE_ID, fresh);
        return fresh;
    }

    /** 自造 32 位十六进制（Zipkin 的 trace id 就是这个形状）。 */
    public static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
