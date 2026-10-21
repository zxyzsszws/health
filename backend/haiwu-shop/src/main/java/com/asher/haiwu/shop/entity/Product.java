package com.asher.haiwu.shop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableLogic;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 商品表 — 表 PRODUCT，schema haiwu_shop。
 */
@Data
@TableName("PRODUCT")
public class Product implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属店铺
     */
    @TableField("shop_id")
    private Long shopId;

    /**
     * 品牌名快照，前端 Product.brand
     */
    @TableField("brand_name")
    private String brandName;

    /**
     * 分类 ID（替代 v1 字符串 category）
     */
    @TableField("category_id")
    private Long categoryId;

    /**
     * 商品名
     */
    @TableField("name")
    private String name;

    /**
     * 副标题，前端 Product.subtitle（v1 无）
     */
    @TableField("subtitle")
    private String subtitle;

    /**
     * 商品详情正文（沿用 v1）
     */
    @TableField("description")
    private String description;

    /**
     * 在售价 = 最低 SKU 价，冗余用于列表与排序
     */
    @TableField("price")
    private BigDecimal price;

    /**
     * 划线价，前端 listPrice，"省 ¥N" 由此派生
     */
    @TableField("list_price")
    private BigDecimal listPrice;

    /**
     * 总库存 = SUM(SKU stock)；v1.5 无库存流水表，由商品服务在 SKU 变更时重算
     */
    @TableField("stock")
    private Integer stock;

    /**
     * 已售，前端 sold
     */
    @TableField("sold_count")
    private Integer soldCount;

    /**
     * 评分均值（非整数），前端 rating；v1.5 无评价表，由运营导入或活动回写
     */
    @TableField("rating")
    private BigDecimal rating;

    /**
     * 评价数；v1.5 无 PRODUCT_REVIEW 表，本列由运营导入，不做实时聚合
     */
    @TableField("review_count")
    private Integer reviewCount;

    /**
     * 好评率 0~100，前端 positiveRate；同上，运营导入
     */
    @TableField("positive_rate")
    private BigDecimal positiveRate;

    /**
     * 主图文件 ID，逻辑引用 file-service（与 gallery_json 首元素同步）
     */
    @TableField("main_image_file_id")
    private Long mainImageFileId;

    /**
     * 主图 alt 文案，前端 imageAlt 无障碍要求
     */
    @TableField("image_alt")
    private String imageAlt;

    /**
     * 图集整块 [{"fileId","alt","imageType","width","height","sortOrder"}]，代 PRODUCT_IMAGE；首元素为主图，与 main_image_file_id 同步；前端 tall 由首图宽高比派生不入库；v2 拆表后此列删除
     */
    @TableField("gallery_json")
    private String galleryJson;

    /**
     * 规格目录 [{"name","hint","values":[{"name","priceDelta","stock"}]}]，代 PRODUCT_SPEC_GROUP/_VALUE；只供商详渲染，真实价格与库存以 PRODUCT_SKU 行为准；v2 拆表后此列删除
     */
    @TableField("spec_groups_json")
    private String specGroupsJson;

    /**
     * 商品标签名数组 ["养肝明目"]，代 TAG/TARGET_TAG（tag_type=product）；v2 拆表后此列删除
     */
    @TableField("tag_names_json")
    private String tagNamesJson;

    /**
     * 评价印象词 [{"name","count","sentiment"}]，代 PRODUCT_REVIEW 聚合；v1.5 无评价明细，整页走空分页（§0.5）
     */
    @TableField("review_tags_json")
    private String reviewTagsJson;

    /**
     * 按体质选品 [{"constitution","line","score"}]，代 CONSTITUTION_MATCH；constitution 取值以 §1.9 九体质常量为限；v2 拆表后此列删除
     */
    @TableField("matching_json")
    private String matchingJson;

    /**
     * 是否单品包邮 0 否 1 是（"满 199 包邮"之外的标记）
     */
    @TableField("free_shipping")
    private Integer freeShipping;

    /**
     * 发货地（ProductDetail.vue:373）
     */
    @TableField("shipping_origin")
    private String shippingOrigin;

    /**
     * 承诺发货时效（小时）
     */
    @TableField("ship_hours")
    private Integer shipHours;

    /**
     * 规格参数 [{"label":"净含量","value":"250g"}]
     */
    @TableField("attributes")
    private String attributes;

    /**
     * 服务承诺 [{"icon":"truck","title":"顺丰包邮","line":"48 小时内送达"}]
     */
    @TableField("services")
    private String services;

    /**
     * 卖点区块，前端 highlights[{title,body}]
     */
    @TableField("highlights")
    private String highlights;

    /**
     * 图文详情区块，前端 sections[{title,paras[]}]；正文超 64KB 时改存 file-service
     */
    @TableField("detail_blocks")
    private String detailBlocks;

    /**
     * draft/on_sale/off_sale，下架详情页返回 404 语义文案
     */
    @TableField("status")
    private String status;

    /**
     * 运营权重
     */
    @TableField("sort_weight")
    private Integer sortWeight;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 软删除时间（内容型表，§1.4）
     */
    @TableLogic
    @TableField("deleted_at")
    private LocalDateTime deletedAt;

}
