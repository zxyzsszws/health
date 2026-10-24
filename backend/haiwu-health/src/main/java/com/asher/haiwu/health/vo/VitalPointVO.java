package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 趋势点（API接口文档.md §4.3.2）。
 *
 * <p>{@code day} 是 {@code "MM-DD"} 无年份，只给 X 轴标签用；**年份信息只有 {@code measuredAt}**，
 * 跨年图表必须用后者。前端原来的 {@code weightSeries: number[]} / {@code sleepSeries: number[]}
 * 是没有日期的裸数组，切换后统一走 {@code points[]}。
 */
@Data
public class VitalPointVO {

    private LocalDateTime measuredAt;
    /** MM-DD */
    private String day;
    private BigDecimal value1;
    /** 仅血压有值 */
    private BigDecimal value2;
}
