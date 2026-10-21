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
 * 社区话题表 — 表 COMMUNITY_TOPIC，schema haiwu_community。
 */
@Data
@TableName("COMMUNITY_TOPIC")
public class CommunityTopic implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 话题主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 话题名，如 养生茶饮/家庭监测/睡眠/运动调理/艾灸理疗/滋补膏粉
     */
    @TableField("name")
    private String name;

    /**
     * 图标名
     */
    @TableField("icon")
    private String icon;

    /**
     * 话题说明，话题页头部用
     */
    @TableField("description")
    private String description;

    /**
     * 帖子数，前端 topics[].count
     */
    @TableField("post_count")
    private Integer postCount;

    /**
     * 今日新增，热度排序用
     */
    @TableField("today_post_count")
    private Integer todayPostCount;

    /**
     * 展示顺序
     */
    @TableField("sort_order")
    private Integer sortOrder;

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
