package com.asher.haiwu.web.config;

import com.asher.haiwu.web.context.UserContextInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 下游服务的 MVC 公共装配：装配 {@code X-User-Id} → {@code UserContext} 的拦截器。
 *
 * <p>这里**不配 CORS**：跨域由网关统一处理（§1.1 定稿），下游各自 {@code @CrossOrigin}
 * 会叠加成重复响应头。
 */
@Configuration(proxyBeanMethods = false)
public class WebMvcConfig implements WebMvcConfigurer {

    @Bean
    public UserContextInterceptor userContextInterceptor() {
        return new UserContextInterceptor();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userContextInterceptor()).addPathPatterns("/**");
    }
}