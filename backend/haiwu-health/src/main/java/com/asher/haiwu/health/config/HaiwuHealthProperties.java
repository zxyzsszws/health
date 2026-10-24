package com.asher.haiwu.health.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * haiwu-health 的服务间调用配置（API接口文档.md §5.1）。
 *
 * <p>{@code internal.token} 与 user / shop 两侧 {@code InternalTokenFilter} 的期望值必须是同一个
 * 配置项（本地都取 {@code HAIWU_INTERNAL_TOKEN}），否则 ai → health 的内部调用一律 HTTP 403。
 *
 * <p>P3 之前 health 只有入站需求没有配置块，因此本类与 yml 的 {@code haiwu:} 段是随
 * {@code /internal/v1/**} 一起补的——§5.2 的硬约束：新增任何入站内部接口的服务必须同时补上
 * 入站校验与出站注入两层。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "haiwu")
public class HaiwuHealthProperties {

    private final Internal internal = new Internal();

    @Getter
    @Setter
    public static class Internal {
        /** {@code X-Internal-Token} 期望值（§5.1），Feign 出站时由 {@code HealthFeignConfig} 注入 */
        private String token;
    }
}
