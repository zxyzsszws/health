package com.asher.haiwu.user.security;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.user.config.HaiwuUserProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 内部接口凭据校验（API接口文档.md §5.1）：{@code /internal/v1/**} 必带
 * {@code X-Internal-Token}，缺失或不匹配 → **真实 HTTP 403** + body {@code code 403}。
 *
 * <p>用 filter 而不是拦截器：拦截器抛 {@code BizException} 会被全局异常处理器接成 HTTP 200
 * （§1.3 的业务码口径），而 §5.1 明确要求内部鉴权失败返回 403 状态码——网关自己的 401/403 也是
 * 同样处理（{@code AuthGlobalFilter}）。响应在这里直接写，不经过 advice。
 *
 * <p>网关注不到内部路径（路由表只匹配 {@code /api/v1/**}，§5.1），所以这条边界的前提是本服务自己
 * 守住 token；服务端口 8081–8085 不对外暴露是同一防线的部署侧。
 */
@Slf4j
@RequiredArgsConstructor
public class InternalTokenFilter extends OncePerRequestFilter {

    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";
    public static final String INTERNAL_PATH_PREFIX = "/internal/v1/";

    private final HaiwuUserProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return !path.startsWith(INTERNAL_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String expected = properties.getInternal().getToken();
        String presented = request.getHeader(HEADER_INTERNAL_TOKEN);
        if (expected == null || expected.isBlank()) {
            log.error("haiwu.internal.token 未配置，内部接口一律拒绝");
            reject(response, ErrorCode.FORBIDDEN.getCode(), "内部接口未启用");
            return;
        }
        if (presented == null || !constantTimeEquals(expected, presented)) {
            log.warn("内部接口凭据校验失败 path={} remote={}", request.getRequestURI(), request.getRemoteAddr());
            reject(response, ErrorCode.FORBIDDEN.getCode(), ErrorCode.FORBIDDEN.getMessage());
            return;
        }
        chain.doFilter(request, response);
    }

    /** 比对不短路失败位置：逐位异或累积，避免按字节猜 token 的时序侧信道。 */
    private static boolean constantTimeEquals(String expected, String presented) {
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = presented.getBytes(StandardCharsets.UTF_8);
        if (a.length != b.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length; i++) {
            diff |= a[i] ^ b[i];
        }
        return diff == 0;
    }

    private void reject(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<Void> body = ApiResponse.fail(code, message);
        String traceId = MDC.get("traceId");
        body.setTraceId(traceId == null || traceId.isBlank()
            ? UUID.randomUUID().toString().replace("-", "") : traceId);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
