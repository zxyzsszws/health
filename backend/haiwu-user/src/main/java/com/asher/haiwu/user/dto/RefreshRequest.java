package com.asher.haiwu.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * {@code POST /api/v1/user/auth/refresh} 请求体（§2.6「免(bearer 换)」）。
 *
 * <p>契约只钉了「轮换刷新」的语义，没钉参数位置。定稿取请求体：refresh token 是不透明串，
 * 放 body 比放 Authorization 更不容易与 access 的 {@code Bearer } 前缀混淆（网关对两类令牌
 * 的拒法不同，见 §2.4 的 401/1105）。
 */
@Data
public class RefreshRequest {

    @NotBlank(message = "refreshToken 不能为空")
    private String refreshToken;
}
