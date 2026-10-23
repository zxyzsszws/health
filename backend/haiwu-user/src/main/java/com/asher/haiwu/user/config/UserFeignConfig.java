package com.asher.haiwu.user.config;

import feign.RequestInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 出站请求的 {@code X-Internal-Token} 注入（API接口文档.md §5.1）。
 *
 * <p>P2 新增。在此之前 user 只有**入站**防线（{@code InternalTokenFilter}），没有出站调用；
 * 随着 {@code user → shop} 的订单计数边落地（§5.4 #6），user 自己也要成为合法的调用方。
 * 没有这一层，{@code ShopClient.orderCount} 会被 shop 侧新立的 {@code InternalTokenFilter}
 * 一律判 HTTP 403 —— 与 P1 时 shop 缺同类配置的缺口完全对称。
 *
 * <p>令牌未配置时**不注入也不阻断启动**：注入空串同样会被 403，但直接报错会让整个服务起不来
 * （本地第一次跑还没配环境变量时尤其明显）。这里只告警，让调用点在真正跨服务时暴露问题。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class UserFeignConfig {

    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";

    @Bean
    public RequestInterceptor internalTokenRequestInterceptor(HaiwuUserProperties properties) {
        return template -> {
            String token = properties.getInternal() == null ? null : properties.getInternal().getToken();
            if (token == null || token.isBlank()) {
                log.warn("haiwu.internal.token 未配置，内部调用将因缺少 {} 被拒（§5.1）", HEADER_INTERNAL_TOKEN);
                return;
            }
            template.header(HEADER_INTERNAL_TOKEN, token);
        };
    }
}
