package com.asher.haiwu.community.entity;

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
 * 点赞表（行数超 5000 万后可按 user_id 哈希分片，§1.5） — 表 USER_LIKE，schema haiwu_community。
 */
@Data
@TableName("USER_LIKE")
public class UserLike implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 点赞人，行为数据随账号清理 CASCADE
     */
    @TableField("user_id")
    private Long userId;

    /**
     * post 点赞帖子 / comment 认为评论或专家解答有用（§1.8；answer 在 v1.5 就是 comment 行）
     */
    @TableField("target_type")
    private String targetType;

    /**
     * 目标 ID，多态列：逻辑引用，只建 idx_target 不建物理外键
     */
    @TableField("target_id")
    private Long targetId;

    /**
     * 点赞时间（取消即物理删除，只追加语义由唯一索引保证）
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
