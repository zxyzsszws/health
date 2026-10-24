package com.asher.haiwu.health.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 单条体征录入（API接口文档.md §4.3.2）。
 *
 * <p>注解只挡「必填」与「非负」；跨字段规则（{@code value2} 仅血压可用、{@code unit} 按
 * {@code type} 校验、{@code measuredAt} 不能是未来、{@code source} 只接受 {@code manual}）
 * 都在 appservice——它们要么依赖 {@code type} 的取值，要么需要当前时间，注解表达不了。
 *
 * <p>⚠ {@code deviceName}/{@code deviceId} **刻意不在入参里**：{@code USER_DEVICE} 表不存在
 * （悬空引用），v1.5 决定接口不接受，避免前端出现无法校验的自由文本链路（§4.3.2）。
 */
@Data
public class VitalRecordCreateRequest {

    /** blood_pressure / blood_sugar / weight / sleep / heart_rate，否则 3101 */
    @NotBlank(message = "体征类型必填")
    private String type;

    @NotNull(message = "数值必填")
    @DecimalMin(value = "0", message = "数值不能为负")
    private BigDecimal value1;

    /** 仅血压（舒张压）；其余类型传入 → 3102 */
    @DecimalMin(value = "0", message = "数值不能为负")
    private BigDecimal value2;

    /** 按 type 校验：mmHg / mmol/L / kg / 小时 / 次/分 */
    @NotBlank(message = "单位必填")
    @Size(max = 16, message = "单位过长")
    private String unit;

    /** yyyy-MM-dd HH:mm:ss；不得晚于当前时间（3103）、不得早于 5 年前 */
    @NotNull(message = "测量时间必填")
    private LocalDateTime measuredAt;

    /** v1.5 只接受 manual（默认），其余 → 8206 */
    private String source;

    @Size(max = 255, message = "备注最多 255 字")
    private String remark;
}
