package com.asher.haiwu.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.Data;

/**
 * {@code PUT /api/v1/user/user/me} 请求体（§4.1.2）。
 *
 * <p>全部字段可选（PATCH 语义的 PUT：只更新传入的）。**不接受** {@code points}、
 * {@code growthValue}、{@code levelCode}、{@code status}、{@code roleCodes}、{@code phone}
 * （改绑手机 8214）、{@code avatarFileId}（8213）——多传字段直接忽略不报错（§1.10 只读派生
 * 字段同口径），因此这里故意不建那些字段。
 *
 * <p>长度/取值的具体业务码（1202/1203）由服务层判定；注解只做邮箱格式这种通用 400 校验。
 */
@Data
public class UserProfileUpdateRequest {

    /** 1–20 字，违反 1202（服务层）。 */
    private String nickname;

    /** 0/1/2，违反 1203（服务层白名单）。 */
    private Integer gender;

    /** {@code yyyy-MM-dd}，不得为未来日期（服务层）。 */
    private LocalDate birthDate;

    /** ≤128，格式非法 400；撞 uk_email 409。 */
    @Email(message = "邮箱格式不正确")
    @Size(max = 128, message = "邮箱最多 128 字符")
    private String email;
}
