package com.asher.haiwu.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 刷新令牌与会话表 — 表 USER_TOKEN，schema haiwu_user。
 */
@Data
@TableName("USER_TOKEN")
public class UserToken implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 刷新令牌摘要，access token 不落库
     */
    @TableField("refresh_token_hash")
    private String refreshTokenHash;

    /**
     * UA 摘要
     */
    @TableField("device_info")
    private String deviceInfo;

    /**
     * 签发 IP
     */
    @TableField("ip")
    private String ip;

    /**
     * 过期时间
     */
    @TableField("expires_at")
    private LocalDateTime expiresAt;

    /**
     * 吊销/退出时间
     */
    @TableField("revoked_at")
    private LocalDateTime revokedAt;

    /**
     * 最近刷新时间
     */
    @TableField("last_used_at")
    private LocalDateTime lastUsedAt;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
