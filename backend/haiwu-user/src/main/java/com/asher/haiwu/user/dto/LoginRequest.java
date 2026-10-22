package com.asher.haiwu.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * {@code POST /api/v1/user/auth/login} 请求体（§2.6）。
 */
@Data
public class LoginRequest {

    @NotBlank(message = "请输入手机号")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @NotBlank(message = "请输入验证码")
    @Pattern(regexp = "^\\d{6}$", message = "验证码为 6 位数字")
    private String code;

    /** UA 摘要，落 {@code USER_TOKEN.device_info}，varchar(255) 超长截断。 */
    @Size(max = 512)
    private String deviceInfo;
}
