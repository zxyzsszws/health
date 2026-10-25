package com.asher.haiwu.web.filter;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 为每个请求确定 traceId，写入 MDC 与响应头，供链路追踪与排障对齐。
 *
 * <p>P5 之后 traceId 的取值优先级（顺序即口径）：
 * <ol>
 *   <li>Micrometer Tracing 当前上下文的 traceId——这才是 Zipkin 里能查到的那个 id，
 *       R2 要求响应包里的 traceId 与链路一致，所以它优先；</li>
 *   <li>上游传入的 {@code X-Trace-Id}（网关已生成并注入，或前端为写操作自带）；</li>
 *   <li>自己去横线 UUID（单服务直连排障、或链路未采样时的兜底）。</li>
 * </ol>
 *
 * <p>顺序取 {@link Ordered#HIGHEST_PRECEDENCE}+10：必须排在 Micrometer 的
 * {@code ServerHttpObservationFilter} 之后。后者由
 * {@code WebMvcObservationAutoConfiguration} 注册为 {@code HIGHEST_PRECEDENCE + 1}
 * （= {@code Integer.MIN_VALUE + 1}），早先这里也写 {@code +1}，两者 order **完全相等**，
 * 谁先跑取决于 bean 注册顺序 —— 一旦本过滤器排在前面，读到的 span 还是 null，
 * MDC 里就落进自造 UUID，响应包里的 traceId 在 Zipkin 查不到。显式 +10 把这个
 * 依赖关系固定下来，不再靠注册顺序碰运气。本过滤器只负责把 span 的 traceId 落进
 * MDC 与响应头，不自己开 span，避免两套 traceId。
 */
@Component
public class TraceIdFilter extends OncePerRequestFilter implements Ordered {

    public static final String TRACE_ID = "traceId";
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    private final ObjectProvider<Tracer> tracerProvider;

    public TraceIdFilter(ObjectProvider<Tracer> tracerProvider) {
        this.tracerProvider = tracerProvider;
    }

    @Override
    public int getOrder() {
        // 见类注释：必须晚于 WebMvcObservationAutoConfiguration 的 ServerHttpObservationFilter
        // （HIGHEST_PRECEDENCE + 1），否则读到的是空 span。
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        MDC.put(TRACE_ID, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID);
        }
    }

    /** 当前 span 的 traceId 优先，其次透传头，最后自造（口径见类注释）。 */
    private String resolveTraceId(HttpServletRequest request) {
        Tracer tracer = tracerProvider.getIfAvailable();
        if (tracer != null) {
            Span current = tracer.currentSpan();
            if (current != null && current.context() != null) {
                String spanTraceId = current.context().traceId();
                if (spanTraceId != null && !spanTraceId.isBlank()) {
                    return spanTraceId;
                }
            }
        }
        String incoming = request.getHeader(TRACE_ID_HEADER);
        return incoming == null || incoming.isBlank()
            ? UUID.randomUUID().toString().replace("-", "")
            : incoming;
    }
}
