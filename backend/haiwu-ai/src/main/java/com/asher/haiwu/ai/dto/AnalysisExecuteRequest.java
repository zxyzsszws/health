package com.asher.haiwu.ai.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

/**
 * 提交问卷并触发判定（API接口文档.md §4.4.2 {@code POST /api/v1/ai/tongue-analysis/execute}）。
 *
 * <p>注解只挡「必填」；「{@code code} 必须覆盖该版本量表全部题目」与「{@code score} 在
 * {@code scale.min..max} 内」都在 appservice——它们依赖 {@link com.asher.haiwu.ai.support.QuestionnaireScale}
 * 的内容，注解表达不了，且越界要按 {@code 400} 报出具体题号而不是一句「参数错误」。
 *
 * <p>⚠ 请求里**没有** {@code userId}：归属由 {@code X-User-Id} 决定，{@code recordId}
 * 不属于当前用户时统一 {@code 5001}，不泄露他人数据存在性。
 */
@Data
public class AnalysisExecuteRequest {

    /** TONGUE_RECORD.id；不存在或非本人 → 5001。 */
    @NotNull(message = "记录 ID 必填")
    private Long recordId;

    /** 必须与量表 {@code version} 一致，否则 5004。 */
    @NotBlank(message = "量表版本必填")
    private String questionnaireVersion;

    /** 覆盖量表全部题目，缺失 → 400；同 code 重复提交以最后一次为准。 */
    @NotEmpty(message = "问卷答案不能为空")
    @Valid
    private List<Answer> answers;

    @Data
    public static class Answer {
        @NotBlank(message = "题目编码必填")
        private String code;
        /** 量表 {@code scale.min..max}（v1.5 是 1–5），越界 → 400。 */
        @NotNull(message = "得分必填")
        private Integer score;
    }
}
