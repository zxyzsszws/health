package com.asher.haiwu.health.config;

import com.asher.haiwu.health.security.InternalTokenFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 健康域的内部接口装配（API接口文档.md §5.1 / §5.2）。
 *
 * <p>P3 起 health 有入站 {@code /internal/v1/**}（{@code ai → health} 的档案校验、体质回写与
 * 调理方案生成），入站防线随之补上。在此之前 health 一条内部路由都没有，所以 P1/P2 不建本类
 * 并不出问题。
 */
@Configuration(proxyBeanMethods = false)
public class HealthSecurityConfig {

    /**
     * 内部接口过滤器。注册为 Servlet Bean 而不是 {@code @Component}，避免组件扫描后对**全部**路径
     * 生效——{@code shouldNotFilter} 已按路径自筛，但显式 registration 让拦截范围在装配处可读，
     * 且能与 common-web 的 {@code TraceIdFilter} 保持先后顺序（traceId 先写入 MDC，拒绝响应才带得上）。
     */
    @Bean
    public FilterRegistrationBean<InternalTokenFilter> internalTokenFilter(
        HaiwuHealthProperties properties, ObjectMapper objectMapper) {
        FilterRegistrationBean<InternalTokenFilter> registration =
            new FilterRegistrationBean<>(new InternalTokenFilter(properties, objectMapper));
        registration.addUrlPatterns("/internal/v1/*");
        registration.setOrder(-100);
        return registration;
    }
}
