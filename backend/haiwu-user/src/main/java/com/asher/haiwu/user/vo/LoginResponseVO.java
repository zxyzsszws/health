package com.asher.haiwu.user.vo;

import lombok.Data;

/**
 * {@code POST /auth/login} 与 {@code POST /auth/refresh} 的响应体（§2.6 / §2.1）。
 *
 * <p>refreshToken 明文只在签发响应里出现一次（§1.10），此后任何接口不得再回显。
 */
@Data
public class LoginResponseVO {

    private String accessToken;
    private String refreshToken;
    /** 固定 "Bearer" */
    private String tokenType;
    /**
     * 秒，定稿 1800。§1.4 的 Long→string 序列化器只管主键/外键，
     * 这里用 {@code Integer} 保证前端拿到 number（文档示例也是裸数字）。
     */
    private Integer expiresIn;
    private AuthUserVO user;
}
