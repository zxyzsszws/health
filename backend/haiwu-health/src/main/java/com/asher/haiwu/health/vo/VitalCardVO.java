package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 仪表盘五卡中的一项（API接口文档.md §4.3.2）。
 *
 * <p>五卡**固定按 {@code blood_pressure, blood_sugar, weight, sleep, heart_rate} 顺序返回 5 项**，
 * 无数据也返回（{@code value1=null}），前端不必再补空卡。
 *
 * <p>{@code delta1}/{@code delta2}/{@code trend} 是查询期算的（实体注释：不落库）。前端 mock 的
 * {@code delta} 混合了 {@code "+4 / +1"} 与 {@code "持平"} 两种语义，切换后废除。
 *
 * <p>{@code displayValue} 是**唯一允许服务端拼展示语义的字段**：血压的 {@code "132/84"} 拼接规则
 * 不该让前端各自实现（§4.3.2 原文）。
 */
@Data
public class VitalCardVO {

    private String type;
    private String label;
    private String unit;

    private BigDecimal value1;
    /** 仅血压有值，其余类型恒 null */
    private BigDecimal value2;

    private String displayValue;
    private LocalDateTime measuredAt;

    /** 上一次测量值；只有一次记录时三项（prev/delta）全为 null */
    private BigDecimal prevValue1;
    private BigDecimal prevValue2;
    private BigDecimal delta1;
    private BigDecimal delta2;

    /** up/down/flat；没有上一次记录时为 null（没有参照就没有趋势） */
    private String trend;

    /** normal/watch/high/low，来自写入时落库的 {@code abnormal_state} */
    private String abnormalState;
    /** 服务端建议文案，无建议为 null */
    private String note;
    /** 该类型的记录总数 */
    private Integer recordCount;
}
