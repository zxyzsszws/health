package com.asher.haiwu.client.dto;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 调理方案生成请求（API接口文档.md §4.3.4 的 {@code POST /internal/v1/health/care-plan}）。
 *
 * <p>客户端（ai）不直接写 health 库：方案的 {@code active_uk} 生成列要求「同一档案至多一份
 * active」，归档旧方案与插入新方案必须在**同一个事务**里完成，事务只能画在 health 侧。
 *
 * <p>{@code adviceGroups[]} 的 {@code groupCode} 白名单 {@code diet}/{@code exercise}/{@code acupoint}/
 * {@code routine}/{@code other}，越界 → 3302；条目总数 ≤40，越界 → 3303。
 */
@Data
public class CarePlanCreateRequest {

    private Long profileId;
    /** TONGUE_ANALYSIS.id，落 {@code source_analysis_id}，同时用作幂等键 */
    private Long analysisId;
    private String title;
    /** 九体质常量之一 */
    private String constitutionType;
    private String syndrome;
    private String summary;
    private List<AdviceGroup> adviceGroups;
    /** v1.5 恒为空数组：无「体质 → 商品」的选品数据源（§5.2 调用矩阵无 shop 搜索边） */
    private List<ProductRef> products;

    @Data
    public static class AdviceGroup {
        private String groupCode;
        private String groupTitle;
        private String icon;
        private List<String> content;
        private String evidence;
    }

    @Data
    public static class ProductRef {
        private Long productId;
        private Long skuId;
        private String reason;
        private Integer sortOrder;
    }

    /** 方案落库后返回的最小回执；前端要完整方案时读 §4.3.4 的公开接口。 */
    @Data
    public static class CarePlanBriefVO {
        private Long planId;
        private String status;
        /** true 表示该 analysisId 已有方案，本次未新建 */
        private boolean existing;
    }
}
