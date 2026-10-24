package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 体检指标项（API接口文档.md §4.3.3）。
 *
 * <p>{@code itemValue}/{@code refText} 是**原文字符串**，兼容 {@code "阴性"}、{@code "+"}、
 * {@code "< 3.37"}；{@code numericValue}/{@code refLow}/{@code refHigh} 是 {@code decimal(12,4)}，
 * 序列化为**四位小数**字符串（{@code "3.6200"}，R4），展示需去尾零——非数值型结果为 {@code null}。
 *
 * <p>{@code abnormalFlag} 有**四个**值（{@code normal}/{@code high}/{@code low}/{@code critical}），
 * 比前端 mock 的 {@code ExamItem.flag} 多一个 {@code critical}，前端映射表必须补齐。
 */
@Data
public class ExamItemVO {

    private Long id;
    private String itemGroup;
    private String itemName;
    private String shortName;
    private String itemValue;
    private String unit;
    private String refText;
    private BigDecimal numericValue;
    private BigDecimal refLow;
    private BigDecimal refHigh;
    private String abnormalFlag;
    private Integer sortOrder;
    private String westernInterpretation;
    private String tcmInterpretation;
}
