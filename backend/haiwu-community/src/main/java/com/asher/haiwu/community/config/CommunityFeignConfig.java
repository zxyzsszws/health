package com.asher.haiwu.community.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 只调用已登记的 community → user/shop 只读边。无入站内部接口。 */
@Configuration(proxyBeanMethods = false)
public class CommunityFeignConfig {
    @Bean
    public RequestInterceptor internalTokenRequestInterceptor(@Value("${haiwu.internal.token}") String token) {
        return request -> request.header("X-Internal-Token", token);
    }
}
