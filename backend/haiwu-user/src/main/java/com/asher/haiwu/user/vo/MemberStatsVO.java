package com.asher.haiwu.user.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 个人中心会员卡片（§4.1.3 GET /user/member-stats），替代前端写死的 memberStats 常量。
 *
 * <p>{@code greeting} 由前端按时间生成、等级权益文案前端内置，响应都不含；
 * {@code checkinDays} 恒 0（无签到表，8205，前端隐藏签到卡片）。
 */
@Data
public class MemberStatsVO {

    private Integer points;
    private Integer growthValue;
    private LevelVO currentLevel;
    /** GOLD 时为 null（已是最高级，前端不画进度条目标） */
    private LevelVO nextLevel;
    /** 全级阶梯 BRONZE/SILVER/GOLD，need 为成长值门槛 */
    private List<LevelVO> levels;
    /** 恒 0（8205） */
    private Integer checkinDays;

    /** §4.1.3 的等级条目形状：{code, name, need[, gap]}。gap 仅 nextLevel 有值。 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LevelVO {
        private String code;
        private String name;
        /** 该级成长值门槛（BRONZE 为 0） */
        private Integer need;
        /** 距升到本级还差多少（仅 nextLevel 使用，其余 null） */
        private Integer gap;
    }
}
