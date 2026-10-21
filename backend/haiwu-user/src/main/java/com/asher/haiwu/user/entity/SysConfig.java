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
 * 业务阈值配置表 — 表 SYS_CONFIG，schema haiwu_user。
 */
@Data
@TableName("SYS_CONFIG")
public class SysConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 配置键
     */
    @TableField("config_key")
    private String configKey;

    /**
     * 配置值，字符串存储
     */
    @TableField("config_value")
    private String configValue;

    /**
     * 解析类型 int/decimal/string/bool/json
     */
    @TableField("value_type")
    private String valueType;

    /**
     * 单位说明，如 元/件/分钟
     */
    @TableField("unit")
    private String unit;

    /**
     * 中文名
     */
    @TableField("name")
    private String name;

    /**
     * 备注与前端出处
     */
    @TableField("remark")
    private String remark;

    /**
     * 最后修改人
     */
    @TableField("updated_by")
    private Long updatedBy;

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
