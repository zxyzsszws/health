package com.asher.haiwu.user.appservice;

import com.asher.haiwu.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 会员等级现算（§0.5 第 8 条 / §3.1 / §4.1.1）。
 *
 * <p>v1.5 无 MEMBER_LEVEL 表：{@code USER.level_code} 由服务层按 {@code SYS_CONFIG} 的
 * {@code level_silver_growth(3000)} / {@code level_gold_growth(6000)} 阈值回写，
 * {@code levelName} 中文（普通卡/银卡/金卡）现算不落库。
 * 白名单 {@code {BRONZE, SILVER, GOLD, PLATINUM}}——PLATINUM 为 v2 预留，v1.5 不产出。
 */
@Service
@RequiredArgsConstructor
public class LevelAppService {

    public static final String BRONZE = "BRONZE";
    public static final String SILVER = "SILVER";
    public static final String GOLD = "GOLD";

    private final SysConfigAppService sysConfigAppService;

    /** 按成长值判级；只依赖阈值，growth 只增不减所以等级也单调。 */
    public String levelCodeOf(int growthValue) {
        if (growthValue >= goldThreshold()) {
            return GOLD;
        }
        if (growthValue >= silverThreshold()) {
            return SILVER;
        }
        return BRONZE;
    }

    public String levelName(String levelCode) {
        return switch (levelCode == null ? BRONZE : levelCode) {
            case SILVER -> "银卡";
            case GOLD -> "金卡";
            default -> "普通卡";
        };
    }

    /** 该等级的成长值门槛（BRONZE 为 0）。 */
    public int levelNeed(String levelCode) {
        return switch (levelCode == null ? BRONZE : levelCode) {
            case SILVER -> silverThreshold();
            case GOLD -> goldThreshold();
            default -> 0;
        };
    }

    public int silverThreshold() {
        return sysConfigAppService.getInt("level_silver_growth", SysConfigAppService.FALLBACK_SILVER_GROWTH);
    }

    public int goldThreshold() {
        return sysConfigAppService.getInt("level_gold_growth", SysConfigAppService.FALLBACK_GOLD_GROWTH);
    }

    /**
     * 成长值变动后回写 {@code USER.level_code}（§3.1：由服务层按阈值回写）。
     *
     * @return 回写后的等级编码
     */
    public String syncLevel(User user, int newGrowth) {
        String level = levelCodeOf(newGrowth);
        user.setGrowthValue(newGrowth);
        user.setLevelCode(level);
        return level;
    }
}
