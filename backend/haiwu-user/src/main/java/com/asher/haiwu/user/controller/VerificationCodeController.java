package com.asher.haiwu.user.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 验证码表（VERIFICATION_CODE）的**空壳**：§4.1「不登记」清单明写「验证码只在 {@code auth} 下以
 * 服务层逻辑处理，不暴露裸 CRUD」，任何方法都 404。
 *
 * <p>{@code code_hash} / {@code code_text} 是凭据与明文，屏蔽列（§1.10）——裸 CRUD 会把它们
 * 直接暴露出去，这也是本节不开通它的实质原因。
 */
@RestController
@RequestMapping("/api/v1/user/verification-code")
public class VerificationCodeController {
}
