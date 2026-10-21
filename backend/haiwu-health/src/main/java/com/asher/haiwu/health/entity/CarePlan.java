package com.asher.haiwu.health.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.LocalDate;
import lombok.Data;

/**
 * 调理方案表 — 表 CARE_PLAN，schema haiwu_health。
 */
@Data
@TableName("CARE_PLAN")
public class CarePlan implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 方案主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属健康档案
     */
    @TableField("health_profile_id")
    private Long healthProfileId;

    /**
     * 方案名，如 气虚质秋季调理
     */
    @TableField("title")
    private String title;

    /**
     * 体质类型，v1.5 无 CONSTITUTION 表，取值以 §1.9 九体质常量为限
     */
    @TableField("constitution_type")
    private String constitutionType;

    /**
     * 证型倾向，前端 carePlan.syndrome
     */
    @TableField("syndrome")
    private String syndrome;

    /**
     * 生成来源 ai_tongue/manual/doctor/template
     */
    @TableField("source")
    private String source;

    /**
     * 来源舌象分析 ID，逻辑引用 AI 模块 TONGUE_ANALYSIS.id，不建物理外键
     */
    @TableField("source_analysis_id")
    private Long sourceAnalysisId;

    /**
     * 方案状态 draft/active/archived
     */
    @TableField("status")
    private String status;

    /**
     * 生效日
     */
    @TableField("valid_from")
    private LocalDate validFrom;

    /**
     * 失效日，过期后由任务转 archived
     */
    @TableField("valid_to")
    private LocalDate validTo;

    /**
     * 方案摘要
     */
    @TableField("summary")
    private String summary;

    /**
     * 建议条目整块，代 CARE_PLAN_ITEM，结构见 §1.9；v2 拆表后降级为仅审计留档
     */
    @TableField("advice_json")
    private String adviceJson;

    /**
     * 方案关联商品整块，代 CARE_PLAN_PRODUCT，结构见 §1.9（含 productId/skuId/reason/sortOrder；v1.5 无套组故无 kitId）
     */
    @TableField("products_json")
    private String productsJson;

    /**
     * 生成列：active 方案唯一性载体
     */
    @TableField(value = "active_uk", insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Long activeUk;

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
