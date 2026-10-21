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
 * 商品 SKU 表 — 表 PRODUCT_SKU，schema haiwu_shop。
 */
@Data
@TableName("PRODUCT_SKU")
public class ProductSku implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * SKU 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属商品
     */
    @TableField("product_id")
    private Long productId;

    /**
     * SKU 编码，前端已用 sku-chenpu 这类可读码，落库保留业务可读前缀
     */
    @TableField("sku_code")
    private String skuCode;

    /**
     * SKU 名称
     */
    @TableField("sku_name")
    private String skuName;

    /**
     * 规格组合可读文本，用 ` · ` 连接（前端 CartLine.specs、OrderItem.specs）
     */
    @TableField("spec_text")
    private String specText;

    /**
     * 可读规格路径 ["规格:180g×2罐","烘焙度:中度"]，代 spec_value_ids（规格值表在 v1.5 不存在）；升 v2 时由 PRODUCT_SPEC_VALUE 反查 ID 回填 spec_value_ids
     */
    @TableField("spec_path_json")
    private String specPathJson;

    /**
     * 规格路径升序拼接的组合串（如 烘焙度:中度|规格:180g×2罐），JSON 列无法建唯一索引，本列用于数据库级组合唯一性兜底（§6.4）
     */
    @TableField("spec_combo_key")
    private String specComboKey;

    /**
     * 实际售价 = 商品基准价 + 各 price_delta 之和，冗余存最终值
     */
    @TableField("price")
    private BigDecimal price;

    /**
     * 该规格划线价
     */
    @TableField("market_price")
    private BigDecimal marketPrice;

    /**
     * 可售库存，下单扣减的唯一权威行
     */
    @TableField("stock")
    private Integer stock;

    /**
     * 已售
     */
    @TableField("sales")
    private Integer sales;

    /**
     * 重量（克），运费计算用
     */
    @TableField("weight_gram")
    private Integer weightGram;

    /**
     * 条码
     */
    @TableField("barcode")
    private String barcode;

    /**
     * on_sale/off_sale
     */
    @TableField("status")
    private String status;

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
