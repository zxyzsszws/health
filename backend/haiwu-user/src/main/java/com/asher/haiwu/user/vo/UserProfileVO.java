package com.asher.haiwu.user.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 当前用户完整资料（§4.1.1 GET /user/me）。
 *
 * <p>屏蔽列 {@code password_hash} 物理不存在（§1.10）；{@code phone} 是脱敏展示位；
 * {@code avatarFileId} v1.5 恒 {@code "0"}（R12，Long 序列化为字符串由 JacksonConfig 保证）。
 */
@Data
public class UserProfileVO {

    private Long id;
    private String username;
    private String nickname;
    /** 脱敏展示位：138****6620 */
    private String phone;
    private String email;
    /** int，0/1/2，保持数字（R5） */
    private Integer gender;
    private LocalDate birthDate;
    /** v1.5 恒 0（JSON 输出 "0"），前端按 userId 走本地头像映射 */
    private Long avatarFileId;
    private String avatarUrl;
    private Integer points;
    private Integer growthValue;
    /** BRONZE/SILVER/GOLD（PLATINUM v2 预留，v1.5 不产出） */
    private String levelCode;
    /** 中文，由阈值 + growthValue 现算 */
    private String levelName;
    private String registerSource;
    /** 0 禁用 1 正常 */
    private Integer status;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
}
