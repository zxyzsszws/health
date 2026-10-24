package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

/**
 * 健康档案响应（API接口文档.md §4.3.1）。
 *
 * <p>三个**派生字段**不落库，读时现算：
 * <ul>
 *   <li>{@code currentWeightKg} / {@code weightSourceMeasuredAt} ← {@code VITAL_SIGN_RECORD}
 *       中 {@code type='weight'} 的最新一条。⚠ 档案表没有当前体重列，别去 {@code HEALTH_PROFILE} 找。</li>
 *   <li>{@code age} ← {@code USER.birth_date}，经 §5.2 #7 内部接口取；用户服务不可用时降级为
 *       {@code null} 而不是整页 500。</li>
 * </ul>
 *
 * <p>{@code mainConstitution} 及其后三个字段**只读**：写入只走 §4.4 分析流程的内部回写接口，
 * 前端 {@code PUT} 传了也忽略（§4.3.1）。
 */
@Data
public class HealthProfileVO {

    private Long id;
    private Long userId;
    /** active/merged/archived */
    private String status;
    /** 0 未知 1 男 2 女，保持数字（R5） */
    private Integer gender;
    /** {@code decimal(5,1)} → {@code "175.0"}，保留一位小数（R4） */
    private BigDecimal heightCm;
    private BigDecimal targetWeightKg;
    /** 派生：最新体重记录的 value1，无记录为 null */
    private BigDecimal currentWeightKg;
    /** 派生：最新体重记录的 measuredAt */
    private LocalDateTime weightSourceMeasuredAt;
    /** A/B/AB/O */
    private String bloodType;
    /** 派生：{@code USER.birth_date} 算整岁，无出生日期为 null */
    private Integer age;
    private List<String> allergyHistory;
    private List<String> chronicDisease;
    private List<String> medicalHistory;
    /** 以下四项只读，写入走内部回写接口 */
    private String mainConstitution;
    private String mainSyndrome;
    private String constitutionSource;
    private LocalDateTime constitutionAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
