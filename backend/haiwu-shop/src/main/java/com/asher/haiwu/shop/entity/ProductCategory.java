package com.asher.haiwu.shop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 商品分类表 — 表 PRODUCT_CATEGORY，schema haiwu_shop。
 */
@Data
@TableName("PRODUCT_CATEGORY")
public class ProductCategory implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 分类主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 上级分类 ID，顶级为 NULL（自关联）
     */
    @TableField("parent_id")
    private Long parentId;

    /**
     * 分类名，如 养生茶饮 / 陈皮普洱
     */
    @TableField("name")
    private String name;

    /**
     * 图标名，前端 CategoryNode.icon（api/shop.ts:48-119）
     */
    @TableField("icon")
    private String icon;

    /**
     * 层级 1 一级 2 二级，前端为两级，预留 3
     */
    @TableField("level")
    private Integer level;

    /**
     * 是否热门叶子，前端 children[].hot
     */
    @TableField("is_hot")
    private Integer isHot;

    /**
     * 同级排序
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 在售商品数，列表页展示，由商品上下架维护
     */
    @TableField("product_count")
    private Integer productCount;

    /**
     * active/hidden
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
