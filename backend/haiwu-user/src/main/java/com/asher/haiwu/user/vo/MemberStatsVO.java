package com.asher.haiwu.user.vo;

import com.asher.haiwu.client.dto.OrderCountVO;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 个人中心会员卡片（§4.1.3 GET /user/member-stats），替代前端写死的 memberStats 常量。
 *
 * <p>{@code greeting} 由前端按时间生成、等级权益文案前端内置，响应都不含；
 * {@code checkinDays} 恒 0（无签到表，8205，前端隐藏签到卡片）。
 *
 * <p>P2 增补 {@code orderCount}：个人中心要「待付款/待发货/待收货」角标，数据在 shop 库，
 * 走 §5.4 #6 的 {@code user → shop} 只读边取回（允许 60 秒陈旧）。并入本接口是为了让个人中心
 * 首屏**一次请求**拿到会员卡片与待办角标，避免前端并发两个接口再各自处理失败。
 * shop 不可用时该字段为 {@code null}，其余字段照常返回（§7 降级：不 404/500）。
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
    /** 订单计数（§5.4 #6）；shop 不可用时为 null，前端按 0 显示 */
    private OrderCountVO orderCount;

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
