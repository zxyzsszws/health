package com.asher.haiwu.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableLogic;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 收货地址表 — 表 ADDRESS，schema haiwu_user。
 */
@Data
@TableName("ADDRESS")
public class Address implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 地址主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 最末级行政区
     */
    @TableField("region_id")
    private Long regionId;

    /**
     * 收货人姓名，服务层限 20 字
     */
    @TableField("receiver")
    private String receiver;

    /**
     * 收货人电话
     */
    @TableField("phone")
    private String phone;

    /**
     * 详细地址，服务层要求 >= 5 字
     */
    @TableField("detail")
    private String detail;

    /**
     * 邮编
     */
    @TableField("postcode")
    private String postcode;

    /**
     * 地址标签 家/公司/父母 或自定义
     */
    @TableField("address_tag")
    private String addressTag;

    /**
     * 是否默认地址 0 否 1 是
     */
    @TableField("is_default")
    private Integer isDefault;

    /**
     * 生成列：默认地址唯一性载体
     */
    @TableField(value = "default_uk", insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Long defaultUk;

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
     * 软删除时间
     */
    @TableLogic
    @TableField("deleted_at")
    private LocalDateTime deletedAt;

}
