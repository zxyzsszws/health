package com.asher.haiwu.health.support;

import java.math.BigDecimal;

/**
 * 体征判定阈值与展示口径（API接口文档.md §4.3.2）。
 *
 * <p><b>为什么是常量而不是 SYS_CONFIG</b>：{@code SYS_CONFIG} 归 {@code haiwu_user}，本服务的数据源
 * 只有 {@code haiwu_health}，跨库直读违反路线 §2 铁律；§5.2 的调用矩阵是封闭清单，没有
 * {@code health → user} 的配置读取边。§4.3.2 原文也写了「常量表随实现进 Nacos 配置，不进 DB」，
 * 所以 P3 把阈值固化为常量，P5 接配置中心时只换取值来源，调用方不变。
 *
 * <p>⚠ 本文档不承诺医学准确性（§4.3.2 原文）。阈值只服务「正常/关注/偏高/偏低」四档展示。
 *
 * <p>{@code abnormal_state} 在**写入时**算好落库（列存在且有 CHECK），{@code delta}/{@code trend}
 * 在**查询时**算（实体注释原文：「delta 与 trend 由查询期计算，不落库」）。
 */
public final class VitalThresholdSupport {

    private VitalThresholdSupport() {
    }

    /** 血压：≥140/90 偏高；130–139 或 85–89 关注；<90/60 偏低。 */
    private static final BigDecimal BP_HIGH_SYSTOLIC = new BigDecimal("140");
    private static final BigDecimal BP_HIGH_DIASTOLIC = new BigDecimal("90");
    private static final BigDecimal BP_WATCH_SYSTOLIC = new BigDecimal("130");
    private static final BigDecimal BP_WATCH_DIASTOLIC = new BigDecimal("85");
    private static final BigDecimal BP_LOW_SYSTOLIC = new BigDecimal("90");
    private static final BigDecimal BP_LOW_DIASTOLIC = new BigDecimal("60");

    /** 血糖（mmol/L，非空腹通用口径）：≥7.0 偏高；6.1–6.9 关注；<3.9 偏低。 */
    private static final BigDecimal SUGAR_HIGH = new BigDecimal("7.0");
    private static final BigDecimal SUGAR_WATCH = new BigDecimal("6.1");
    private static final BigDecimal SUGAR_LOW = new BigDecimal("3.9");

    /** 睡眠（小时）：<5 偏低；5–6 关注；>10 关注。 */
    private static final BigDecimal SLEEP_LOW = new BigDecimal("5");
    private static final BigDecimal SLEEP_WATCH = new BigDecimal("6");
    private static final BigDecimal SLEEP_LONG = new BigDecimal("10");

    /** 心率（次/分）：>100 偏高；90–100 关注；<60 偏低。 */
    private static final BigDecimal HR_HIGH = new BigDecimal("100");
    private static final BigDecimal HR_WATCH = new BigDecimal("90");
    private static final BigDecimal HR_LOW = new BigDecimal("60");

    /** 体重无通用阈值：只展示，不判异常。 */
    private static final String STATE_NORMAL = "normal";
    private static final String STATE_WATCH = "watch";
    private static final String STATE_HIGH = "high";
    private static final String STATE_LOW = "low";

    /**
     * 判定一次测量。
     *
     * @param type   五值之一（调用方已校验）
     * @param value1 主数值
     * @param value2 仅血压使用，其余为 {@code null}
     */
    public static String judge(String type, BigDecimal value1, BigDecimal value2) {
        if (value1 == null) {
            return null;
        }
        return switch (type) {
            case "blood_pressure" -> judgeBloodPressure(value1, value2);
            case "blood_sugar" -> judgeBloodSugar(value1);
            case "sleep" -> judgeSleep(value1);
            case "heart_rate" -> judgeHeartRate(value1);
            // weight：无阈值表，恒定 normal（§4.3.2 未给体重区间）
            default -> STATE_NORMAL;
        };
    }

    private static String judgeBloodPressure(BigDecimal systolic, BigDecimal diastolic) {
        if (diastolic == null) {
            return STATE_NORMAL;
        }
        if (systolic.compareTo(BP_HIGH_SYSTOLIC) >= 0 || diastolic.compareTo(BP_HIGH_DIASTOLIC) >= 0) {
            return STATE_HIGH;
        }
        if (systolic.compareTo(BP_LOW_SYSTOLIC) < 0 || diastolic.compareTo(BP_LOW_DIASTOLIC) < 0) {
            return STATE_LOW;
        }
        if (systolic.compareTo(BP_WATCH_SYSTOLIC) >= 0 || diastolic.compareTo(BP_WATCH_DIASTOLIC) >= 0) {
            return STATE_WATCH;
        }
        return STATE_NORMAL;
    }

    private static String judgeBloodSugar(BigDecimal value) {
        if (value.compareTo(SUGAR_HIGH) >= 0) {
            return STATE_HIGH;
        }
        if (value.compareTo(SUGAR_LOW) < 0) {
            return STATE_LOW;
        }
        return value.compareTo(SUGAR_WATCH) >= 0 ? STATE_WATCH : STATE_NORMAL;
    }

    private static String judgeSleep(BigDecimal value) {
        if (value.compareTo(SLEEP_LOW) < 0) {
            return STATE_LOW;
        }
        if (value.compareTo(SLEEP_WATCH) < 0 || value.compareTo(SLEEP_LONG) > 0) {
            return STATE_WATCH;
        }
        return STATE_NORMAL;
    }

    private static String judgeHeartRate(BigDecimal value) {
        if (value.compareTo(HR_HIGH) > 0) {
            return STATE_HIGH;
        }
        if (value.compareTo(HR_LOW) < 0) {
            return STATE_LOW;
        }
        return value.compareTo(HR_WATCH) >= 0 ? STATE_WATCH : STATE_NORMAL;
    }

    /**
     * 卡片上的 {@code note}（服务端建议文案）。DB 无对应列——{@code remark} 是用户自己写的备注，
     * 两者语义不同，因此 {@code note} 在查询期由 {@code abnormalState} 派生，不落库。
     */
    public static String note(String type, String abnormalState) {
        if (abnormalState == null || STATE_NORMAL.equals(abnormalState)) {
            return null;
        }
        boolean high = STATE_HIGH.equals(abnormalState);
        boolean low = STATE_LOW.equals(abnormalState);
        return switch (type) {
            case "blood_pressure" -> high ? "血压偏高，建议连续三晨复测并咨询医生"
                : low ? "血压偏低，注意起身放缓、避免空腹久站"
                : "血压处于关注区间，建议连续三晨复测";
            case "blood_sugar" -> high ? "血糖偏高，建议复测并关注饮食结构"
                : low ? "血糖偏低，注意规律进餐"
                : "血糖处于关注区间，建议空腹复测";
            case "sleep" -> low ? "睡眠时长偏短，建议固定作息"
                : high ? "睡眠时长偏长，留意日间精神状态"
                : "睡眠时长略短，建议固定作息";
            case "heart_rate" -> high ? "静息心率偏高，建议静坐后复测"
                : low ? "静息心率偏低，若无不适可继续观察"
                : "心率处于关注区间，建议静坐后复测";
            default -> null;
        };
    }

    /**
     * {@code trend} 的「持平」判定阈值：差值绝对值小于该值即 {@code flat}（§4.3.2）。
     * 体重与睡眠用更小的刻度，血压心率用更大的刻度——否则每天 1 mmHg 的波动都会被标成趋势。
     */
    public static BigDecimal flatThreshold(String type) {
        return switch (type) {
            case "blood_pressure" -> new BigDecimal("2");
            case "weight" -> new BigDecimal("0.1");
            case "sleep" -> new BigDecimal("0.5");
            case "heart_rate" -> new BigDecimal("3");
            default -> new BigDecimal("0.2");
        };
    }
}
