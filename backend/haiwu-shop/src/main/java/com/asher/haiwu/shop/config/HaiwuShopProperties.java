package com.asher.haiwu.shop.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * haiwu-shop 的服务间调用配置（API接口文档.md §5.1）。
 *
 * <p>{@code internal.token} 与 haiwu-user 侧 {@code InternalTokenFilter} 的期望值必须是同一个
 * 配置项（本地都取 {@code HAIWU_INTERNAL_TOKEN}），否则 shop → user 的内部调用一律 HTTP 403。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "haiwu")
public class HaiwuShopProperties {

    private final Internal internal = new Internal();
    private final MockPay mockPay = new MockPay();

    @Getter
    @Setter
    public static class Internal {
        /** {@code X-Internal-Token} 期望值（§5.1），Feign 出站时由 {@code ShopFeignConfig} 注入 */
        private String token;
    }

    /**
     * mock 支付渠道开关（API接口文档.md §4.2.12「mock-notify 仅 dev profile 存在」）。
     *
     * <p>后端目前没有 profile 约定，所以用显式属性而不是 {@code @Profile}：默认 {@code true}
     * 保证本地与联调可用，**生产部署必须显式配 {@code haiwu.mock-pay.enabled=false}**，
     * 否则任何人都能把自己的待支付订单「付」掉。
     */
    @Getter
    @Setter
    public static class MockPay {
        private boolean enabled = true;
    }
}
