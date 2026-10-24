package com.asher.haiwu.ai.support;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/**
 * 体质自评量表的 ai 侧镜像（API接口文档.md §3.1 第 17 键 {@code constitution_questionnaire_json}）。
 *
 * <p><b>为什么不读 {@code SYS_CONFIG}</b>：该表在 {@code haiwu_user}，而 §5.2 的调用矩阵是**封闭列表**，
 * 没有 {@code ai → user} 这条边；跨 schema 直读又违反路线 §2 的铁律。所以量表按 §4.3.2 同一取舍
 * 「常量表随实现进配置，不进 DB」镜像成代码常量，由 {@link #VERSION} 与请求里的
 * {@code questionnaireVersion} 对齐——两边漂移会被 {@code 5004} 当场拦下，不会静默算错。
 *
 * <p><b>为什么公式也在这里</b>：{@code rules.scoring} 的原文是「单题原始分 reversed 时取 6-value，
 * 否则取 value；该体质得分 = (原始分-1)/4\*100，取整」。式中的 {@code 6} 与 {@code 4} 是
 * {@code scale.min=1}/{@code scale.max=5} 的推导值，这里**按 min/max 现算**而不是抄死数字
 * ——否则换一版 1–4 分制量表就会静默算错（{@link QuestionnaireScoringSupport}）。
 *
 * <p>v1.5 种子是演示级简版：九体质各 1 题共 9 题（{@code mysql/init/01_user.sql}）。正式 60+ 题量表
 * 在 v2 接入，届时**只增 {@link #ITEMS}、{@link #VERSION} 递增**，本类其余结构不变。
 */
public final class QuestionnaireScale {

    private QuestionnaireScale() {
    }

    /** 与 {@code mysql/init/01_user.sql} 的 {@code constitution_questionnaire_json.version} 逐字一致。 */
    public static final String VERSION = "1.0";

    public static final String TITLE = "中医体质自评（简版）";

    /** 量表分值下界；{@code reversed} 的翻转基准 = min + max。 */
    public static final int MIN_SCORE = 1;

    /** 量表分值上界。 */
    public static final int MAX_SCORE = 5;

    /** {@code rules.secondaryThresholdRatio}：次要体质得分不得低于首位得分的 60%。 */
    public static final BigDecimal SECONDARY_THRESHOLD_RATIO = new BigDecimal("0.6");

    /**
     * 题目，顺序与种子一致。{@code reversed=true} 表示该题反向计分（答「总是」代表气虚倾向**轻**）。
     *
     * <p>九体质各一题——不是「九题测九维」的巧合，而是种子刻意按体质分组的演示级简版；
     * 正式量表同一体质会有多题，{@link QuestionnaireScoringSupport} 已按「同体质多题取均值」实现。
     */
    public static final List<Item> ITEMS = List.of(
        new Item("QX1", "气虚质", "您精力充沛吗？", true),
        new Item("QY1", "阳虚质", "您怕冷、手足发凉吗？", false),
        new Item("QYU1", "气郁质", "您感到闷闷不乐、情绪低沉吗？", false),
        new Item("QS1", "痰湿质", "您感到胸闷或腹部胀满吗？", false),
        new Item("QR1", "湿热质", "您感到脸部和鼻部油光多吗？", false),
        new Item("QYIN1", "阴虚质", "您手心侧肢体发热吗？", false),
        new Item("QXUE1", "血瘀质", "您面部有色斑吗？", false),
        new Item("QTE1", "特禀质", "您容易过敏吗？", false),
        new Item("QP1", "平和质", "您精力充沛、睡眠良好吗？", false));

    /** 题目编码 → 题目；用于「提交的 code 必须在量表内」的校验。 */
    public static final Map<String, Item> BY_CODE;

    /** 体质 → 该体质的题目列表（可能多题，得分取均值）。 */
    public static final Map<String, List<Item>> BY_CONSTITUTION;

    static {
        Map<String, Item> byCode = new LinkedHashMap<>();
        Map<String, List<Item>> byConstitution = new LinkedHashMap<>();
        for (Item item : ITEMS) {
            byCode.put(item.getCode(), item);
            byConstitution.computeIfAbsent(item.getConstitution(), k -> new java.util.ArrayList<>()).add(item);
        }
        BY_CODE = Map.copyOf(byCode);
        Map<String, List<Item>> frozen = new LinkedHashMap<>();
        byConstitution.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        BY_CONSTITUTION = Map.copyOf(frozen);
    }

    /** 一题量表定义。 */
    @Getter
    public static final class Item {

        private final String code;
        private final String constitution;
        private final String text;
        private final boolean reversed;

        Item(String code, String constitution, String text, boolean reversed) {
            this.code = code;
            this.constitution = constitution;
            this.text = text;
            this.reversed = reversed;
        }
    }
}
