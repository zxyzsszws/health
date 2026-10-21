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
 * 体检报告表 — 表 PHYSICAL_EXAM_REPORT，schema haiwu_health。
 */
@Data
@TableName("PHYSICAL_EXAM_REPORT")
public class PhysicalExamReport implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 报告主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属健康档案
     */
    @TableField("health_profile_id")
    private Long healthProfileId;

    /**
     * 报告编号，机构原始编号
     */
    @TableField("report_no")
    private String reportNo;

    /**
     * 体检医院/机构
     */
    @TableField("hospital")
    private String hospital;

    /**
     * 报告日期
     */
    @TableField("report_date")
    private LocalDate reportDate;

    /**
     * 原始报告文件 ID，逻辑引用 file-service，不建物理外键
     */
    @TableField("file_id")
    private Long fileId;

    /**
     * 总体小结
     */
    @TableField("summary")
    private String summary;

    /**
     * 机构结论原文
     */
    @TableField("conclusion")
    private String conclusion;

    /**
     * 检查项总数，由 EXAM_ITEM_RESULT 聚合回写，读列表不再 COUNT
     */
    @TableField("item_count")
    private Integer itemCount;

    /**
     * 异常项数，由 EXAM_ITEM_RESULT 聚合回写
     */
    @TableField("abnormal_count")
    private Integer abnormalCount;

    /**
     * 录入方式 manual/ocr/import
     */
    @TableField("source")
    private String source;

    /**
     * 解析状态 pending/parsing/parsed/failed
     */
    @TableField("parse_status")
    private String parseStatus;

    /**
     * 解析失败原因
     */
    @TableField("parse_fail_reason")
    private String parseFailReason;

    /**
     * 解析完成时间
     */
    @TableField("parsed_at")
    private LocalDateTime parsedAt;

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
