package com.asher.haiwu.user.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.Data;

/**
 * {@code GET /sys-config/public} 的类型化响应（§3.1）。
 *
 * <p>{@code config_value} 在 DB 里是字符串（{@code '199'}、{@code '1'}），**服务端按
 * value_type 解析**后再下发：int → 数字、decimal → 保留原样的 BigDecimal（R4 输出字符串）、
 * bool → {@code '1'} 解析成 JSON {@code true}（R5）、json → 结构化对象。
 * 只有 §3.1 白名单的 17 键在此出现，未列入的键不下发；{@code updatedBy} 屏蔽（§1.10）。
 *
 * <p>两个 json 键（homeConfig / constitutionQuestionnaire）保持 {@code Map}/{@code List}
 * 原形状透传——它们的内部结构由 §3.1 定义，服务端不重新发明字段。
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class SysConfigPublicVO {

    private BigDecimal freeShippingThreshold;
    private BigDecimal baseFreightAmount;
    private BigDecimal deliveryMorningExtraFee;
    private Integer lowStockThreshold;
    private Integer cartMaxLines;
    private Integer orderHoldMinutes;
    private Integer pointsDeductMinPoints;
    private BigDecimal pointsDeductMaxAmount;
    private Integer pointsPerYuan;
    private Integer levelSilverGrowth;
    private Integer levelGoldGrowth;
    private Boolean communityBannedClaimsEnabled;
    private Integer communityMediaMax;
    private Integer communityTagMax;
    private Integer addressMaxCount;
    private Map<String, Object> homeConfig;
    private Map<String, Object> constitutionQuestionnaire;
}
