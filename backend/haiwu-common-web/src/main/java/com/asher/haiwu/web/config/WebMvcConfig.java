package com.asher.haiwu.web.config;

import com.asher.haiwu.web.auth.PermissionInterceptor;
import com.asher.haiwu.web.context.UserContextInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 下游服务的 MVC 公共装配：装配 {@code X-User-Id} → {@code UserContext}，再按
 * {@code @RequiresPermission} 做权限判定。
 *
 * <p>这里**不配 CORS**：跨域由网关统一处理（§1.1 定稿），下游各自 {@code @CrossOrigin}
 * 会叠加成重复响应头。
 *
 * <p>拦截器**顺序即注册顺序**，不可调换：{@code PermissionInterceptor} 读的是
 * {@code UserContextInterceptor} 装进 request scope 的角色集合，先跑权限拦截器会读到空角色，
 * 结果是所有带注解的接口恒定 403。
 */
@Configuration(proxyBeanMethods = false)
public class WebMvcConfig implements WebMvcConfigurer {

    @Bean
    public UserContextInterceptor userContextInterceptor() {
        return new UserContextInterceptor();
    }

    @Bean
    public PermissionInterceptor permissionInterceptor() {
        return new PermissionInterceptor();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userContextInterceptor()).addPathPatterns("/**");
        registry.addInterceptor(permissionInterceptor()).addPathPatterns("/**");
    }
}