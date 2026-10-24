package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 体征明细列表项（API接口文档.md §4.3.2 分页接口）。
 *
 * <p>比卡片多 {@code id}/{@code source}/{@code remark}/{@code createdAt}——明细页要能删单条、
 * 能显示「晨起空腹」这类备注。{@code displayValue} 与卡片同口径。
 */
@Data
public class VitalRecordVO {

    private Long id;
    private String type;
    private String label;
    private String unit;
    private BigDecimal value1;
    private BigDecimal value2;
    private String displayValue;
    private LocalDateTime measuredAt;
    private String abnormalState;
    private String source;
    private String remark;
    private LocalDateTime createdAt;
}
