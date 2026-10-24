package com.asher.haiwu.health.support;

import java.math.BigDecimal;

/**
 * 数值展示口径（API接口文档.md §4.3.2 / §4.3.3）。
 *
 * <p>全站 {@code BigDecimal} 由 {@code JacksonConfig} 统一写成字符串并保留 DB 小数位（R4），
 * 所以 VO 上不需要再做任何格式化。本类只处理**唯一允许服务端拼展示语义的字段**
 * ——{@code displayValue}（§4.3.2 原文）。
 */
public final class DisplaySupport {

    private DisplaySupport() {
    }

    /**
     * 卡片展示串：血压 {@code "132/84"}，其余去尾零 {@code "71.2"}。
     *
     * <p>去尾零用 {@code stripTrailingZeros().toPlainString()} 而不是 {@code toString()}：
     * 后者会把 {@code 100.00} 输出成 {@code "1E+2"}。
     */
    public static String displayValue(String type, BigDecimal value1, BigDecimal value2) {
        if (value1 == null) {
            return null;
        }
        if (HealthConstants.VITAL_BLOOD_PRESSURE.equals(type) && value2 != null) {
            return trim(value1) + "/" + trim(value2);
        }
        return trim(value1);
    }

    /** 去尾零的普通记数法字符串；null 原样返回。 */
    public static String trim(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.stripTrailingZeros().toPlainString();
    }

    /** 差值字符串：可为负，保留两位小数（与 {@code decimal(10,2)} 同口径）。 */
    public static BigDecimal delta(BigDecimal current, BigDecimal previous) {
        if (current == null || previous == null) {
            return null;
        }
        return current.subtract(previous);
    }

    /**
     * 趋势方向：{@code up}/{@code down}/{@code flat}。差值为 {@code null}（无上一次记录）时也返回
     * {@code null}——没有参照就没有趋势，硬塞 {@code flat} 会让前端误显示「持平」。
     */
    public static String trend(String type, BigDecimal delta) {
        if (delta == null) {
            return null;
        }
        if (delta.abs().compareTo(VitalThresholdSupport.flatThreshold(type)) < 0) {
            return "flat";
        }
        return delta.signum() > 0 ? "up" : "down";
    }
}
