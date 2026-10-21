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
 * 社区帖子表 — 表 COMMUNITY_POST，schema haiwu_community。
 */
@Data
@TableName("COMMUNITY_POST")
public class CommunityPost implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 帖子主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 作者，RESTRICT：删除账号不级联删帖（§1.6）
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 所属话题，RESTRICT：话题下架前先由业务迁移帖子
     */
    @TableField("topic_id")
    private Long topicId;

    /**
     * share 分享 / qa 问答（与前端完全一致，§1.8）
     */
    @TableField("type")
    private String type;

    /**
     * 标题；服务层按前端规则校验 6~40 字（postLimits.titleMin/titleMax）
     */
    @TableField("title")
    private String title;

    /**
     * Markdown 原文；服务层校验 20~1000 字；详情页数据表用 Markdown 表格存在本列，不另建表
     */
    @TableField("content")
    private String content;

    /**
     * 摘要，列表页截断用（前端信息流固定 4 行截断，摘要可省一次渲染截取）
     */
    @TableField("summary")
    private String summary;

    /**
     * 作者署名体质（发帖页九选一，默认取当前方案体质），取值以 §1.9 九体质常量为限；发布时快照故不建外键
     */
    @TableField("constitution_tag")
    private String constitutionTag;

    /**
     * 作者是否勾选「内容为自记观察、不构成诊断」声明，未勾选不允许发布
     */
    @TableField("disclosed")
    private Integer disclosed;

    /**
     * draft/published/hidden/deleted（§1.8）
     */
    @TableField("status")
    private String status;

    /**
     * 机器+人工审核状态 pending/approved/rejected（§1.8）
     */
    @TableField("audit_status")
    private String auditStatus;

    /**
     * 拒绝原因，命中词回显，如 内容出现「根治、治愈」
     */
    @TableField("audit_reason")
    private String auditReason;

    /**
     * 命中敏感词列表，逗号分隔，逻辑引用 SENSITIVE_WORD.word 不建外键
     */
    @TableField("audit_words")
    private String auditWords;

    /**
     * 人工审核人，可复盘记录：FK RESTRICT，账号注销不回收审核痕迹
     */
    @TableField("auditor_id")
    private Long auditorId;

    /**
     * 审核时间
     */
    @TableField("audited_at")
    private LocalDateTime auditedAt;

    /**
     * 帖子标签名数组 ["八段锦","血压"]，代 TAG/TARGET_TAG；自造标签 ≤5 个、单个 ≤8 字，服务层校验，v2 拆表后此列删除
     */
    @TableField("tag_names_json")
    private String tagNamesJson;

    /**
     * 关联商品整块 [{"productId","skuId","remark"}]，代 POST_PRODUCT；单帖 ≤3 个，v2 拆表后此列删除
     */
    @TableField("related_product_ids_json")
    private String relatedProductIdsJson;

    /**
     * 浏览量
     */
    @TableField("view_count")
    private Integer viewCount;

    /**
     * 点赞数，由 USER_LIKE 事件增量维护
     */
    @TableField("like_count")
    private Integer likeCount;

    /**
     * 评论数（含楼中楼），由 POST_COMMENT 事件增量维护
     */
    @TableField("comment_count")
    private Integer commentCount;

    /**
     * 收藏数，由 USER_FAVORITE 事件增量维护
     */
    @TableField("favorite_count")
    private Integer favoriteCount;

    /**
     * 专家回答数（前端 Post.answered），v1.5 由 POST_COMMENT 中 role=expert 且 published 的行计数同步
     */
    @TableField("answer_count")
    private Integer answerCount;

    /**
     * 话题内置顶 0 否 1 是
     */
    @TableField("is_top")
    private Integer isTop;

    /**
     * 首次发布时间（前端 createdAt），草稿转发布时写入
     */
    @TableField("published_at")
    private LocalDateTime publishedAt;

    /**
     * 最近评论时间，按互动排序用
     */
    @TableField("last_comment_at")
    private LocalDateTime lastCommentAt;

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
     * 运营侧回收站软删除，业务删除态以 status=deleted 为准（§1.4）
     */
    @TableLogic
    @TableField("deleted_at")
    private LocalDateTime deletedAt;

}
