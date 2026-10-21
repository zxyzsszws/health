package com.asher.haiwu.community.entity;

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
 * 收藏表（帖子/商品/店铺统一） — 表 USER_FAVORITE，schema haiwu_community。
 */
@Data
@TableName("USER_FAVORITE")
public class UserFavorite implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 收藏人，行为数据随账号清理 CASCADE
     */
    @TableField("user_id")
    private Long userId;

    /**
     * post/product/shop（§1.8）
     */
    @TableField("target_type")
    private String targetType;

    /**
     * 目标 ID，多态列：逻辑引用，只建 idx_target 不建物理外键
     */
    @TableField("target_id")
    private Long targetId;

    /**
     * 收藏夹分组，后期
     */
    @TableField("folder_name")
    private String folderName;

    /**
     * 收藏商品时的价格
     */
    @TableField("price_snapshot")
    private BigDecimal priceSnapshot;

    /**
     * 加入后最低价，支撑「我的收藏」降价排序
     */
    @TableField("favorited_price")
    private BigDecimal favoritedPrice;

    /**
     * 收藏时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
