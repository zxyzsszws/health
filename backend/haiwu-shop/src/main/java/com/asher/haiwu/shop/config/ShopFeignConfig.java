package com.asher.haiwu.shop.config;

import feign.RequestInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 出站请求的 {@code X-Internal-Token} 注入（API接口文档.md §5.1）。
 *
 * <p>没有这一层，shop 对 {@code /internal/v1/**} 的任何调用都会被 user 侧
 * {@code InternalTokenFilter} 判 HTTP 403 —— 这是 P1 之前实际存在的缺口。
 *
 * <p>令牌未配置时**不注入也不阻断启动**：注入空串同样会被 403，但直接报错会让整个服务
 * 起不来（本地第一次跑还没配环境变量时尤其明显）。这里只告警，让调用点在真正跨服务时暴露问题。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class ShopFeignConfig {

    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";

    @Bean
    public RequestInterceptor internalTokenRequestInterceptor(HaiwuShopProperties properties) {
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
