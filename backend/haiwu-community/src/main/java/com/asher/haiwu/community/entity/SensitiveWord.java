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
 * 敏感词与疗效声明字典表 — 表 SENSITIVE_WORD，schema haiwu_community。
 */
@Data
@TableName("SENSITIVE_WORD")
public class SensitiveWord implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 词条主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 词条，初始化：根治/治愈/包治/停药/替代用药/替代医生
     */
    @TableField("word")
    private String word;

    /**
     * efficacy_claim/medical_ad/prohibited/sensitive
     */
    @TableField("word_type")
    private String wordType;

    /**
     * 命中处理 reject 拒绝发布 / review 转人工 / replace 替换展示
     */
    @TableField("action")
    private String action;

    /**
     * 生效范围 post/comment，逗号分隔可多值（多值列，不建 CHECK）；v1.5 无 answer/review 域
     */
    @TableField("scope")
    private String scope;

    /**
     * 命中次数，运营看效果
     */
    @TableField("hit_count")
    private Integer hitCount;

    /**
     * 是否启用 0 否 1 是
     */
    @TableField("enabled")
    private Integer enabled;

    /**
     * 说明，用于给用户的拒绝文案模板
     */
    @TableField("remark")
    private String remark;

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
