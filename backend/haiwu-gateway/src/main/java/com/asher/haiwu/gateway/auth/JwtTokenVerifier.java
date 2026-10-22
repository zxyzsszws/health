package com.asher.haiwu.gateway.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;

/**
 * access token（JWT HS256）的解析与校验，契约见 API接口文档.md §2.1。
 *
 * <p>claims：{@code sub}=userId(字符串)、{@code nickname}、{@code levelCode}、{@code roles}(数组)、
 * {@code typ="access"}、{@code iat}、{@code exp}、{@code jti}。
 *
 * <p>密钥来自配置 {@code haiwu.auth.jwt-secret}（Nacos 共享配置），**禁止硬编码**；v1.5 不接 KMS。
 * refresh token 不是 JWT，是不透明随机串，网关不解析它。
 */
@Slf4j
public class JwtTokenVerifier {

    public static final String CLAIM_NICKNAME = "nickname";
    public static final String CLAIM_LEVEL_CODE = "levelCode";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";
    /** 刷新令牌形如 {@code "hw.<opaque>"}，前缀对前端与调用方都是稳定契约 */
    public static final String REFRESH_TOKEN_PREFIX = "hw.";

    private final SecretKey key;

    public JwtTokenVerifier(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                "haiwu.auth.jwt-secret 未配置或短于 32 字节，HS256 要求 256 bit 以上密钥");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 解析并校验 access token。
     *
     * @throws JwtException 签名不符、已过期、格式非法
     * @throws IllegalArgumentException claims 不完整或 {@code typ} 不是 {@code access}
     */
    public ParsedToken parseAccessToken(String token) {
        Claims claims = Jwts.parser()
            .verifyWith(key)
            .build()
            .parseSignedClaims(token)
            .getPayload();

        String type = claims.get(CLAIM_TYPE, String.class);
        if (!TYPE_ACCESS.equals(type)) {
            throw new IllegalArgumentException("令牌类型不匹配：" + type);
        }
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("令牌缺少 sub");
        }
        Long userId;
        try {
            userId = Long.valueOf(subject);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("令牌 sub 不是合法 userId：" + subject);
        }
        List<String> roles = claims.get(CLAIM_ROLES, List.class);
        return new ParsedToken(userId,
            claims.get(CLAIM_NICKNAME, String.class),
            claims.get(CLAIM_LEVEL_CODE, String.class),
            roles == null ? List.of() : roles);
    }

    /** 解析结果，仅包含网关注入下游所需的最小字段（§2.2）。 */
    public record ParsedToken(Long userId, String nickname, String levelCode, List<String> roles) {

        /** 注入 {@code X-User-Roles} 的形态：逗号分隔。 */
        public String rolesHeader() {
            return String.join(",", roles);
        }
    }
}