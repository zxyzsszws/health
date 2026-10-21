package com.asher.haiwu.community.entity;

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
 * 帖子评论表（含楼中楼与专家解答） — 表 POST_COMMENT，schema haiwu_community。
 */
@Data
@TableName("POST_COMMENT")
public class PostComment implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 评论主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属帖子，删除帖子级联删除评论（沿用 v1）
     */
    @TableField("post_id")
    private Long postId;

    /**
     * 评论人，关联行为记录 CASCADE
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 直接父级评论，自关联 CASCADE（§5.5 业务约束）
     */
    @TableField("parent_id")
    private Long parentId;

    /**
     * 所属顶层评论 ID，楼中楼分页用；不建自关联外键，删除链路由 parent_id CASCADE 覆盖，取值由服务层保证
     */
    @TableField("root_id")
    private Long rootId;

    /**
     * 楼层号（前端 Comment.floor），顶层从 1 开始，子评论为 0
     */
    @TableField("floor_no")
    private Integer floorNo;

    /**
     * 楼内序号
     */
    @TableField("reply_no")
    private Integer replyNo;

    /**
     * 评论人身份徽标 user/author/expert（§1.8）；expert 行即 v1.5 的专家解答，要求 user_id 具备 EXPERT 角色
     */
    @TableField("role")
    private String role;

    /**
     * 内容；前端限 300 字（PostDetail.vue:285），列宽留余量
     */
    @TableField("content")
    private String content;

    /**
     * 职称快照，如 副主任医师；仅 role=expert 行填写，代 EXPERT_ANSWER.expert_title
     */
    @TableField("expert_title")
    private String expertTitle;

    /**
     * 机构快照，如 市中医院；仅 role=expert 行填写，代 EXPERT_ANSWER.organization
     */
    @TableField("organization")
    private String organization;

    /**
     * 有用数（前端 cCount / helped），由 USER_LIKE 事件增量维护
     */
    @TableField("like_count")
    private Integer likeCount;

    /**
     * 子评论数，用于「查看全部 N 条回复」
     */
    @TableField("reply_count")
    private Integer replyCount;

    /**
     * 是否被采纳为最佳回答 0 否 1 是（问答帖）
     */
    @TableField("accepted")
    private Integer accepted;

    /**
     * 生成列：一个问答帖最多一个采纳答案的唯一性载体（做法同 §2.5 ADDRESS.default_uk）
     */
    @TableField(value = "accepted_uk", insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private Long acceptedUk;

    /**
     * published/hidden/deleted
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

    /**
     * 软删除时间，运营侧回收站用；取消采纳用 accepted=0 而非软删，否则唯一索引仍占位
     */
    @TableLogic
    @TableField("deleted_at")
    private LocalDateTime deletedAt;

}
