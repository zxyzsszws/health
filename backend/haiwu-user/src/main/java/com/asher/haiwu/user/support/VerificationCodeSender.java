package com.asher.haiwu.user.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 验证码下发（API接口文档.md §2.5 末段）。
 *
 * <p>v1.5 **不接真实短信/邮件网关**（{@code 8207}），演示链路是日志输出
 * {@code [DEV-CODE] target=... code=...}，文档如实标注。这也是验证码明文的<b>唯一</b>出口（§1.10）：
 * 落库的是 {@code code_hash}，Redis 里也只有 {@code hash}，任何接口都不返回明文。
 *
 * <p>v1.5 的 {@code store-code-text} 开关已随 {@code VERIFICATION_CODE} 表一起移除——没有可写的地方，
 * 也就不存在「生产环境忘了关」这个风险。
 */
@Slf4j
@Component
public class VerificationCodeSender {

    public void send(String target, String scene, String code) {
        log.info("[DEV-CODE] target={} scene={} code={} （v1.5 演示链路，未接短信/邮件网关）", target, scene, code);
    }
}
