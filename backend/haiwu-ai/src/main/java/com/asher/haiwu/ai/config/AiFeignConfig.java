package com.asher.haiwu.ai.config;

import feign.RequestInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 出站请求的 {@code X-Internal-Token} 注入（API接口文档.md §5.1）。
 *
 * <p>ai 的每一条出站调用都走 {@code /internal/v1/**}（§5.2 #2 是唯一一条边，三个方法全在
 * {@code HealthClient} 里）。没有这一层，health 侧 {@code InternalTokenFilter} 会把三次调用
 * 全部判 HTTP 403——体质判定在最后一步整体失败，而症状会表现为「分析总是 engine_error」，
 * 很难从日志外看出是令牌缺失。
 *
 * <p>令牌未配置时**不注入也不阻断启动**（与 {@code HealthFeignConfig} 同一取舍）：注入空串同样
 * 被 403，直接抛错会让本地第一次启动就起不来。只告警，让问题在真正跨服务调用时暴露。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
public class AiFeignConfig {

    public static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";

    @Bean
    public RequestInterceptor internalTokenRequestInterceptor(HaiwuAiProperties properties) {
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
