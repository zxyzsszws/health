package com.asher.haiwu.user.appservice;

import com.asher.haiwu.user.vo.SysConfigPublicVO;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * {@code GET /sys-config/public}（API接口文档.md §3.1）：17 键白名单，按 {@code value_type}
 * 解析后下发。
 *
 * <p>字段清单与 §3.1 的响应字段名一一对应，**白名单外新增的键不会下发到这里**（VO 物理上没有
 * 对应字段）。解析口径在 {@link SysConfigAppService}：bool 认 DB 真值 {@code '1'}（R5）、
 * decimal 统一 scale 2（'199' → "199.00"，R4 输出字符串由 JacksonConfig 保证）、json 解析成对象。
 */
@Service
@RequiredArgsConstructor
public class SysConfigPublicAppService {

    private final SysConfigAppService sysConfigAppService;

    public SysConfigPublicVO publicConfig() {
        SysConfigPublicVO vo = new SysConfigPublicVO();
        vo.setFreeShippingThreshold(decimal("free_shipping_threshold", "199"));
        vo.setBaseFreightAmount(decimal("base_freight_amount", "8"));
        vo.setDeliveryMorningExtraFee(decimal("delivery_morning_extra_fee", "12"));
        vo.setLowStockThreshold(integer("low_stock_threshold", 50));
        vo.setCartMaxLines(integer("cart_max_lines", 50));
        vo.setOrderHoldMinutes(integer("order_hold_minutes", 30));
        vo.setPointsDeductMinPoints(integer("points_deduct_min_points", 200));
        vo.setPointsDeductMaxAmount(decimal("points_deduct_max_amount", "2.00"));
        vo.setPointsPerYuan(integer("points_per_yuan", 100));
        vo.setLevelSilverGrowth(integer("level_silver_growth", SysConfigAppService.FALLBACK_SILVER_GROWTH));
        vo.setLevelGoldGrowth(integer("level_gold_growth", SysConfigAppService.FALLBACK_GOLD_GROWTH));
        vo.setCommunityBannedClaimsEnabled(
            sysConfigAppService.getBool("community_banned_claims_enabled", false));
        vo.setCommunityMediaMax(integer("community_media_max", 3));
        vo.setCommunityTagMax(integer("community_tag_max", 5));
        vo.setAddressMaxCount(integer("address_max_count", SysConfigAppService.FALLBACK_ADDRESS_MAX));
        vo.setHomeConfig(sysConfigAppService.getJson("home_config_json"));
        vo.setConstitutionQuestionnaire(sysConfigAppService.getJson("constitution_questionnaire_json"));
        return vo;
    }

    private Integer integer(String key, int fallback) {
        return sysConfigAppService.getInt(key, fallback);
    }

    private BigDecimal decimal(String key, String fallback) {
        return sysConfigAppService.getDecimal(key, new BigDecimal(fallback));
    }
}
