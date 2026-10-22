package com.asher.haiwu.user.config;

import com.asher.haiwu.user.security.InternalTokenFilter;
import com.asher.haiwu.user.security.JwtTokenIssuer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 用户域的鉴权装配：签发端与内部接口凭据过滤器。
 *
 * <p>{@link JwtTokenIssuer} 不是组件扫描出来的 Bean（它需要构造期校验密钥长度，早失败比
 * 首请求 500 好），与网关侧 {@code GatewayAuthProperties} 用 {@code @Bean} 装
 * {@code JwtTokenVerifier} 的做法一致。
 */
@Configuration(proxyBeanMethods = false)
public class UserSecurityConfig {

    @Bean
    public JwtTokenIssuer jwtTokenIssuer(HaiwuUserProperties properties) {
        return new JwtTokenIssuer(properties);
    }

    /**
     * 内部接口过滤器（§5.1）。注册为 Servlet Bean 而不是 {@code @Component}，避免它被组件扫描
     * 后对**全部**路径生效——{@code shouldNotFilter} 已按路径自筛，但显式 registration 让
     * 拦截范围在装配处可读，且能与 common-web 的 {@code TraceIdFilter} 保持先后顺序
     * （traceId 先写入 MDC，拒绝响应才带得上 traceId）。
     */
    @Bean
    public FilterRegistrationBean<InternalTokenFilter> internalTokenFilter(
        HaiwuUserProperties properties, ObjectMapper objectMapper) {
        FilterRegistrationBean<InternalTokenFilter> registration =
            new FilterRegistrationBean<>(new InternalTokenFilter(properties, objectMapper));
        registration.addUrlPatterns("/internal/v1/*");
        registration.setOrder(-100);
        return registration;
    }
}
