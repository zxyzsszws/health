package com.asher.haiwu.user.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * haiwu-user 侧的鉴权与验证码配置（API接口文档.md §2.1 / §2.5）。
 *
 * <p>{@code auth.jwt-secret} 与网关的 {@code GatewayAuthProperties.jwtSecret} 读同一个配置项
 * （{@code haiwu.auth.jwt-secret}），本地开发取相同的环境变量默认值，上线由 Nacos 共享配置统一覆盖。
 * 两边不一致的后果是签发的 access token 被网关全量 401，属于部署事故而非运行时错误。
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "haiwu")
public class HaiwuUserProperties {

    private final Auth auth = new Auth();
    private final Captcha captcha = new Captcha();
    private final Internal internal = new Internal();

    @Getter
    @Setter
    public static class Auth {
        /** HS256 密钥，≥32 字节，禁止硬编码上线值（§2.1） */
        private String jwtSecret;
        /** access token 有效期，定稿 30 分钟 */
        private Duration accessTokenTtl = Duration.ofMinutes(30);
        /** refresh token 有效期，定稿 30 天 */
        private Duration refreshTokenTtl = Duration.ofDays(30);
    }

    @Getter
    @Setter
    public static class Captcha {
        /** 验证码有效期，定稿 5 分钟 */
        private Duration ttl = Duration.ofMinutes(5);
        /** 同 (target, scene) 的最小发送间隔，定稿 60 秒 */
        private Duration targetInterval = Duration.ofSeconds(60);
        /** 同 IP 每小时发送上限，定稿 10 */
        private int ipHourLimit = 10;
        /**
         * 同 target 每日发送上限，定稿 10。
         *
         * <p>v1.5 的 DB 方案没有这条限制（只有 60 秒间隔 + IP 每小时 10），是本次迁 Redis 时补上的：
         * 单号日上限 10、IP 每小时 10 两条叠加后，同一号码一天最多仍能被发满 240 条（换 IP 即可），
         * 对短信成本不友好。计数键 {@code verify:send:{target}:{yyyyMMdd}} 到期即清零。
         */
        private int targetDayLimit = 10;
    }

    @Getter
    @Setter
    public static class Internal {
        /** {@code X-Internal-Token} 期望值（§5.1），缺失或不匹配 → HTTP 403 + code 403 */
        private String token;
    }
}
