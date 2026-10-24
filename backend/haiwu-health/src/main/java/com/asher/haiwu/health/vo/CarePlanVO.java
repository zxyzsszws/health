package com.asher.haiwu.health.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

/**
 * 调理方案（API接口文档.md §4.3.4），三种读接口共用同一形状。
 *
 * <p>{@code adviceGroups}/{@code products} 由 {@code advice_json}/{@code products_json} 解析而来，
 * **不吐原始字符串**（§1.4 第 5 条）。
 *
 * <p>{@code products[]} 的 {@code name}/{@code price} 由 shop 实时补（§5.2 #5）；已下架商品
 * {@code name} 保留、{@code price} 取当前值、{@code offShelf=true}——「失效项标注而非剔除」。
 * 商品服务不可用时整个 {@code products} 仍返回，只是缺少实时字段——不因为一条 Feign 超时让
 * 方案页整页失败。
 *
 * <p>⚠ 前端 {@code CarePlan.updatedAt} 在 DB 里**没有对应业务列**，切换后前端改用
 * {@code validFrom} + {@code createdAt}，类型里的 {@code updatedAt} 要删（§4.3.4）。
 */
@Data
public class CarePlanVO {

    private Long id;
    private String title;
    private String constitutionType;
    private String syndrome;
    /** ai_tongue/manual/doctor/template */
    private String source;
    private Long sourceAnalysisId;
    /** draft/active/archived */
    private String status;
    private LocalDate validFrom;
    private LocalDate validTo;
    private String summary;
    private List<AdviceGroupVO> adviceGroups;
    private List<CarePlanProductVO> products;
    private LocalDateTime createdAt;

    /** 建议分组，结构见 §1.9 / §4.3.4。 */
    @Data
    public static class AdviceGroupVO {

        /** diet/exercise/acupoint/routine/other */
        private String groupCode;
        private String groupTitle;
        private String icon;
        private List<String> content;
        private String evidence;
    }

    /**
     * 方案关联商品：{@code products_json} 的字段 + shop 实时补充的字段。
     *
     * <p>{@code productId}/{@code skuId}/{@code reason}/{@code sortOrder} 落库；
     * {@code name}/{@code price}/{@code marketPrice}/{@code skuName}/{@code specText}/
     * {@code mainImageFileId}/{@code offShelf} 由 {@code ShopClient.productBrief} 补。
     * 无图片 URL（R12）。
     */
    @Data
    public static class CarePlanProductVO {

        private Long productId;
        private Long skuId;
        private String reason;
        private Integer sortOrder;

        private String name;
        private String skuName;
        private String specText;
        private BigDecimal price;
        private BigDecimal marketPrice;
        private Long mainImageFileId;
        /** 商品或该 SKU 已下架；商品服务不可用时为 null（未知，不等于在售） */
        private Boolean offShelf;
    }
}
