package com.asher.haiwu.shop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 订单项表 — 表 ORDER_ITEM，schema haiwu_shop。
 */
@Data
@TableName("ORDER_ITEM")
public class OrderItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属订单
     */
    @TableField("order_id")
    private Long orderId;

    /**
     * 商品 ID（RESTRICT，被统计与复盘引用的记录禁止级联删）
     */
    @TableField("product_id")
    private Long productId;

    /**
     * 商品名称快照
     */
    @TableField("product_name")
    private String productName;

    /**
     * 规格快照 ID，逻辑引用 PRODUCT_SKU(id)（v1 只有 product_id）
     */
    @TableField("sku_id")
    private Long skuId;

    /**
     * SKU 编码快照
     */
    @TableField("sku_code")
    private String skuCode;

    /**
     * 规格文本快照（前端 OrderItem.specs）
     */
    @TableField("spec_text")
    private String specText;

    /**
     * 封面快照文件 ID，逻辑引用 file-service（URL 由 file-service 签发）
     */
    @TableField("cover_file_id")
    private Long coverFileId;

    /**
     * 图片 alt（前端 OrderItem.imageAlt）
     */
    @TableField("image_alt")
    private String imageAlt;

    /**
     * 分类快照，用于按类目统计
     */
    @TableField("category_id")
    private Long categoryId;

    /**
     * 下单时原价快照（v1 price 保留）
     */
    @TableField("price")
    private BigDecimal price;

    /**
     * 成交单价（活动后单价）
     */
    @TableField("unit_price")
    private BigDecimal unitPrice;

    /**
     * 购买数量
     */
    @TableField("quantity")
    private Integer quantity;

    /**
     * 小计金额 = price × quantity（v1 已存，前端不算）
     */
    @TableField("subtotal")
    private BigDecimal subtotal;

    /**
     * 分摊到行的优惠；v1.5 恒为 0
     */
    @TableField("discount_amount")
    private BigDecimal discountAmount;

    /**
     * 行实付 = unit_price*quantity - discount_amount
     */
    @TableField("pay_amount")
    private BigDecimal payAmount;

    /**
     * 已退金额，人工退款按行留痕
     */
    @TableField("refunded_amount")
    private BigDecimal refundedAmount;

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

}
