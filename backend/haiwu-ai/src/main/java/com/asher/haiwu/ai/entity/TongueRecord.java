package com.asher.haiwu.ai.entity;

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
 * 舌象记录表 — 表 TONGUE_RECORD，schema haiwu_ai。
 */
@Data
@TableName("TONGUE_RECORD")
public class TongueRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 舌象记录主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 归档到的健康档案，报告对比需要
     */
    @TableField("health_profile_id")
    private Long healthProfileId;

    /**
     * 舌象图片文件 ID，逻辑指向 file-service
     */
    @TableField("image_file_id")
    private Long imageFileId;

    /**
     * 舌下络脉照文件 ID，sublingual_vein 判定的依据图
     */
    @TableField("sublingual_file_id")
    private Long sublingualFileId;

    /**
     * 拍摄时间，历史列表按此排序
     */
    @TableField("capture_time")
    private LocalDateTime captureTime;

    /**
     * 采集方式 camera 拍照 / upload 相册上传
     */
    @TableField("capture_source")
    private String captureSource;

    /**
     * 拍摄设备，冗余自 environment_json.device，用于按机型统计失败率
     */
    @TableField("device_info")
    private String deviceInfo;

    /**
     * 拍摄环境，固定形状 {"device":"iPhone 15 前置","light":"自然散射光，色温偏中性","distance":"约 20cm"}；device 冗余到 device_info
     */
    @TableField("environment_json")
    private String environmentJson;

    /**
     * 分析状态，analyzing 为异步队列与前端 4 步进度预留
     */
    @TableField("status")
    private String status;

    /**
     * 分析进度，前端 4 步 = 25/50/75/100
     */
    @TableField("progress")
    private Integer progress;

    /**
     * 失败原因编码，前端"光线不足"一类文案的来源
     */
    @TableField("fail_reason_code")
    private String failReasonCode;

    /**
     * 失败原因可读文本
     */
    @TableField("fail_reason")
    private String failReason;

    /**
     * 重试次数，failed 重新分析复用本行并 +1，不新增记录
     */
    @TableField("retry_count")
    private Integer retryCount;

    /**
     * 分析耗时，用于监控
     */
    @TableField("analysis_duration_ms")
    private Integer analysisDurationMs;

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
