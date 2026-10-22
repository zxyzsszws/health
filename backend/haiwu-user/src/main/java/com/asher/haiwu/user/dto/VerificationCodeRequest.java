package com.asher.haiwu.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * {@code POST /api/v1/user/auth/verification-code} 请求体（§2.6）。
 */
@Data
public class VerificationCodeRequest {

    @NotBlank(message = "请输入手机号或邮箱")
    @Pattern(regexp = "^1[3-9]\\d{9}$|^[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}$", message = "请输入正确的手机号或邮箱")
    private String target;

    /** v1.5 固定 {@code login}；其余四值保留取值但接口未开通（1005）。 */
    @NotBlank(message = "scene 不能为空")
    private String scene;
}
