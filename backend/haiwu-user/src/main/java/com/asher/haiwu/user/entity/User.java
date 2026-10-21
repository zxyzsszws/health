package com.asher.haiwu.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableLogic;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.LocalDate;
import lombok.Data;

/**
 * 用户表 — 表 USER，schema haiwu_user。
 */
@Data
@TableName("USER")
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 用户名，可空（纯验证码注册用户）
     */
    @TableField("username")
    private String username;

    /**
     * 昵称，个人中心与帖子署名
     */
    @TableField("nickname")
    private String nickname;

    /**
     * 手机号，主登录凭证，展示时脱敏
     */
    @TableField("phone")
    private String phone;

    /**
     * 邮箱
     */
    @TableField("email")
    private String email;

    /**
     * bcrypt/Argon2 哈希，禁止明文；验证码用户可为 NULL
     */
    @TableField("password_hash")
    private String passwordHash;

    /**
     * 头像文件 ID，逻辑指向 file-service
     */
    @TableField("avatar_file_id")
    private Long avatarFileId;

    /**
     * 0 未知 1 男 2 女
     */
    @TableField("gender")
    private Integer gender;

    /**
     * 出生日期，年龄由此推算
     */
    @TableField("birth_date")
    private LocalDate birthDate;

    /**
     * 可用积分，可被下单抵扣扣减
     */
    @TableField("points")
    private Integer points;

    /**
     * 成长值，只增不减，按 SYS_CONFIG 阈值判级
     */
    @TableField("growth_value")
    private Integer growthValue;

    /**
     * 等级编码 BRONZE/SILVER/GOLD，v1.5 无 MEMBER_LEVEL 表，由服务层按 SYS_CONFIG 成长值阈值回写
     */
    @TableField("level_code")
    private String levelCode;

    /**
     * 注册来源 app/h5/miniapp/admin
     */
    @TableField("register_source")
    private String registerSource;

    /**
     * 状态 0 禁用 1 正常
     */
    @TableField("status")
    private Integer status;

    /**
     * 最近登录时间
     */
    @TableField("last_login_at")
    private LocalDateTime lastLoginAt;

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

    /**
     * 注销/软删除时间
     */
    @TableLogic
    @TableField("deleted_at")
    private LocalDateTime deletedAt;

}
