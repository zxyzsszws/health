package com.asher.haiwu.health.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 建档与更新档案的请求体（API接口文档.md §4.3.1），{@code POST} 与 {@code PUT} 共用。
 *
 * <p>全部字段可选：{@code POST} 建档时缺省取 {@code USER} 现值（{@code gender}）；
 * {@code PUT} 时 {@code null} 表示「不改这一项」，不是「清空」。要清空数组请传空数组——
 * 这是两者语义上唯一的差别，靠 {@code null} 与 {@code []} 区分。
 *
 * <p><b>没有 {@code mainConstitution} 一类字段</b>：体质判定结果只能由 §4.4 分析流程经内部接口
 * 回写（§4.3.1 原文「防止前端伪造体质」）。请求体里带了也不会被接收——不是因为做了过滤，
 * 而是 DTO 上根本没有这个字段，Jackson 默认忽略未知属性。
 *
 * <p>数组的「单元素 ≤64 字、每类 ≤50 项」全部由 appservice 校验（{@code List<String>} 的每项长度
 * 没有标准约束注解，而 {@code @Size} 命中会变成 {@code 400}，与文档要求的 {@code 3002} 冲突）。
 */
@Data
public class HealthProfileSaveRequest {

    /** 0 未知 1 男 2 女 */
    @Min(value = 0, message = "性别取值非法")
    @Max(value = 2, message = "性别取值非法")
    private Integer gender;

    /** {@code decimal(5,1)} 上限 9999.9，实际按人体身高取合理区间 */
    @DecimalMin(value = "30.0", message = "身高需在 30–250 cm 之间")
    @DecimalMax(value = "250.0", message = "身高需在 30–250 cm 之间")
    private BigDecimal heightCm;

    @DecimalMin(value = "10.00", message = "目标体重需在 10–500 kg 之间")
    @DecimalMax(value = "500.00", message = "目标体重需在 10–500 kg 之间")
    private BigDecimal targetWeightKg;

    /** A/B/AB/O，白名单在 appservice 校验（违反 → 3002，与数组校验同一个码） */
    private String bloodType;

    /**
     * 三个数组**不标 {@code @Size}**：注解命中会产出 {@code 400}，而 §4.3.1 明确要求
     * 「每类 ≤50 项、单元素 ≤64 字」违反时报 {@code 3002}。条数与元素长度统一在 appservice 校验，
     * 一处判定、一个码值。
     */
    private List<String> allergyHistory;

    private List<String> chronicDisease;

    private List<String> medicalHistory;
}
