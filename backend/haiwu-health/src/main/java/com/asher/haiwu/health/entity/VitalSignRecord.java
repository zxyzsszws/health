package com.asher.haiwu.health.entity;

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
 * 体征记录表 — 表 VITAL_SIGN_RECORD，schema haiwu_health。
 */
@Data
@TableName("VITAL_SIGN_RECORD")
public class VitalSignRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 体征记录主键，行数过 5000 万可按 health_profile_id 哈希分片
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属健康档案
     */
    @TableField("health_profile_id")
    private Long healthProfileId;

    /**
     * 体征类型 blood_pressure/blood_sugar/weight/sleep/heart_rate
     */
    @TableField("type")
    private String type;

    /**
     * 主数值：收缩压/血糖/体重/睡眠时长/心率
     */
    @TableField("value1")
    private BigDecimal value1;

    /**
     * 副数值：仅 blood_pressure 使用（舒张压），其余类型必须为 NULL，服务层校验
     */
    @TableField("value2")
    private BigDecimal value2;

    /**
     * 单位 mmHg/mmol/L/kg/小时/次每分，服务层按 type 校验，不入库字典
     */
    @TableField("unit")
    private String unit;

    /**
     * 判定结果 normal/watch/high/low，前端 VitalCard.state 直接取此值，阈值来自 SYS_CONFIG
     */
    @TableField("abnormal_state")
    private String abnormalState;

    /**
     * 来源 manual/device/ai/import
     */
    @TableField("source")
    private String source;

    /**
     * 来源设备，source=device 时填；v1.5 无 USER_DEVICE 表，只留列与索引
     */
    @TableField("device_id")
    private Long deviceId;

    /**
     * 设备名快照，如 微衡 BP-320，设备解绑后仍可展示来源
     */
    @TableField("device_name")
    private String deviceName;

    /**
     * 外部记录号，设备/导入去重用；同一档案同类型同时刻允许多条
     */
    @TableField("source_ref")
    private String sourceRef;

    /**
     * 是否为 AI 建议补录 0 否 1 是
     */
    @TableField("ai_suggested")
    private Integer aiSuggested;

    /**
     * 备注，如 晨起空腹
     */
    @TableField("remark")
    private String remark;

    /**
     * 测量时间；delta 与 trend 由查询期计算，不落库
     */
    @TableField("measured_at")
    private LocalDateTime measuredAt;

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
