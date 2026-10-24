package com.asher.haiwu.client.dto;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 体质回写结果（API接口文档.md §5.4 #2）。
 *
 * <p>{@code changed=false} 表示命中幂等键、本次未改动——调用方据此区分「重复投递」与「真实写入」。
 * 值一律回填**档案当前值**，即便本次未改动，调用方也能直接拿它做展示。
 */
@Data
public class ConstitutionWritebackVO {

    private Long profileId;
    private String analysisId;
    private String primaryConstitution;
    private String mainSyndrome;
    private String constitutionSource;
    private LocalDateTime constitutionAt;
    private boolean changed;
}
