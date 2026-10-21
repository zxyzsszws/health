package com.asher.haiwu.health.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 健康档案表 — 表 HEALTH_PROFILE，schema haiwu_health。
 */
@Data
@TableName("HEALTH_PROFILE")
public class HealthProfile implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 档案主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户，一个用户一份档案
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 0 未知 1 男 2 女，与 USER.gender 同口径，档案可独立修正
     */
    @TableField("gender")
    private Integer gender;

    /**
     * 血型 A/B/AB/O
     */
    @TableField("blood_type")
    private String bloodType;

    /**
     * 身高 cm，档案页展示（前端 profile.height）
     */
    @TableField("height_cm")
    private BigDecimal heightCm;

    /**
     * 体重目标 kg，趋势线目标位
     */
    @TableField("target_weight_kg")
    private BigDecimal targetWeightKg;

    /**
     * 过敏史，字符串数组，如 ["花粉","青霉素"]；服务层限单元素 64 字、最多 50 项
     */
    @TableField("allergy_history")
    private String allergyHistory;

    /**
     * 慢性病史，字符串数组，括注随访状态，如 ["高血压前期（随访中）"]
     */
    @TableField("chronic_disease")
    private String chronicDisease;

    /**
     * 既往病史，字符串数组，如 ["2019 年阑尾炎手术"]
     */
    @TableField("medical_history")
    private String medicalHistory;

    /**
     * 最近判定的体质名，v1.5 无 CONSTITUTION 表，取值以 §1.9 九体质常量为限
     */
    @TableField("main_constitution")
    private String mainConstitution;

    /**
     * 最近判定的证型倾向，如 气虚质兼痰湿
     */
    @TableField("main_syndrome")
    private String mainSyndrome;

    /**
     * 结论来源 tongue/questionnaire/doctor
     */
    @TableField("constitution_source")
    private String constitutionSource;

    /**
     * 结论更新时间，前端 profile.updatedAt
     */
    @TableField("constitution_at")
    private LocalDateTime constitutionAt;

    /**
     * 档案状态 active/merged/archived
     */
    @TableField("status")
    private String status;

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
