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
 * 购物车表 — 表 CART_ITEM，schema haiwu_shop。
 */
@Data
@TableName("CART_ITEM")
public class CartItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 商品 ID，逻辑引用 PRODUCT(id)（便于商品下架后仍保留行）
     */
    @TableField("product_id")
    private Long productId;

    /**
     * 规格 ID，逻辑引用 PRODUCT_SKU(id)
     */
    @TableField("sku_id")
    private Long skuId;

    /**
     * 数量，上限取 min(SKU.stock, 999)
     */
    @TableField("quantity")
    private Integer quantity;

    /**
     * 是否勾选 0 否 1 是（前端 CartLine.selected，服务端持久化勾选态）
     */
    @TableField("checked")
    private Integer checked;

    /**
     * 加购时单价，用于"比加入时降 ¥N"提示
     */
    @TableField("added_price")
    private BigDecimal addedPrice;

    /**
     * 加购时间
     */
    @TableField(value = "added_at", fill = FieldFill.INSERT)
    private LocalDateTime addedAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
