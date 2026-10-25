package com.asher.haiwu.gateway.filter;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.gateway.auth.JwtTokenVerifier;
import com.asher.haiwu.gateway.auth.WhitelistMatcher;
import com.asher.haiwu.gateway.config.GatewayAuthProperties;
import com.asher.haiwu.gateway.status.UserStatusCache;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 网关全局鉴权（API接口文档.md §2，§9 落地清单第 7 项）。
 *
 * <p>职责，按执行顺序：
 * <ol>
 *   <li><b>剥离</b>外部传入的 {@code X-User-Id} / {@code X-User-Nickname} / {@code X-User-Level-Code} /
 *       {@code X-User-Roles}——不先剥离就是伪造身份漏洞（§9 第 7 项明写）。</li>
 *   <li>白名单（§2.3）直接放行。</li>
 *   <li>校验 {@code Authorization: Bearer <accessToken>}；缺头/坏头/过期 → HTTP 401 + {@code code 401}。</li>
 *   <li>{@code typ} 不是 {@code access} → {@code 1105}（拿 accessToken 之外的令牌类型）。</li>
 *   <li>查 {@code USER.status}：{@code 0} → {@code 1102}；查不到用户（已注销）→ {@code 1102} 同路径。</li>
 *   <li>注入四个 {@code X-User-*} 头给下游，下游只信任这些头，不再解析 JWT（§2.2）。</li>
 * </ol>
 *
 * <p>注意 §1.3 与 §6.1 第 5 条的差异：业务码一律 HTTP 200，但**网关鉴权失败同时返回真实 HTTP 状态**
 * （401/403），所以这里是 401 而非 200。
 */
@Slf4j
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    /** 必须在 NettyRouting 之前，且晚于 TraceId 类过滤器（P5 接入后） */
    private static final int ORDER = -100;

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_NICKNAME = "X-User-Nickname";
    public static final String HEADER_LEVEL_CODE = "X-User-Level-Code";
    public static final String HEADER_ROLES = "X-User-Roles";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenVerifier verifier;
    private final UserStatusCache userStatusCache;
    private final ObjectMapper objectMapper;
    private final TraceIdSupport traceIdSupport;
    private final List<WhitelistMatcher> whitelist;

    public AuthGlobalFilter(JwtTokenVerifier verifier,
                            UserStatusCache userStatusCache,
                            ObjectMapper objectMapper,
                            TraceIdSupport traceIdSupport,
                            GatewayAuthProperties properties) {
        this.verifier = verifier;
        this.userStatusCache = userStatusCache;
        this.objectMapper = objectMapper;
        this.traceIdSupport = traceIdSupport;
        this.whitelist = properties.getWhitelist().stream().map(WhitelistMatcher::compile).toList();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        // 1. 剥离外部同名头，避免上游伪造身份
        ServerHttpRequest sanitized = request.mutate()
            .headers(headers -> {
                headers.remove(HEADER_USER_ID);
                headers.remove(HEADER_NICKNAME);
                headers.remove(HEADER_LEVEL_CODE);
                headers.remove(HEADER_ROLES);
            })
            .build();

        // 2. 免鉴权白名单
        // 社区公开读允许匿名；携带 token 时仍验签并注入身份，才能补本人点赞/收藏态。
        // 不把客户端伪造的 X-User-* 头当作可选身份，也不影响登录/媒体等其他白名单。
        boolean personalizedCommunityRead = request.getMethod() == org.springframework.http.HttpMethod.GET
            && request.getURI().getPath().startsWith("/api/v1/community/")
            && request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION);
        if (matchesWhitelist(request) && !personalizedCommunityRead) {
            return chain.filter(exchange.mutate().request(sanitized).build());
        }

        // 3. 校验 access token
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getCode(),
                ErrorCode.UNAUTHORIZED.getMessage());
        }
        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty() || token.startsWith(JwtTokenVerifier.REFRESH_TOKEN_PREFIX)) {
            // 拿不透明 refreshToken 当 access 用，等价于缺令牌
            return reject(exchange, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getCode(),
                ErrorCode.UNAUTHORIZED.getMessage());
        }

        JwtTokenVerifier.ParsedToken parsed;
        try {
            parsed = verifier.parseAccessToken(token);
        } catch (IllegalArgumentException typeMismatch) {
            return reject(exchange, HttpStatus.UNAUTHORIZED, ErrorCode.TOKEN_TYPE_MISMATCH.getCode(),
                ErrorCode.TOKEN_TYPE_MISMATCH.getMessage());
        } catch (Exception invalidOrExpired) {
            log.debug("access token 校验失败：{}", invalidOrExpired.getMessage());
            return reject(exchange, HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getCode(),
                ErrorCode.UNAUTHORIZED.getMessage());
        }

        // 4. 账号状态：禁用/已注销一律 1102（每请求校验，Caffeine 60s 本地缓存 + Redis 失效广播）
        return userStatusCache.isActive(parsed.userId()).flatMap(active -> {
            if (!Boolean.TRUE.equals(active)) {
                return reject(exchange, HttpStatus.UNAUTHORIZED, ErrorCode.ACCOUNT_DISABLED.getCode(),
                    ErrorCode.ACCOUNT_DISABLED.getMessage());
            }
            ServerHttpRequest authenticated = sanitized.mutate()
                .header(HEADER_USER_ID, String.valueOf(parsed.userId()))
                .header(HEADER_NICKNAME, nullToEmpty(parsed.nickname()))
                .header(HEADER_LEVEL_CODE, nullToEmpty(parsed.levelCode()))
                .header(HEADER_ROLES, parsed.rolesHeader())
                .build();
            return chain.filter(exchange.mutate().request(authenticated).build());
        });
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    private boolean matchesWhitelist(ServerHttpRequest request) {
        String method = request.getMethod().name();
        String path = request.getURI().getPath();
        for (WhitelistMatcher matcher : whitelist) {
            if (matcher.matches(method, path)) {
                return true;
            }
        }
        return false;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 网关鉴权失败：同时返回真实 HTTP 状态与统一响应包（§1.3、§6.1 第 5 条）。 */
    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, int code, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ApiResponse<Void> body = ApiResponse.fail(code, message);
        body.setTraceId(traceIdOf(exchange));
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception e) {
            bytes = ("{\"code\":" + code + ",\"message\":\"" + message + "\",\"data\":null}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    /**
     * traceId 一律走 {@link TraceIdSupport} 的统一口径。
     *
     * <p>R2 要求**所有**响应都带非空 traceId，401/403 恰恰是最需要它的一类。这里不自己
     * 造也不只读请求头：取值顺序（当前 span → attribute → 透传头 → 自造）集中在
     * TraceIdSupport，三处出口共用同一套，才不会出现「有的响应能和 Zipkin 对上、有的对不上」。
     */
    private String traceIdOf(ServerWebExchange exchange) {
        return traceIdSupport.resolve(exchange);
    }
}
