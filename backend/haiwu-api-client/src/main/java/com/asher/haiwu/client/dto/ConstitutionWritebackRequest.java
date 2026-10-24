package com.asher.haiwu.client.dto;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 体质判定结果回写（API接口文档.md §5.4 #2）。
 *
 * <p>{@code analysisId} 是幂等键：同一个分析重复回写，health 侧返回 {@code changed=false} 且
 * **不覆盖**已有结论（两个分析互相打架时，先到者为准）。
 *
 * <p>{@code constitutionSource} 白名单 {@code tongue}/{@code questionnaire}/{@code doctor}；
 * v1.5 恒 {@code questionnaire}（Q5 决策：不做图像识别）。
 */
@Data
public class ConstitutionWritebackRequest {

    /** TONGUE_ANALYSIS.id 的字符串形式，幂等键 */
    private String analysisId;
    /** 九体质常量之一，越界 → 400 */
    private String primaryConstitution;
    /** 证型倾向，≤64 字，可空 */
    private String mainSyndrome;
    private String constitutionSource;
    private LocalDateTime constitutionAt;
}
