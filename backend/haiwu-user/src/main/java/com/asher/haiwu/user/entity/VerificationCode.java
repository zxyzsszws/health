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
 * 验证码表 — 表 VERIFICATION_CODE，schema haiwu_user。
 */
@Data
@TableName("VERIFICATION_CODE")
public class VerificationCode implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 手机号或邮箱
     */
    @TableField("target")
    private String target;

    /**
     * 场景 login/register/reset_password/bind_phone/delete_account
     */
    @TableField("scene")
    private String scene;

    /**
     * 验证码哈希，禁止明文
     */
    @TableField("code_hash")
    private String codeHash;

    /**
     * 仅 dev/test 写入便于联调，生产必须 NULL
     */
    @TableField("code_text")
    private String codeText;

    /**
     * sent/verified/expired/used
     */
    @TableField("status")
    private String status;

    /**
     * 已校验次数
     */
    @TableField("attempts")
    private Integer attempts;

    /**
     * 次数上限
     */
    @TableField("max_attempts")
    private Integer maxAttempts;

    /**
     * 发送来源 IP
     */
    @TableField("send_ip")
    private String sendIp;

    /**
     * 过期时间，建议 5 分钟
     */
    @TableField("expires_at")
    private LocalDateTime expiresAt;

    /**
     * 校验通过时间
     */
    @TableField("verified_at")
    private LocalDateTime verifiedAt;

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
