package com.asher.haiwu.ai.support;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/**
 * 九体质的成因 / 概述 / 建议 / 调理条目知识库（API接口文档.md §4.4.2 的 {@code causes}/{@code summary}/
 * {@code suggestion} 与 §4.3.4 的 {@code adviceGroups} 的唯一数据源）。
 *
 * <p><b>为什么是常量而不是表</b>：v1.5 不建体质字典表（数据库设计 v1.5 §0 归入折叠类 D），
 * 与 {@link QuestionnaireScale} 同一取舍——内容随实现进代码。真正的医学知识库属于内容运营资产，
 * 接入后由运营后台管理，届时本类退化为兜底默认值。
 *
 * <p><b>为什么放在 ai 侧</b>：这些文本是**判定引擎的产出**，由 ai 写进 {@code TONGUE_ANALYSIS}
 * （{@code cause_analysis}/{@code summary}/{@code suggestion}）与 {@code CARE_PLAN.advice_json}。
 * health 只负责存储与展示，不做医学判断——判定逻辑一旦分散到两个服务，口径必然漂移。
 *
 * <p>条目按 {@code diet}/{@code exercise}/{@code acupoint}/{@code routine} 四组给出，与
 * {@code HealthConstants.ADVICE_GROUP_CODES} 的前四项同序；{@code other} 组不预置，
 * 由具体判定按需追加。
 */
public final class ConstitutionKnowledge {

    private ConstitutionKnowledge() {
    }

    /** 体质 → 知识条目。九体质全覆盖，缺一项会让报告页出现空区块。 */
    public static final Map<String, Profile> BY_CONSTITUTION;

    static {
        Map<String, Profile> map = new LinkedHashMap<>();
        map.put("气虚质", new Profile("气虚质",
            "先天禀赋不足、久病耗气，或长期劳累、饮食失调",
            "元气不足，容易疲乏气短、动则自汗，抵抗力偏弱",
            "益气健脾，避免过度劳累与大汗淋漓的剧烈运动，规律作息",
            advice(
                "diet", List.of("山药、大枣、黄芪、小米等益气食物可常食", "少食生冷瓜果与耗气之物，三餐定时"),
                "exercise", List.of("散步、八段锦、太极拳等低强度有氧，每次 20–30 分钟", "以微微出汗为度，避免大汗淋漓耗伤正气"),
                "acupoint", List.of("足三里、气海、关元，每日按揉 3–5 分钟", "艾灸足三里每周 2–3 次，每次 10 分钟"),
                "routine", List.of("保证 7–8 小时睡眠，23 点前入睡", "避免长时间连续用脑，每 1 小时起身活动"))));
        map.put("痰湿质", new Profile("痰湿质",
            "脾失健运、水湿内停，多与嗜食肥甘厚味、久坐少动相关",
            "痰湿内蕴，形体偏胖、腹部松软，容易困倦、口中黏腻",
            "健脾祛湿，控制油盐与甜食，增加日常活动量",
            advice(
                "diet", List.of("薏苡仁、赤小豆、冬瓜、白萝卜等健脾利湿食物", "少食肥甘厚味、甜食与夜宵，晚餐七分饱"),
                "exercise", List.of("快走、慢跑、游泳等中等强度运动，每周 3–5 次", "运动时长逐步增加，避免一次性过量"),
                "acupoint", List.of("丰隆、阴陵泉、中脘，每日按揉 3–5 分钟", "饭后顺时针摩腹 5 分钟助运化"),
                "routine", List.of("居室保持干燥通风，避免久居潮湿环境", "午间不宜久卧，久坐每小时起身活动"))));
        map.put("阳虚质", new Profile("阳虚质",
            "阳气不足，多与先天禀赋、贪凉饮冷、久居寒湿相关",
            "阳气偏虚，畏寒怕冷、手足不温、精神不振",
            "温补阳气，注意保暖，忌生冷寒凉",
            advice(
                "diet", List.of("生姜、羊肉、桂圆、核桃等温性食物适量食用", "忌冰饮、生冷瓜果与长期冷食"),
                "exercise", List.of("日照充足时户外快走、慢跑，每次 20–30 分钟", "避免在寒凉潮湿环境长时间停留或运动"),
                "acupoint", List.of("关元、命门、足三里，可用艾灸每周 2–3 次", "按揉关元、命门各 3–5 分钟，以温热为度"),
                "routine", List.of("注意腰腹与足部保暖，避免露脐、露踝", "睡前温水泡脚 15 分钟"))));
        map.put("平和质", new Profile("平和质",
            null,
            "阴阳气血调和，体态适中、精力充沛、睡眠良好",
            "保持现有作息与饮食结构，适度运动即可，无需特别调理",
            advice(
                "diet", List.of("均衡饮食，五谷为养、荤素搭配，不偏食不过量"),
                "exercise", List.of("每周 150 分钟中等强度运动，项目可自由选择"),
                "acupoint", List.of("无需特别调理，可按揉足三里作日常保健"),
                "routine", List.of("起居有常，保持情绪平稳，避免长期熬夜"))));
        map.put("湿热质", new Profile("湿热质",
            "湿热内蕴，多与嗜食辛辣油腻、饮酒、长期熬夜相关",
            "湿热偏盛，面部油光、易生痤疮，口苦口黏、大便黏滞",
            "清热利湿，饮食清淡，戒酒少辣，避免熬夜",
            advice(
                "diet", List.of("绿豆、冬瓜、苦瓜、薏苡仁等清热利湿食物", "忌辛辣、油炸、烧烤与饮酒"),
                "exercise", List.of("跑步、球类等中高强度运动助湿外泄，每周 3–4 次", "运动后及时补水，避免在闷热环境久练"),
                "acupoint", List.of("曲池、阴陵泉、合谷，每日按揉 3–5 分钟", "按揉以酸胀感为度，皮肤破损处避开"),
                "routine", List.of("23 点前入睡，避免熬夜加重湿热", "居室保持干爽，衣物选棉麻透气材质"))));
        map.put("气郁质", new Profile("气郁质",
            "情志不畅、肝气郁结，多与长期压力与情绪压抑相关",
            "气机郁滞，情绪低落、胸胁胀满、喜叹息",
            "疏肝解郁，增加社交与户外活动，必要时寻求心理支持",
            advice(
                "diet", List.of("玫瑰花、陈皮、佛手、柑橘类可代茶饮", "少饮浓茶与咖啡，避免情绪性暴食"),
                "exercise", List.of("户外快走、瑜伽、拉伸，配合深呼吸练习", "每周 3 次以上户外活动，日照有助情绪调节"),
                "acupoint", List.of("太冲、期门、内关，每日按揉 3–5 分钟", "胸闷时按揉内关 2 分钟可缓解"),
                "routine", List.of("安排固定的放松与倾诉时间，避免情绪长期积压", "保持规律作息，减少睡前刷屏"))));
        map.put("阴虚质", new Profile("阴虚质",
            "阴液不足，多与长期熬夜、久病耗损、嗜食辛辣燥热相关",
            "阴液亏虚，手足心热、口燥咽干、睡眠偏浅",
            "滋阴润燥，避免熬夜与辛辣燥热，注意补充水分",
            advice(
                "diet", List.of("银耳、百合、梨、桑葚、黑芝麻等滋阴食物", "忌辛辣烧烤、烈酒与过量咖啡"),
                "exercise", List.of("太极、瑜伽、散步等柔缓运动，每次 30 分钟", "避免高温时段与大汗运动，以防伤阴"),
                "acupoint", List.of("三阴交、太溪、照海，每日按揉 3–5 分钟", "睡前按揉太溪、照海助眠"),
                "routine", List.of("23 点前入睡，保证 7 小时以上睡眠", "居室湿度保持适中，避免长时间处于高温干燥环境"))));
        map.put("血瘀质", new Profile("血瘀质",
            "血行不畅，多与久坐少动、寒凝气滞或外伤史相关",
            "血行不畅，肤色偏暗、易现瘀斑，口唇偏紫",
            "活血化瘀，增加活动量，注意保暖",
            advice(
                "diet", List.of("山楂、黑木耳、玫瑰花可常食，少量红酒有助行血", "少食寒凉凝滞之物与过咸食品"),
                "exercise", List.of("快走、慢跑、舞蹈等促进气血运行的运动，每周 3–5 次", "运动前充分热身，避免突然发力受伤"),
                "acupoint", List.of("血海、膈俞、三阴交，每日按揉 3–5 分钟", "按揉力度适中，出现皮下瘀斑应减量"),
                "routine", List.of("避免久坐，每小时起身活动 5 分钟", "注意四肢保暖，冬季避免冷水久触"))));
        map.put("特禀质", new Profile("特禀质",
            "先天禀赋特异，多与过敏体质及家族过敏史相关",
            "禀赋不耐，易对花粉、尘螨、食物等产生过敏反应",
            "益气固表，回避已知过敏原，症状反复时及时就医",
            advice(
                "diet", List.of("饮食清淡，严格回避已知过敏食物", "慎食海鲜、芒果等易致敏食物与辛辣发物"),
                "exercise", List.of("室内有氧与柔韧训练为主，每周 3–5 次", "花粉季与雾霾天减少户外活动，外出佩戴口罩"),
                "acupoint", List.of("迎香、肺俞、足三里，每日按揉 3–5 分钟", "鼻塞时按揉迎香 2 分钟可缓解"),
                "routine", List.of("居室定期清洁除螨，被褥常晒", "换季与花粉季提前做好防护，随身备好抗过敏药物"))));
        BY_CONSTITUTION = Map.copyOf(map);
    }

    /** {@code groupCode, List<String>, groupCode, List<String>, ...} → 不可变 Map。 */
    private static Map<String, List<String>> advice(String code1, List<String> group1,
                                                    String code2, List<String> group2,
                                                    String code3, List<String> group3,
                                                    String code4, List<String> group4) {
        Map<String, List<String>> map = new LinkedHashMap<>();
        map.put(code1, List.copyOf(group1));
        map.put(code2, List.copyOf(group2));
        map.put(code3, List.copyOf(group3));
        map.put(code4, List.copyOf(group4));
        return freeze(map);
    }

    /** 平和质只有一组建议。 */
    private static Map<String, List<String>> advice(String code, List<String> group) {
        return freeze(Map.of(code, List.copyOf(group)));
    }

    /**
     * 不可变且**保序**的包装。
     *
     * <p>不用 {@code Map.copyOf}：它不保证迭代顺序（实现上是乱序的），而 {@code advice_json}
     * 的分组顺序要稳定落在「饮食 → 运动 → 穴位 → 起居」——顺序漂移会让前端每次渲染的分组位置不同。
     */
    private static Map<String, List<String>> freeze(Map<String, List<String>> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    /** 一个体质的知识条目。{@code cause} 为 {@code null} 表示该体质无「偏颇成因」（平和质）。 */
    @Getter
    public static final class Profile {

        private final String constitution;
        private final String cause;
        private final String summary;
        private final String suggestion;
        /** groupCode → 条目列表，组顺序由调用方按 {@code ADVICE_GROUP_CODES} 决定。 */
        private final Map<String, List<String>> advice;

        private Profile(String constitution, String cause, String summary, String suggestion,
                        Map<String, List<String>> advice) {
            this.constitution = constitution;
            this.cause = cause;
            this.summary = summary;
            this.suggestion = suggestion;
            this.advice = advice;
        }
    }
}
