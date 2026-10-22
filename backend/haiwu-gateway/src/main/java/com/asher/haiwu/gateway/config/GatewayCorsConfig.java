package com.asher.haiwu.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * CORS 由网关统一处理（§1.1、§9 第 9 项定稿），下游五个服务**一律不配**，否则两处生效会叠加成
 * 重复响应头。
 *
 * <p>{@code allowedOriginPatterns} 覆盖本地开发的任一端口（Vite 默认 5173，但换端口不该再改后端）；
 * {@code allowCredentials=true} 与 {@code allowedOriginPatterns} 搭配才合法（不能用 {@code *} +
 * credentials 的组合）；暴露 {@code X-Trace-Id} 让前端能读到排障用的链路号。
 */
@Configuration(proxyBeanMethods = false)
public class GatewayCorsConfig {

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.addAllowedOriginPattern("http://localhost:*");
        config.addAllowedOriginPattern("http://127.0.0.1:*");
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        config.setAllowCredentials(true);
        config.addExposedHeader("X-Trace-Id");
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource(new PathPatternParser());
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }
}