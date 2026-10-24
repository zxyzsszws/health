package com.asher.haiwu.health.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 体检报告详情（API接口文档.md §4.3.3）：列表项的全部字段 + {@code conclusion}、{@code parsedAt}
 * 与全部指标项。
 *
 * <p>继承列表项而不是重复声明字段——两者的字段集合是**包含关系**（详情只是多了三块），
 * 分开写会让「列表项加一个字段忘了加进详情」这类不一致长期存在。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ExamReportDetailVO extends ExamReportCardVO {

    private String conclusion;
    private LocalDateTime parsedAt;
    private List<ExamItemVO> items;
}
