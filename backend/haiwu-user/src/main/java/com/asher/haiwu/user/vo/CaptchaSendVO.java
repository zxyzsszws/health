package com.asher.haiwu.user.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * {@code POST /auth/verification-code} 的响应 data（§2.6）：
 * {@code {"expiresIn":300,"intervalSeconds":60}}。
 */
@Data
@AllArgsConstructor
public class CaptchaSendVO {

    /** 验证码有效期（秒），定稿 300。用 int 保证序列化为 number，不被 Long→string 序列化器转成字符串 */
    private int expiresIn;
    /** 同 (target, scene) 重发间隔（秒），定稿 60 */
    private int intervalSeconds;
}
