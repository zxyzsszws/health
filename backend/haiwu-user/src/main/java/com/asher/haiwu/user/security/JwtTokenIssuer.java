package com.asher.haiwu.user.security;

import com.asher.haiwu.user.config.HaiwuUserProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;

/**
 * access token（JWT HS256）签发端（API接口文档.md §2.1）。
 *
 * <p>claims 必须与网关 {@code JwtTokenVerifier} 的解析逐项对齐：{@code sub}=userId(字符串)、
 * {@code nickname}、{@code levelCode}、{@code roles}(数组)、{@code typ="access"}、{@code iat}、
 * {@code exp}、{@code jti}。任何一项缺失都会让网关判 401/1105。
 *
 * <p>不落库（§2.1：accessToken 不持久化），失效只靠 30 分钟 TTL 与 {@code USER.status}（§2.4）。
 */
public class JwtTokenIssuer {

    public static final String CLAIM_NICKNAME = "nickname";
    public static final String CLAIM_LEVEL_CODE = "levelCode";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";

    private final SecretKey key;
    private final long accessTtlSeconds;

    public JwtTokenIssuer(HaiwuUserProperties properties) {
        String secret = properties.getAuth().getJwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                "haiwu.auth.jwt-secret 未配置或短于 32 字节，HS256 要求 256 bit 以上密钥");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtlSeconds = properties.getAuth().getAccessTokenTtl().toSeconds();
    }

    /** access token 有效期秒数，响应体 {@code expiresIn} 用它（定稿 1800）。 */
    public long getExpiresIn() {
        return accessTtlSeconds;
    }

    public String issue(Long userId, String nickname, String levelCode, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim(CLAIM_NICKNAME, nickname)
            .claim(CLAIM_LEVEL_CODE, levelCode)
            .claim(CLAIM_ROLES, roles == null ? List.of() : roles)
            .claim(CLAIM_TYPE, TYPE_ACCESS)
            .id(UUID.randomUUID().toString().replace("-", ""))
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(accessTtlSeconds)))
            .signWith(key)
            .compact();
    }
}
