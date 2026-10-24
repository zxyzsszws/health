package com.asher.haiwu.gateway.config;

import com.asher.haiwu.gateway.auth.JwtTokenVerifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 网关鉴权配置。密钥等敏感项走 Nacos 共享配置（§2.1），本仓库只给本地开发默认值。
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "haiwu.auth")
public class GatewayAuthProperties {

    /** HS256 密钥，至少 32 字节；配置项 {@code haiwu.auth.jwt-secret}，禁止硬编码上线值 */
    private String jwtSecret;

    /** {@code USER.status} 本地缓存 TTL（§2.4 定稿 60s） */
    private Duration userStatusCacheTtl = Duration.ofSeconds(60);

    /**
     * 免鉴权白名单（§2.3），每项形如 {@code METHOD:/path}，路径支持 {@code *} 与 {@code **}。
     * 只放行 GET 的「未登录可逛」接口与登录前接口；需要登录的页面（checkout、user、compose）
     * 对应接口**不在**本表内，两端一致。
     */
    private List<String> whitelist = new ArrayList<>(List.of(
        "POST:/api/v1/user/auth/verification-code",
        "POST:/api/v1/user/auth/login",
        "POST:/api/v1/user/auth/refresh",
        "GET:/api/v1/user/sys-config/public",
        "GET:/api/v1/user/region/**",
        "GET:/api/v1/user/media/*",
        "GET:/api/v1/shop/media/*",
        // 注意 ** 在 WhitelistMatcher 里展开为 .*，而 * 只匹配单段——`/product/**` 不覆盖
        // `/product` 本身（商品列表页），所以裸路径必须单列一条。
        "GET:/api/v1/shop/product",
        "GET:/api/v1/shop/product/**",
        // 同上：店铺列表页（商城首页「入驻品牌」、店铺页「同类品牌」）是未登录可逛的，
        // 裸路径 `/shop` 不落在 `/shop/**` 内，必须单列。
        "GET:/api/v1/shop/shop",
        "GET:/api/v1/shop/shop/**",
        "GET:/api/v1/shop/product-category/tree",
        "GET:/api/v1/community/community-post",
        "GET:/api/v1/community/community-post/*",
        "GET:/api/v1/community/community-post/*/comments",
        "GET:/api/v1/community/community-topic",
        "GET:/api/v1/community/post-comment",
        "POST:/api/v1/shop/payment/notify",
        "GET:/actuator/health",
        "GET:/v3/api-docs/**",
        "GET:/swagger-ui/**"
    ));

    @Bean
    public JwtTokenVerifier jwtTokenVerifier() {
        return new JwtTokenVerifier(jwtSecret);
    }
}
