package com.asher.haiwu.ai.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 舌象记录（API接口文档.md §4.4.1 的「记录对象」）。
 *
 * <p>{@code imageFileId} 在实体里是 {@code Long}，对外由 §1.4 的序列化规则变成字符串 {@code "0"}
 * ——前端按 {@code string} 接收，与 {@code id} 一族同口径（雪花/自增 ID 超出 JS 安全整数范围）。
 *
 * <p>{@code analysisId} 是**派生字段**：{@code TONGUE_ANALYSIS.tongue_record_id} 反查，
 * 未产出时 {@code null}（§4.4.1）。所以它不在实体上，只在 VO 上。
 *
 * <p>{@code environment} 是结构化对象，源 {@code environment_json}——VO 层不吐原始字符串。
 */
@Data
public class TongueRecordVO {

    private Long id;
    private Long userId;
    private Long healthProfileId;
    /** R12：恒 {@code "0"}。 */
    private Long imageFileId;
    private Long sublingualFileId;
    private String captureSource;
    private LocalDateTime captureTime;
    private String deviceInfo;
    private Environment environment;
    private String status;
    private Integer progress;
    private String failReasonCode;
    private String failReason;
    private Integer retryCount;
    private Integer analysisDurationMs;
    /** 派生：分析结果 ID，未产出时 {@code null}。 */
    private Long analysisId;
    private LocalDateTime createdAt;

    @Data
    public static class Environment {
        private String device;
        private String light;
        private String distance;
    }
}
