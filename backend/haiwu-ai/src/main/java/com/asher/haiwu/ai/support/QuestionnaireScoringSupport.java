package com.asher.haiwu.ai.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/**
 * 问卷量表 → 九维得分 → 体质判定 → 报告文案（API接口文档.md §4.4.2）。
 *
 * <p>纯函数，不碰 DB、不发 Feign：入参是答案与量表，出参是可直接落库的
 * {@code constitution_scores} / {@code cause_analysis} / {@code summary} / {@code suggestion}
 * 与 {@code CARE_PLAN.advice_json}。这样「同一份答案永远算出同一份结果」是可测的，
 * 也是 {@code analysisId} 幂等的前提——重放不会因为知识库改动而漂移。
 *
 * <p><b>算分按量表 min/max 现算</b>：{@code rules.scoring} 原文的 {@code 6-value} 与
 * {@code (原始分-1)/4*100} 里的 6 和 4 都是 {@code scale.min=1}/{@code scale.max=5} 的推导值。
 * 这里写成 {@code (min+max)-value} 与 {@code (raw-min)/(max-min)*100}，换一版 1–4 分制量表不会静默算错。
 *
 * <p><b>九维数组不排序</b>：{@code constitution_scores} 必须按 {@link AiConstants#CONSTITUTIONS}
 * 顺序恰好 9 个元素（前端雷达图顶点顺序与之绑定），{@code rank} 才是名次字段。名次在数组之外
 * 单独排序算出，再回填——直接对数组排序会让雷达图变成「由大到小的折线」，与顶点顺序错位。
 *
 * <p><b>{@code confidence} 恒 {@code null}</b>：文档给了 {@code decimal(5,2)} 的列与
 * {@code "87.40"} 的示例，但**没有任何一处给出公式**，而 §4.4.2 同时写明「为 {@code null} 时前端
 * 不显示置信度区块（DB 列可空即为此设计）」。自评问卷是用户自述，不存在「判定置信度」这一测量量；
 * 编一个从分差推导的数字会让报告页显示一个没有含义的百分比。所以这里返回 {@code null}，
 * 由前端隐藏该区块——这是文档设计好的路径，不是缺失实现。将来接入图像识别时，
 * 置信度应由识别引擎给出，那时才填这一列。
 *
 * <p><b>{@code syndrome} 由体质名派生</b>：§4.4.2 的示例是 {@code primaryConstitution="气虚质"} +
 * {@code syndrome="脾肺气虚"}，但**没有任何体质 → 证型映射表**。这里按「首位体质（+ 兼次要体质）」
 * 生成，与前端 {@code TongueReport.vue} 的 {@code syndrome.includes('气虚')}/{@code '痰湿'} 选品逻辑一致。
 */
public final class QuestionnaireScoringSupport {

    private QuestionnaireScoringSupport() {
    }

    /** 兼夹连接词，与前端 mock 的 {@code '气虚质兼痰湿'} 同口径。 */
    private static final String SECONDARY_JOINER = "兼";

    /** 百分制换算的中间精度；先算到 2 位再取整，避免浮点尾差把 78 算成 77。 */
    private static final int PERCENT_SCALE = 2;

    /**
     * 算分与判定。
     *
     * @param answers 已通过「覆盖全量表 / 分值在 min..max」校验的答案（code → score）
     * @return 判定结果，含 9 维有序得分、首位/次要体质与报告文案
     */
    public static Result score(Map<String, Integer> answers) {
        Map<String, Integer> rawScores = rawScoresByConstitution(answers);

        // 1) 按九体质固定顺序算百分制得分——顺序即写库顺序，绝不重排
        List<Score> scores = new ArrayList<>(AiConstants.CONSTITUTIONS.size());
        for (String constitution : AiConstants.CONSTITUTIONS) {
            scores.add(new Score(constitution, toPercent(rawScores.get(constitution))));
        }

        // 2) 名次单独排（并列按固定顺序，保证同一份答案名次稳定）
        List<Score> byDescending = new ArrayList<>(scores);
        byDescending.sort(Comparator.comparingInt(Score::getScore).reversed());
        Map<String, Integer> ranks = new LinkedHashMap<>();
        for (int i = 0; i < byDescending.size(); i++) {
            ranks.put(byDescending.get(i).getName(), i + 1);
        }
        for (Score score : scores) {
            score.rank = ranks.get(score.getName());
        }

        // 3) 平和质最高 → 平和；否则最高分的偏颇体质为首位体质
        Score top = byDescending.get(0);
        boolean peaceful = AiConstants.CONSTITUTION_PEACEFUL.equals(top.getName());
        String primary = top.getName();

        // 4) 次要体质：取分数第二高者，非平和，且得分 ≥ 首位得分 × secondaryThresholdRatio
        String secondary = null;
        if (!peaceful && byDescending.size() > 1) {
            int threshold = BigDecimal.valueOf(top.getScore())
                .multiply(QuestionnaireScale.SECONDARY_THRESHOLD_RATIO)
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();
            Score runnerUp = byDescending.get(1);
            if (!AiConstants.CONSTITUTION_PEACEFUL.equals(runnerUp.getName())
                && runnerUp.getScore() >= threshold) {
                secondary = runnerUp.getName();
            }
        }

        return new Result(scores, primary, secondary, peaceful,
            syndromeOf(primary, secondary), causesOf(primary, secondary));
    }

    /** 体质 → 该体质的原始分均值（同体质多题取均值，v1.5 九体质各 1 题）。 */
    private static Map<String, Integer> rawScoresByConstitution(Map<String, Integer> answers) {
        Map<String, Integer> raw = new LinkedHashMap<>();
        QuestionnaireScale.BY_CONSTITUTION.forEach((constitution, items) -> {
            int sum = 0;
            int count = 0;
            for (QuestionnaireScale.Item item : items) {
                Integer value = answers.get(item.getCode());
                if (value == null) {
                    continue;
                }
                sum += item.isReversed()
                    ? (QuestionnaireScale.MIN_SCORE + QuestionnaireScale.MAX_SCORE) - value
                    : value;
                count++;
            }
            // 缺题已在入口拦下（400），这里的兜底只是让纯函数不因脏入参 NPE
            raw.put(constitution, count == 0 ? QuestionnaireScale.MIN_SCORE : sum / count);
        });
        return raw;
    }

    /** 原始分 → 百分制整数；{@code (raw - min) / (max - min) * 100}。 */
    private static int toPercent(int raw) {
        int span = QuestionnaireScale.MAX_SCORE - QuestionnaireScale.MIN_SCORE;
        if (span <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(raw - QuestionnaireScale.MIN_SCORE)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(span), PERCENT_SCALE, RoundingMode.HALF_UP)
            .setScale(0, RoundingMode.HALF_UP)
            .intValue();
    }

    /**
     * 证型描述：首位体质，有次要体质时拼「兼」。
     *
     * <p>截断到 {@link AiConstants#SYNDROME_MAX_LENGTH}：{@code syndrome varchar(64)}，
     * 九体质名各 3 字，拼起来远不到上限，这里的截断是防御而非预期路径。
     */
    private static String syndromeOf(String primary, String secondary) {
        String syndrome = secondary == null
            ? primary
            : primary + SECONDARY_JOINER + secondary;
        return syndrome.length() <= AiConstants.SYNDROME_MAX_LENGTH
            ? syndrome
            : syndrome.substring(0, AiConstants.SYNDROME_MAX_LENGTH);
    }

    /**
     * 成因列表：首位体质给一条，次要体质再给一条（{@code cause + evidence}）。
     *
     * <p>{@code evidence} 写「问卷自评」而不是编造题号——v1.5 的量表是单题制，
     * 一条成因对应的题目会随正式量表变化，写死题号会在量表升级后指向错误题目。
     */
    private static List<Cause> causesOf(String primary, String secondary) {
        List<Cause> causes = new ArrayList<>(2);
        addCause(causes, primary);
        addCause(causes, secondary);
        return List.copyOf(causes);
    }

    private static void addCause(List<Cause> causes, String constitution) {
        if (constitution == null) {
            return;
        }
        ConstitutionKnowledge.Profile profile = ConstitutionKnowledge.BY_CONSTITUTION.get(constitution);
        if (profile == null || profile.getCause() == null) {
            // 平和质无「偏颇成因」——报告页的成因区块留空比写一句「无」更合适
            return;
        }
        causes.add(new Cause(profile.getCause(), "问卷自评"));
    }

    /** 一个体质的得分与名次；{@code rank} 由 {@link #score} 回填。 */
    @Getter
    public static final class Score {

        private final String name;
        private final int score;
        private int rank;

        private Score(String name, int score) {
            this.name = name;
            this.score = score;
        }
    }

    /** 成因条目（§4.4.2 {@code causes[]} 的元素形状）。 */
    @Getter
    public static final class Cause {

        private final String cause;
        private final String evidence;

        private Cause(String cause, String evidence) {
            this.cause = cause;
            this.evidence = evidence;
        }
    }

    /** 判定结果。 */
    @Getter
    public static final class Result {

        /** 恰好 9 个，顺序 = {@link AiConstants#CONSTITUTIONS}，**未按分数排序**。 */
        private final List<Score> scores;
        private final String primaryConstitution;
        private final String secondaryConstitution;
        /** 平和质最高时为 true：报告页此时不展示「偏颇体质」相关的文案与方案。 */
        private final boolean peaceful;
        private final String syndrome;
        private final List<Cause> causes;

        private Result(List<Score> scores, String primaryConstitution, String secondaryConstitution,
                       boolean peaceful, String syndrome, List<Cause> causes) {
            this.scores = List.copyOf(scores);
            this.primaryConstitution = primaryConstitution;
            this.secondaryConstitution = secondaryConstitution;
            this.peaceful = peaceful;
            this.syndrome = syndrome;
            this.causes = causes;
        }

        /** 报告页的概述：首位体质 + 兼夹的概述拼起来。 */
        public String summary() {
            ConstitutionKnowledge.Profile primary = ConstitutionKnowledge.BY_CONSTITUTION
                .get(primaryConstitution);
            StringBuilder text = new StringBuilder(primary == null ? "" : primary.getSummary());
            if (secondaryConstitution != null) {
                ConstitutionKnowledge.Profile secondary = ConstitutionKnowledge.BY_CONSTITUTION
                    .get(secondaryConstitution);
                if (secondary != null) {
                    text.append("；兼").append(secondary.getSummary());
                }
            }
            return text.toString();
        }

        /** 报告页的建议：首位体质 + 兼夹的建议拼起来，截断到 {@code suggestion varchar(512)}。 */
        public String suggestion() {
            ConstitutionKnowledge.Profile primary = ConstitutionKnowledge.BY_CONSTITUTION
                .get(primaryConstitution);
            StringBuilder text = new StringBuilder(primary == null ? "" : primary.getSuggestion());
            if (secondaryConstitution != null) {
                ConstitutionKnowledge.Profile secondary = ConstitutionKnowledge.BY_CONSTITUTION
                    .get(secondaryConstitution);
                if (secondary != null) {
                    text.append("；").append(secondary.getSuggestion());
                }
            }
            String value = text.toString();
            return value.length() <= AiConstants.SUGGESTION_MAX_LENGTH
                ? value
                : value.substring(0, AiConstants.SUGGESTION_MAX_LENGTH);
        }

        /**
         * 调理方案的建议分组：首位体质四组，次要体质的饮食条目**并入首位体质的饮食组**
         * （不是再开一组）——{@code groupCode} 是分组标识，两组都叫 {@code diet} 会让前端把
         * 「饮食」渲染两遍。条目总量仍远低于 health 侧 40 条上限。
         */
        public List<AdviceGroup> adviceGroups() {
            List<AdviceGroup> groups = new ArrayList<>(4);
            appendGroups(groups, primaryConstitution, true);
            if (secondaryConstitution != null) {
                appendGroups(groups, secondaryConstitution, false);
            }
            return groups;
        }

        private void appendGroups(List<AdviceGroup> groups, String constitution, boolean allGroups) {
            ConstitutionKnowledge.Profile profile = ConstitutionKnowledge.BY_CONSTITUTION.get(constitution);
            if (profile == null) {
                return;
            }
            for (Map.Entry<String, List<String>> entry : profile.getAdvice().entrySet()) {
                if (allGroups) {
                    groups.add(new AdviceGroup(entry.getKey(), entry.getValue()));
                    continue;
                }
                if (!"diet".equals(entry.getKey())) {
                    continue;
                }
                for (int i = 0; i < groups.size(); i++) {
                    AdviceGroup existing = groups.get(i);
                    if ("diet".equals(existing.getGroupCode())) {
                        List<String> merged = new ArrayList<>(existing.getContent());
                        merged.addAll(entry.getValue());
                        groups.set(i, new AdviceGroup(existing.getGroupCode(), merged));
                        return;
                    }
                }
            }
        }
    }

    /** 建议分组（与 {@code CarePlanCreateRequest.AdviceGroup} 的 {@code groupCode/content} 对齐）。 */
    @Getter
    public static final class AdviceGroup {

        private final String groupCode;
        private final List<String> content;

        private AdviceGroup(String groupCode, List<String> content) {
            this.groupCode = groupCode;
            this.content = content;
        }
    }
}
