package com.asher.haiwu.shop.config;

import com.asher.haiwu.shop.security.InternalTokenFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 商城域的内部接口装配（API接口文档.md §5.1）。
 *
 * <p>P1 时 shop 只有出站方向（调 user 的积分与地址接口），入站 {@code /internal/v1/**} 一条都没有，
 * 所以没有过滤器也不出问题。P2 落了 {@code user → shop} 的订单计数边，入站防线随之补上。
 */
@Configuration(proxyBeanMethods = false)
public class ShopSecurityConfig {

    /**
     * 内部接口过滤器。注册为 Servlet Bean 而不是 {@code @Component}，避免组件扫描后对**全部**路径
     * 生效——{@code shouldNotFilter} 已按路径自筛，但显式 registration 让拦截范围在装配处可读，
     * 且能与 common-web 的 {@code TraceIdFilter} 保持先后顺序（traceId 先写入 MDC，拒绝响应才带得上）。
     */
    @Bean
    public FilterRegistrationBean<InternalTokenFilter> internalTokenFilter(
        HaiwuShopProperties properties, ObjectMapper objectMapper) {
        FilterRegistrationBean<InternalTokenFilter> registration =
            new FilterRegistrationBean<>(new InternalTokenFilter(properties, objectMapper));
        registration.addUrlPatterns("/internal/v1/*");
        registration.setOrder(-100);
        return registration;
    }
}