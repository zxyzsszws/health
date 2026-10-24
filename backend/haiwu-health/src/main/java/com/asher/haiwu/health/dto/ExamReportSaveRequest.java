package com.asher.haiwu.health.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Data;

/**
 * 体检报告录入（API接口文档.md §4.3.3），{@code POST} 与 {@code PUT} 共用。
 *
 * <p>{@code source} / {@code parseStatus} **不在入参里**：v1.5 固定写 {@code manual} 与
 * {@code parsed}，OCR/导入走 {@code 8212}（§4.3.3）。让前端传这两个字段只会制造「传了也被覆盖」
 * 的困惑。
 *
 * <p>{@code itemCount}/{@code abnormalCount} 同理不接收——它们是聚合回写列，由服务端按
 * {@code items[]} 算出来写，前端传什么都会被忽略。
 */
@Data
public class ExamReportSaveRequest {

    @Size(max = 64, message = "报告编号最多 64 字")
    private String reportNo;

    @Size(max = 128, message = "体检机构最多 128 字")
    private String hospital;

    @NotNull(message = "报告日期必填")
    private LocalDate reportDate;

    private String summary;

    @Size(max = 500, message = "机构结论最多 500 字")
    private String conclusion;

    @Valid
    private List<ExamItemSaveRequest> items;

    /**
     * 单个指标项。{@code itemName}/{@code shortName}/{@code itemValue} 三项必填，缺任一 →
     * {@code 3203}（appservice 统一报这个码，而不是 400，便于前端定位到「指标项不完整」）。
     */
    @Data
    public static class ExamItemSaveRequest {

        @Size(max = 128, message = "项目名称最多 128 字")
        private String itemName;

        @Size(max = 32, message = "项目简称最多 32 字")
        private String shortName;

        @Size(max = 64, message = "结果原文最多 64 字")
        private String itemValue;

        @Size(max = 32, message = "单位最多 32 字")
        private String unit;

        @Size(max = 64, message = "参考范围最多 64 字")
        private String refText;

        private BigDecimal numericValue;
        private BigDecimal refLow;
        private BigDecimal refHigh;

        /** normal/high/low/critical，非法值 → 400 */
        private String abnormalFlag;

        @Size(max = 64, message = "项目组最多 64 字")
        private String itemGroup;

        @Size(max = 512, message = "西医解读最多 512 字")
        private String westernInterpretation;

        @Size(max = 512, message = "中医解读最多 512 字")
        private String tcmInterpretation;

        private Integer sortOrder;
    }
}
