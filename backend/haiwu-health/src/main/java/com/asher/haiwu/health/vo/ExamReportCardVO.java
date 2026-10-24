package com.asher.haiwu.health.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 体检报告列表项（API接口文档.md §4.3.3）。排序 {@code report_date DESC, id DESC}。
 *
 * <p>列表**不含指标项**——{@code itemCount}/{@code abnormalCount} 是聚合回写列，列表读它们而不
 * {@code COUNT} 子表（§4.3.3 原文）。指标项只在详情里返回。
 */
@Data
public class ExamReportCardVO {

    private Long id;
    private String reportNo;
    private String hospital;
    private LocalDate reportDate;
    private Integer itemCount;
    private Integer abnormalCount;
    private String summary;
    /** manual/ocr/import；v1.5 恒 manual */
    private String source;
    /** pending/parsing/parsed/failed；v1.5 恒 parsed */
    private String parseStatus;
    private LocalDateTime createdAt;
}
