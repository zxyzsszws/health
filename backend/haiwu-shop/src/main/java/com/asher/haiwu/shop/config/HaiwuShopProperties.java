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
    private final Fault fault = new Fault();
    private final Flow flow = new Flow();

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

    /**
     * P5 故障注入（后端完整路线 §P5 退出标准「注入支付失败后订单与库存被全局回滚到一致态」）。
     *
     * <p>默认 {@code false}，任何路径都不生效；只给本地验收与演示用。之所以做成配置而不是
     * 测试专用类：验收要看的是**真实**运行时在全局事务中途抛错时 TC 是否反向补偿，
     * 单测 mock 出来的回滚不算数。
     *
     * <p>注入点在「扣积分之后、本地建单之前」，回滚要同时覆盖两库：user 的扣分分支与
     * shop 的库存/订单写。上线前必须由 Nacos 显式关掉。
     */
    @Getter
    @Setter
    public static class Fault {
        /** 打开后每次下单都在扣分成功之后抛错，用于演示全局回滚。 */
        private boolean paymentFailure = false;
    }

    /**
     * P5 · 商品详情热点参数限流（路线 §P5 第二部分）。默认 100 QPS/商品——本地验收
     * 与压测都够用；上线要按真实爆款流量由 Nacos 覆盖。
     */
    @Getter
    @Setter
    public static class Flow {
        /** {@code haiwu.flow.enabled=false} 时规则不装载，详情接口退回无限流状态。 */
        private boolean enabled = true;
        /** 单个 {@code productId} 的详情读 QPS 阈值。 */
        private double productDetailQps = 100;
    }
}
