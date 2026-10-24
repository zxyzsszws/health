package com.asher.haiwu.ai.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

/**
 * 分析报告（API接口文档.md §4.4.2 的 {@code GET /latest} 与 {@code GET /{id}}，**报告页唯一数据源**）。
 *
 * <p><b>六个中文特征列 v1.5 全部 {@code null}</b>：它们是图像识别产物，本期无生产者。
 * 类型上必须可空，报告页要处理空值态（§4.4.2 硬约束）。
 *
 * <p><b>{@code constitutionScores} 恰好 9 个元素，顺序按 §1.7 常量</b>——前端雷达图顶点顺序
 * 与之一一对应，**前端不得再按分数排序**。名次看 {@code rank}。
 *
 * <p><b>{@code confidence} 是 {@code decimal(5,2)} → 字符串</b>（R4，{@link BigDecimal} 由
 * {@code JacksonConfig} 转 {@code toPlainString}）。为 {@code null} 时前端不显示置信度区块；
 * v1.5 恒 {@code null}，理由见 {@link com.asher.haiwu.ai.support.QuestionnaireScoringSupport}。
 *
 * <p>{@code features} 恒空数组，{@code causes} 由问卷判定函数产出——两者源 {@code feature_json}
 * / {@code cause_analysis}，但对外是结构化形状，不吐 JSON 字符串。
 */
@Data
public class TongueAnalysisVO {

    private Long id;
    private Long tongueRecordId;
    private String primaryConstitution;
    private String secondaryConstitution;
    private List<ConstitutionScoreVO> constitutionScores;

    // ---------------- 图像特征：v1.5 恒 null ----------------
    private String tongueColor;
    private String tongueShape;
    private String coatingColor;
    private String coatingThickness;
    private String toothMark;
    private String sublingualVein;

    /** 源 {@code feature_json}；v1.5 恒 {@code []}。 */
    private List<String> features;
    /** 源 {@code cause_analysis}；v1.5 由问卷判定产出。 */
    private List<CauseVO> causes;

    private String syndrome;
    /** 自评问卷无「判定置信度」这一测量量，v1.5 恒 {@code null}。 */
    private BigDecimal confidence;
    private String summary;
    private String suggestion;
    /** {@code questionnaire}（§4.4.2）；与 {@code engineVersion} 一起承载量表版本，不另加列。 */
    private String engineCode;
    /** 量表 {@code version}，即请求里的 {@code questionnaireVersion}。 */
    private String engineVersion;
    private LocalDateTime analyzedAt;

    /** 九维得分项：{@code name} + 0–100 的 {@code score} + 服务端算的 {@code rank}。 */
    @Data
    public static class ConstitutionScoreVO {
        private String name;
        private Integer score;
        private Integer rank;
    }

    /** 成因条目：{@code cause} 是描述，{@code evidence} 是依据。 */
    @Data
    public static class CauseVO {
        private String cause;
        private String evidence;
    }
}
