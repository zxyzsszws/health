package com.asher.haiwu.user.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 验证码下发（API接口文档.md §2.5 末段）。
 *
 * <p>v1.5 **不接真实短信/邮件网关**（{@code 8207}），演示链路是日志输出
 * {@code [DEV-CODE] target=... code=...}，文档如实标注。生产环境 {@code code_text}
 * 必须 NULL（任何环境都不经接口下发，§1.10），所以这里只写日志与 dev/test 的 code_text。
 */
@Slf4j
@Component
public class VerificationCodeSender {

    /** dev/test 环境把明文写进 code_text 便于联调；生产为 false（DB 列保持 NULL）。 */
    private final boolean storeCodeText;

    public VerificationCodeSender(
        @Value("${haiwu.captcha.store-code-text:true}") boolean storeCodeText) {
        this.storeCodeText = storeCodeText;
    }

    public void send(String target, String scene, String code) {
        log.info("[DEV-CODE] target={} scene={} code={} （v1.5 演示链路，未接短信/邮件网关）", target, scene, code);
    }

    /** 是否把明文顺带落 {@code VERIFICATION_CODE.code_text}（仅联调便利，生产必须关闭）。 */
    public boolean storeCodeText() {
        return storeCodeText;
    }
}
