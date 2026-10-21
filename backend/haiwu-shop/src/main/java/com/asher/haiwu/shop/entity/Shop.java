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
 * 店铺表 — 表 SHOP，schema haiwu_shop。
 */
@Data
@TableName("SHOP")
public class Shop implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 店铺主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 店铺编号，对外可读，前端 shopId（sku- 前缀的是 SKU 编码，不是店铺）
     */
    @TableField("shop_no")
    private String shopNo;

    /**
     * 店铺主体名，前端 name
     */
    @TableField("shop_name")
    private String shopName;

    /**
     * 展示名，与主体名可不同，前端 display
     */
    @TableField("display_name")
    private String displayName;

    /**
     * self 平台自营/origin 产地直供/direct 品牌直营/distributor 严选分销（前端 tag 四值）
     */
    @TableField("shop_type")
    private String shopType;

    /**
     * 品牌名，本期不单独建 BRAND 表，品牌维度只用于展示与筛选
     */
    @TableField("brand_name")
    private String brandName;

    /**
     * 一句话简介，前端 tagline
     */
    @TableField("tagline")
    private String tagline;

    /**
     * 所在地，如 浙江杭州
     */
    @TableField("place")
    private String place;

    /**
     * 起始年份，前端 since
     */
    @TableField("since_year")
    private Integer sinceYear;

    /**
     * 店铺头图文件 ID，逻辑引用 file-service
     */
    @TableField("main_image_file_id")
    private Long mainImageFileId;

    /**
     * 关注数；v1.5 无 USER_FOLLOW 表，本列恒为 0，升 v2 后由 target_type=shop 的行回填
     */
    @TableField("follower_count")
    private Integer followerCount;

    /**
     * 好评率 0~100，两位小数；v1.5 无评价表，由运营导入
     */
    @TableField("positive_rate")
    private BigDecimal positiveRate;

    /**
     * 承诺发货时效（小时）
     */
    @TableField("ship_hours")
    private Integer shipHours;

    /**
     * 资质数组 [{"label":"营业执照","value":"9133..."}]，整块展示不查询
     */
    @TableField("qualifications")
    private String qualifications;

    /**
     * 公告数组 ["顺丰冷链","7 天无理由"]
     */
    @TableField("notices")
    private String notices;

    /**
     * open/closed/banned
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
