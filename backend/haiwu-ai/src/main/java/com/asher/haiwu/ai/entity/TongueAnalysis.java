package com.asher.haiwu.ai.entity;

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
 * 舌象分析结果表 — 表 TONGUE_ANALYSIS，schema haiwu_ai。
 */
@Data
@TableName("TONGUE_ANALYSIS")
public class TongueAnalysis implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 分析结果主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属舌象记录，1:1，级联删除
     */
    @TableField("tongue_record_id")
    private Long tongueRecordId;

    /**
     * 主体质，= 得分最高的偏颇体质或平和质；v1.5 无 CONSTITUTION 表，取值以 §1.9 九体质常量为限
     */
    @TableField("primary_constitution")
    private String primaryConstitution;

    /**
     * 次要体质，同上
     */
    @TableField("secondary_constitution")
    private String secondaryConstitution;

    /**
     * 九维得分整块，[{"name","score","rank"}] 固定 9 元素，代 TONGUE_CONSTITUTION_SCORE；顺序按 §1.9 不得自行排序，v2 拆表后此列删除
     */
    @TableField("constitution_scores")
    private String constitutionScores;

    /**
     * 舌色：淡白/淡红/红/绛
     */
    @TableField("tongue_color")
    private String tongueColor;

    /**
     * 舌形：胖大/瘦薄/裂纹/齿痕；前端存组合串时本列放主形，组合描述进 feature_json
     */
    @TableField("tongue_shape")
    private String tongueShape;

    /**
     * 苔色：白/黄/灰黑
     */
    @TableField("coating_color")
    private String coatingColor;

    /**
     * 苔质：薄/厚/腻/薄腻/厚腻/燥
     */
    @TableField("coating_thickness")
    private String coatingThickness;

    /**
     * 齿痕：无/轻度/中度/重度
     */
    @TableField("tooth_mark")
    private String toothMark;

    /**
     * 舌下络脉：平直/轻度迂曲/中度迂曲/怒张
     */
    @TableField("sublingual_vein")
    private String sublingualVein;

    /**
     * 特征标签数组，如 ["舌淡胖","边有齿痕","苔白腻"]，前端特征词云直接取用
     */
    @TableField("feature_json")
    private String featureJson;

    /**
     * 病因分析数组，TongueReport 展示的四条
     */
    @TableField("cause_analysis")
    private String causeAnalysis;

    /**
     * 证型倾向，如 气虚质兼痰湿
     */
    @TableField("syndrome")
    private String syndrome;

    /**
     * 整体置信度 0~100，为空时前端不显示置信度区块
     */
    @TableField("confidence")
    private BigDecimal confidence;

    /**
     * 结论正文
     */
    @TableField("summary")
    private String summary;

    /**
     * 一句话建议
     */
    @TableField("suggestion")
    private String suggestion;

    /**
     * 识别引擎标识
     */
    @TableField("engine_code")
    private String engineCode;

    /**
     * 模型版本，用于结果可追溯
     */
    @TableField("engine_version")
    private String engineVersion;

    /**
     * 引擎原始返回，仅审计与回归对比，不参与展示
     */
    @TableField("raw_result")
    private String rawResult;

    /**
     * 分析完成时间
     */
    @TableField("analyzed_at")
    private LocalDateTime analyzedAt;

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
