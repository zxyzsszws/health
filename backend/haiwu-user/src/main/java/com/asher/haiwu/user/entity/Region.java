package com.asher.haiwu.user.entity;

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
 * 地区字典表 — 表 REGION，schema haiwu_user。
 */
@Data
@TableName("REGION")
public class Region implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 地区主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 上级地区 ID，顶级为 NULL
     */
    @TableField("parent_id")
    private Long parentId;

    /**
     * 地区名称
     */
    @TableField("name")
    private String name;

    /**
     * 简称
     */
    @TableField("short_name")
    private String shortName;

    /**
     * 上级名称拼接结果，如 浙江省 杭州市 西湖区
     */
    @TableField("full_name")
    private String fullName;

    /**
     * 国家行政区划代码
     */
    @TableField("code")
    private String code;

    /**
     * 层级 1 省 2 市 3 区县 4 街道镇
     */
    @TableField("region_level")
    private Integer regionLevel;

    /**
     * 祖先 ID 链，形如 /13/1301/130106/
     */
    @TableField("path")
    private String path;

    /**
     * 排序
     */
    @TableField("sort_order")
    private Integer sortOrder;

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
