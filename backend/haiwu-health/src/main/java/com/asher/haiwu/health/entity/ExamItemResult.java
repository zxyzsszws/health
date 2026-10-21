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
 * 体检项目结果表 — 表 EXAM_ITEM_RESULT，schema haiwu_health。
 */
@Data
@TableName("EXAM_ITEM_RESULT")
public class ExamItemResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 项目结果主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属体检报告
     */
    @TableField("report_id")
    private Long reportId;

    /**
     * 冗余档案 ID，用于跨报告做同一项目趋势查询
     */
    @TableField("health_profile_id")
    private Long healthProfileId;

    /**
     * 项目组，如 血常规/血脂四项/肝功能
     */
    @TableField("item_group")
    private String itemGroup;

    /**
     * 项目全称，如 低密度脂蛋白胆固醇 LDL-C
     */
    @TableField("item_name")
    private String itemName;

    /**
     * 简称，如 LDL，趋势对比与列名用；同一报告内唯一（服务层校验）
     */
    @TableField("short_name")
    private String shortName;

    /**
     * 结果原文，兼容 阴性/+/1.29（v1 的 value 改名避开关键字）
     */
    @TableField("item_value")
    private String itemValue;

    /**
     * 结果数值，可解析时写入，用于差值与阈值判定
     */
    @TableField("numeric_value")
    private BigDecimal numericValue;

    /**
     * 参考范围原文，如 < 3.37、155 - 357
     */
    @TableField("ref_text")
    private String refText;

    /**
     * 参考下限
     */
    @TableField("ref_low")
    private BigDecimal refLow;

    /**
     * 参考上限
     */
    @TableField("ref_high")
    private BigDecimal refHigh;

    /**
     * 异常标记 normal/high/low/critical，critical 为危急值预留
     */
    @TableField("abnormal_flag")
    private String abnormalFlag;

    /**
     * 单位
     */
    @TableField("unit")
    private String unit;

    /**
     * 展示顺序
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 西医解读，v1 的 255 常超一行
     */
    @TableField("western_interpretation")
    private String westernInterpretation;

    /**
     * 中医解读
     */
    @TableField("tcm_interpretation")
    private String tcmInterpretation;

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
