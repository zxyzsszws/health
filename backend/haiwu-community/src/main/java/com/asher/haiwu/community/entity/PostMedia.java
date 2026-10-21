package com.asher.haiwu.community.entity;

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
 * 帖子媒体表 — 表 POST_MEDIA，schema haiwu_community。
 */
@Data
@TableName("POST_MEDIA")
public class PostMedia implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 媒体主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属帖子，纯子记录 CASCADE（§1.6）
     */
    @TableField("post_id")
    private Long postId;

    /**
     * 媒体文件，逻辑引用 file-service，不建物理外键（§1.3）
     */
    @TableField("file_id")
    private Long fileId;

    /**
     * image/video（沿用 v1 取值）
     */
    @TableField("media_type")
    private String mediaType;

    /**
     * 像素宽，列表页预留图片位避免抖动
     */
    @TableField("width")
    private Integer width;

    /**
     * 像素高
     */
    @TableField("height")
    private Integer height;

    /**
     * 视频时长（毫秒），image 为 NULL
     */
    @TableField("duration_ms")
    private Integer durationMs;

    /**
     * 视频封面文件，逻辑引用 file-service
     */
    @TableField("cover_file_id")
    private Long coverFileId;

    /**
     * 无障碍替代文本，前端 media[{src,alt}]
     */
    @TableField("alt_text")
    private String altText;

    /**
     * 帖内排序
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
