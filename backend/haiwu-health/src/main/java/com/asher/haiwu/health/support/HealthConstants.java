package com.asher.haiwu.health.support;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 健康域常量表（API接口文档.md §1.7 / §4.3）。
 *
 * <p><b>为什么是常量而不是表</b>：v1.5 不建 {@code CONSTITUTION} 字典表（数据库设计 v1.5 §0 归入
 * 折叠类 D），九体质名与顺序以本文档 §1.7 为唯一定义处；体征类型与单位同理，DB 只有 CHECK 没有
 * 字典表。把这些搬进代码让「校验」「展示」「雷达图顶点顺序」三处共用同一份数据，而不是各写一遍。
 *
 * <p><b>九体质顺序不可改</b>：前端雷达图顶点与 {@code TONGUE_ANALYSIS.constitution_scores}
 * 一一对应，两边都不得自行排序（数据库设计 v1.5:249）。这里是服务端那一半的锚点。
 */
public final class HealthConstants {

    private HealthConstants() {
    }

    // ---------------- 九体质 ----------------

    /**
     * 固定顺序：气虚、痰湿、阳虚、平和、湿热、气郁、阴虚、血瘀、特禀。
     * 与 {@code constitution_questionnaire_json.constitutionOrder} 逐字一致。
     */
    public static final List<String> CONSTITUTIONS = List.of(
        "气虚质", "痰湿质", "阳虚质", "平和质", "湿热质", "气郁质", "阴虚质", "血瘀质", "特禀质");

    public static final String CONSTITUTION_PEACEFUL = "平和质";

    public static final Set<String> CONSTITUTION_SET = Set.copyOf(CONSTITUTIONS);

    // ---------------- 体征 ----------------

    /** 仪表盘五卡固定顺序（§4.3.2）：无数据也按此顺序返回 5 项。 */
    public static final List<String> VITAL_TYPES = List.of(
        "blood_pressure", "blood_sugar", "weight", "sleep", "heart_rate");

    public static final Set<String> VITAL_TYPE_SET = Set.copyOf(VITAL_TYPES);

    public static final String VITAL_BLOOD_PRESSURE = "blood_pressure";

    /** 卡片中文名，键与 {@link #VITAL_TYPES} 对应。 */
    public static final Map<String, String> VITAL_LABELS = Map.of(
        "blood_pressure", "血压",
        "blood_sugar", "血糖",
        "weight", "体重",
        "sleep", "睡眠",
        "heart_rate", "心率");

    /** 单位白名单：DB 无 CHECK，服务层按 type 校验（§4.3.2）。 */
    public static final Map<String, String> VITAL_UNITS = Map.of(
        "blood_pressure", "mmHg",
        "blood_sugar", "mmol/L",
        "weight", "kg",
        "sleep", "小时",
        "heart_rate", "次/分");

    /** 趋势 `days` 允许范围：1–90，默认 14（§4.3.2 示例值）。 */
    public static final int TREND_DEFAULT_DAYS = 14;
    public static final int TREND_MAX_DAYS = 90;

    /** 批量录入上限（§4.3.2）。 */
    public static final int VITAL_BATCH_MAX = 200;

    /** 测量时间最早可回溯年数（§4.3.2「不得早于 5 年前」）。 */
    public static final int MEASURED_AT_MAX_YEARS_AGO = 5;

    /** v1.5 只接受手工录入，其余来源一律 8206。 */
    public static final String VITAL_SOURCE_MANUAL = "manual";

    // ---------------- 档案 ----------------

    /** 血型白名单（§4.3.1）。 */
    public static final Set<String> BLOOD_TYPES = Set.of("A", "B", "AB", "O");

    /** 字符串数组的单元素字数上限与条数上限（数据库设计 v1.5 服务层约定）。 */
    public static final int ARRAY_ELEMENT_MAX_LENGTH = 64;
    public static final int ARRAY_MAX_ITEMS = 50;

    public static final String PROFILE_STATUS_ACTIVE = "active";

    // ---------------- 体检报告 ----------------

    /** 异常标记四值，比前端 mock 多一个 critical（§4.3.3）。 */
    public static final Set<String> ABNORMAL_FLAGS = Set.of("normal", "high", "low", "critical");

    /** 手工录入报告固定 source / parse_status（§4.3.3）。 */
    public static final String REPORT_SOURCE_MANUAL = "manual";
    public static final String REPORT_PARSE_STATUS_PARSED = "parsed";

    // ---------------- 调理方案 ----------------

    /** 建议分组编码白名单（§4.3.4），越界 → 3302。 */
    public static final List<String> ADVICE_GROUP_CODES = List.of(
        "diet", "exercise", "acupoint", "routine", "other");

    /** 分组默认中文名与图标，AI 未指定时补上（§4.3.4 响应示例）。 */
    public static final Map<String, String> ADVICE_GROUP_TITLES = orderedMap(
        "diet", "饮食", "exercise", "运动", "acupoint", "穴位", "routine", "起居", "other", "其他");

    public static final Map<String, String> ADVICE_GROUP_ICONS = orderedMap(
        "diet", "bowl-food", "exercise", "figure-run", "acupoint", "hand-pointer",
        "routine", "moon-stars", "other", "sparkles");

    /** 条目总数上限，越界 → 3303。 */
    public static final int ADVICE_ENTRY_MAX = 40;

    /** 方案来源与状态。 */
    public static final String CARE_PLAN_SOURCE_AI = "ai_tongue";
    public static final String CARE_PLAN_STATUS_ACTIVE = "active";
    public static final String CARE_PLAN_STATUS_ARCHIVED = "archived";

    private static Map<String, String> orderedMap(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return Map.copyOf(map);
    }
}
