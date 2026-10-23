package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 商品详情 VO（API接口文档.md §4.2.3）：卡片 VO 的全部字段 + 详情各块。
 *
 * <p>{@code skuGroups} 只供渲染，{@code skus} 才是价格与库存的唯一权威；两者冲突以 {@code skus}
 * 为准，接口不做一致性兜底。{@code specPath} 按组名升序，前端拼 {@code join('|')} 定位 SKU。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductDetailVO extends ProductCardVO {

    private String description;
    private List<GalleryImageVO> gallery;
    private List<SkuGroupVO> skuGroups;
    private List<ProductSkuVO> skus;
    private List<LabelValueVO> attributes;
    private List<ServicePromiseVO> services;
    private List<HighlightVO> highlights;
    private List<DetailBlockVO> detailBlocks;
    private ShopBriefVO shop;
    private List<ReviewTagVO> reviewTags;
    private List<ConstitutionMatchVO> matching;
    private Integer lowStockThreshold;
}
