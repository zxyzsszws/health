package com.asher.haiwu.client.dto;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 商品/SKU 摘要（API接口文档.md §5.4）。
 *
 * <p>服务 #4（community → shop）与 #5（health → shop）共用：社区帖子关联商品卡片、调理方案
 * {@code products_json} 渲染时的商品校验。**下架商品照样返回**，只把 {@code offShelf} 置 true
 * ——「失效项标注而非剔除」是 §5.2 对这两条边的共同口径。
 *
 * <p>不新增图片 URL 字段：媒体扩展后 {@code mainImageFileId} 可为真实 ID，使用既有 shop
 * 网关媒体路径。{@code price}/{@code marketPrice} 是 {@code decimal(12,2)} 字符串（R4）。
 */
@Data
public class ProductBriefVO {

    private Long productId;
    private Long skuId;
    private String name;
    private String skuName;
    private String specText;
    private BigDecimal price;
    private BigDecimal marketPrice;
    private Long mainImageFileId;
    /** 商品或该 SKU 已下架 */
    private Boolean offShelf;
}
