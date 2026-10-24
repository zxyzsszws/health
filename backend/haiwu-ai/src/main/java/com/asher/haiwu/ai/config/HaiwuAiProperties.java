package com.asher.haiwu.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * haiwu-ai 的服务间调用配置（API接口文档.md §5.1）。
 *
 * <p>ai 只有**出站**方向：{@code #2 ai → health}（档案校验、体质回写、调理方案生成）。没有入站
 * {@code /internal/v1/**}，因此本服务不需要 {@code InternalTokenFilter}，只需要出站注入。
 *
 * <p>但令牌值必须与 user / shop / health 三侧 {@code InternalTokenFilter} 的期望值一致（本地都取
 * {@code HAIWU_INTERNAL_TOKEN}），否则 §5.2 #2 这条边全部 HTTP 403——§5.2 的硬约束：新增任何
 * 入站内部接口的服务必须同时补入站与出站两层，缺哪一层都会以 403 的形式暴露。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "haiwu")
public class HaiwuAiProperties {

    private final Internal internal = new Internal();

    @Getter
    @Setter
    public static class Internal {
        /** {@code X-Internal-Token} 期望值（§5.1），Feign 出站时由 {@code AiFeignConfig} 注入 */
        private String token;
    }
}
