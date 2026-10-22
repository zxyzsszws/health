-- =============================================================
-- 海屋筹 数据库初始化：社区模块（13 张表）
-- 依据: 数据库设计v2.md §5
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user.sql（USER）；被 05_shop.sql 依赖（TAG / TARGET_TAG / USER_FAVORITE / USER_FOLLOW）
-- 约定: 1) 枚举一律 varchar + CHECK，取值与 §1.8 前端字符串逐字一致，不做数字映射
--       2) 每表带 created_at / updated_at（§1.4 通用审计列块）；
--          COMMUNITY_POST / POST_COMMENT / EXPERT_ANSWER 额外带 deleted_at 软删除
--       3) 跨模块引用（product_id / sku_id / 多态 target_id / file_id）只建索引不建物理外键，
--          放开示例以 "-- FK(跨模块):" 注释保留（§1.6）
--       4) 运营人员列（auditor_id / accepted_by / handler_id）用 RESTRICT 外键：
--          审核与采纳是可复盘记录，账号注销不得回收痕迹；
--          TARGET_TAG.created_by 是打标人快照列，只留列不建外键也不建索引
--       5) 表名不使用 MySQL 保留字；不加反引号（v1 COMMENT 表已在 §0.2 改名 POST_COMMENT）
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，必须各自声明字符集
SET NAMES utf8mb4;
USE haiwu_health;

-- -------------------------------------------------------------
-- 5.1 COMMUNITY_TOPIC 话题表（v1 无）
-- -------------------------------------------------------------
CREATE TABLE COMMUNITY_TOPIC (
  id                bigint       NOT NULL AUTO_INCREMENT COMMENT '话题主键',
  name              varchar(32)  NOT NULL COMMENT '话题名，如 养生茶饮/家庭监测/睡眠/运动调理/艾灸理疗/滋补膏粉',
  icon              varchar(32)  NULL COMMENT '图标名',
  description       varchar(255) NULL COMMENT '话题说明，话题页头部用',
  post_count        int          NOT NULL DEFAULT 0 COMMENT '帖子数，前端 topics[].count',
  today_post_count  int          NOT NULL DEFAULT 0 COMMENT '今日新增，热度排序用',
  sort_order        int          NOT NULL DEFAULT 0 COMMENT '展示顺序',
  status            varchar(16)  NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name),
  KEY idx_status_sort (status, sort_order),
  CONSTRAINT chk_topic_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '社区话题表';

-- 业务约束（§5.1）：前端话题列表首项「全部」是查询条件不是数据，不入库（topicNames 已剔除）；
-- post_count 由发帖/删帖事件增量维护，允许与真实 COUNT 有小误差，定时任务每日校准。

-- -------------------------------------------------------------
-- 5.11 SENSITIVE_WORD 敏感词与疗效声明字典
-- 先于 COMMUNITY_POST 建：帖子 audit_words 命中的词表在此就位（ER 图 audits 关系为逻辑关联，无外键）
-- -------------------------------------------------------------
CREATE TABLE SENSITIVE_WORD (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '词条主键',
  word        varchar(64)  NOT NULL COMMENT '词条，初始化：根治/治愈/包治/停药/替代用药/替代医生',
  word_type   varchar(32)  NOT NULL COMMENT 'efficacy_claim/medical_ad/prohibited/sensitive',
  action      varchar(16)  NOT NULL DEFAULT 'reject' COMMENT '命中处理 reject 拒绝发布 / review 转人工 / replace 替换展示',
  scope       varchar(32)  NOT NULL DEFAULT 'post' COMMENT '生效范围 post/comment/answer/review，逗号分隔可多值（多值列，不建 CHECK）',
  hit_count   int          NOT NULL DEFAULT 0 COMMENT '命中次数，运营看效果',
  enabled     tinyint      NOT NULL DEFAULT 1 COMMENT '是否启用 0 否 1 是',
  remark      varchar(255) NULL COMMENT '说明，用于给用户的拒绝文案模板',
  created_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_word (word),
  KEY idx_type_enabled (word_type, enabled),
  CONSTRAINT chk_word_type CHECK (word_type IN ('efficacy_claim', 'medical_ad', 'prohibited', 'sensitive')),
  CONSTRAINT chk_word_action CHECK (action IN ('reject', 'review', 'replace')),
  CONSTRAINT chk_word_enabled CHECK (enabled IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '敏感词与疗效声明字典表';

-- 业务约束（§5.11）：审核在写入前执行，命中 reject 返回 4221 并回显命中词；词表本地缓存 60 秒，变更走广播刷新。

-- -------------------------------------------------------------
-- 5.2 COMMUNITY_POST 社区帖子表
-- -------------------------------------------------------------
CREATE TABLE COMMUNITY_POST (
  id                bigint       NOT NULL AUTO_INCREMENT COMMENT '帖子主键',
  user_id           bigint       NOT NULL COMMENT '作者，RESTRICT：删除账号不级联删帖（§1.6 / §5.2）',
  topic_id          bigint       NOT NULL COMMENT '所属话题，RESTRICT：话题下架前先由业务迁移帖子',
  type              varchar(16)  NOT NULL COMMENT 'share 分享 / qa 问答（与前端完全一致，§1.8）',
  title             varchar(128) NULL COMMENT '标题；服务层按前端规则校验 6~40 字（postLimits.titleMin/titleMax）',
  content           text         NOT NULL COMMENT 'Markdown 原文；服务层校验 20~1000 字；PostDetail.table 数据表用 Markdown 表格存在本列，不另建表',
  summary           varchar(255) NULL COMMENT '摘要，列表页截断用（前端信息流固定 4 行截断，摘要可省一次渲染截取）',
  constitution_tag  varchar(32)  NULL COMMENT '作者署名体质（发帖页九选一，默认取当前方案体质），取值对齐 CONSTITUTION.name（§1.8），是发布时快照故不建外键',
  disclosed         tinyint      NOT NULL DEFAULT 0 COMMENT '作者是否勾选「内容为自记观察、不构成诊断」声明，未勾选不允许发布',
  status            varchar(16)  NOT NULL DEFAULT 'published' COMMENT 'draft/published/hidden/deleted（§1.8）',
  audit_status      varchar(16)  NOT NULL DEFAULT 'pending' COMMENT '机器+人工审核状态 pending/approved/rejected（§1.8）',
  audit_reason      varchar(255) NULL COMMENT '拒绝原因，命中词回显，如 内容出现「根治、治愈」',
  audit_words       varchar(255) NULL COMMENT '命中敏感词列表，逗号分隔，逻辑引用 SENSITIVE_WORD.word 不建外键',
  auditor_id        bigint       NULL COMMENT '人工审核人，可复盘记录：FK RESTRICT，账号注销不回收审核痕迹',
  audited_at        datetime     NULL COMMENT '审核时间',
  view_count        int          NOT NULL DEFAULT 0 COMMENT '浏览量（v1 列为后期，前端详情页已展示）',
  like_count        int          NOT NULL DEFAULT 0 COMMENT '点赞数，由 USER_LIKE 事件增量维护',
  comment_count     int          NOT NULL DEFAULT 0 COMMENT '评论数（含楼中楼），由 POST_COMMENT 事件增量维护',
  favorite_count    int          NOT NULL DEFAULT 0 COMMENT '收藏数，由 USER_FAVORITE 事件增量维护',
  answer_count      int          NOT NULL DEFAULT 0 COMMENT '专家回答数（前端 Post.answered），与 EXPERT_ANSWER 数量同步',
  is_top            tinyint      NOT NULL DEFAULT 0 COMMENT '话题内置顶 0 否 1 是',
  published_at      datetime     NULL COMMENT '首次发布时间（前端 createdAt），草稿转发布时写入',
  last_comment_at   datetime     NULL COMMENT '最近评论时间，按互动排序用',
  created_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at        datetime     NULL COMMENT '运营侧回收站软删除，业务删除态以 status=deleted 为准（§1.4）',
  PRIMARY KEY (id),
  KEY idx_type_status_pub (type, status, published_at),
  KEY idx_topic_status_pub (topic_id, status, published_at),
  KEY idx_user_created (user_id, created_at),
  KEY idx_audit_status (audit_status),
  KEY idx_auditor_id (auditor_id),
  KEY idx_last_comment (last_comment_at),
  CONSTRAINT fk_post_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT fk_post_topic FOREIGN KEY (topic_id) REFERENCES COMMUNITY_TOPIC (id) ON DELETE RESTRICT,
  CONSTRAINT fk_post_auditor FOREIGN KEY (auditor_id) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT chk_post_type CHECK (type IN ('share', 'qa')),
  CONSTRAINT chk_post_status CHECK (status IN ('draft', 'published', 'hidden', 'deleted')),
  CONSTRAINT chk_post_audit_status CHECK (audit_status IN ('pending', 'approved', 'rejected')),
  CONSTRAINT chk_post_disclosed CHECK (disclosed IN (0, 1)),
  CONSTRAINT chk_post_is_top CHECK (is_top IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '社区帖子表';

-- 业务约束（§5.2）：可见帖子条件固定为 status='published' AND audit_status='approved'，查询封装在 DAO 层；
-- 账号注销走 status='deleted' 并匿名化 constitution_tag，不级联删帖；
-- 计数器写入用 UPDATE ... SET like_count = like_count + 1 保证并发正确，详情页主体走 Redis 缓存，计数允许 5 秒延迟。

-- -------------------------------------------------------------
-- 5.3 POST_MEDIA 帖子媒体表
-- -------------------------------------------------------------
CREATE TABLE POST_MEDIA (
  id             bigint       NOT NULL AUTO_INCREMENT COMMENT '媒体主键',
  post_id        bigint       NOT NULL COMMENT '所属帖子，纯子记录 CASCADE（§1.6）',
  file_id        bigint       NOT NULL COMMENT '媒体文件，逻辑引用 file-service，不建物理外键（§1.3）',
  media_type     varchar(16)  NOT NULL COMMENT 'image/video（沿用 v1 取值）',
  width          int          NULL COMMENT '像素宽，列表页预留图片位避免抖动',
  height         int          NULL COMMENT '像素高',
  duration_ms    int          NULL COMMENT '视频时长（毫秒），image 为 NULL',
  cover_file_id  bigint       NULL COMMENT '视频封面文件，逻辑引用 file-service',
  alt_text       varchar(255) NULL COMMENT '无障碍替代文本，前端 media[{src,alt}]',
  sort_order     int          NOT NULL DEFAULT 0 COMMENT '帖内排序',
  created_at     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_post_sort (post_id, sort_order),
  CONSTRAINT fk_media_post FOREIGN KEY (post_id) REFERENCES COMMUNITY_POST (id) ON DELETE CASCADE,
  CONSTRAINT chk_media_type CHECK (media_type IN ('image', 'video'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '帖子媒体表';

-- 业务约束（§5.3）：单帖媒体上限 3（postLimits.mediaMax，服务层校验，同时进 SYS_CONFIG.community_media_max）。

-- -------------------------------------------------------------
-- 5.4 TAG 通用标签表（商品与评价域在 05_shop.sql 复用本表，不再各建）
-- -------------------------------------------------------------
CREATE TABLE TAG (
  id          bigint      NOT NULL AUTO_INCREMENT COMMENT '标签主键',
  name        varchar(32) NOT NULL COMMENT '标签名（帖子自造标签前端限 8 字，列宽留余量）',
  tag_type    varchar(16) NOT NULL COMMENT '所属域 community/product/review，避免帖子标签混进商品标签云',
  use_count   int         NOT NULL DEFAULT 0 COMMENT '使用次数，热门标签与自动补全用',
  is_system   tinyint     NOT NULL DEFAULT 0 COMMENT '1 运营预置（评价印象词）0 用户自造',
  status      varchar(16) NOT NULL DEFAULT 'active' COMMENT 'active/blocked，blocked 用于违规标签下架',
  created_at  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_type_name (tag_type, name),
  KEY idx_type_use (tag_type, use_count),
  CONSTRAINT chk_tag_type CHECK (tag_type IN ('community', 'product', 'review')),
  CONSTRAINT chk_tag_is_system CHECK (is_system IN (0, 1)),
  CONSTRAINT chk_tag_status CHECK (status IN ('active', 'blocked'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '通用标签表（无外键，被 TARGET_TAG 引用）';

-- -------------------------------------------------------------
-- 5.4 TARGET_TAG 标签-目标关联表
-- -------------------------------------------------------------
CREATE TABLE TARGET_TAG (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  tag_id       bigint       NOT NULL COMMENT '标签，关联表 CASCADE（§1.6）',
  target_type  varchar(16)  NOT NULL COMMENT 'post/product/product_review（CHECK 一次写全，商品与评价直接复用）',
  target_id    bigint       NOT NULL COMMENT '目标 ID，多态列：逻辑引用，只建 idx_target 不建物理外键',
  created_by   bigint       NULL COMMENT '打标人（用户自造标签场景）：账号注销时标签关系保留，不建外键也不建索引',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_target (tag_id, target_type, target_id),
  KEY idx_target (target_type, target_id),
  CONSTRAINT fk_target_tag_tag FOREIGN KEY (tag_id) REFERENCES TAG (id) ON DELETE CASCADE,
  CONSTRAINT chk_target_tag_type CHECK (target_type IN ('post', 'product', 'product_review'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '通用标签关联表';

-- FK(跨模块): ALTER TABLE TARGET_TAG ADD CONSTRAINT fk_target_tag_product FOREIGN KEY (target_id) REFERENCES PRODUCT (id) ON DELETE CASCADE;   -- 仅 target_type='product' 时有意义，多态列实际不放开
-- 业务约束（§5.4）：单目标标签数上限 3（帖子）/5（评价），服务层校验；同名标签按 tag_type 归一，不做跨域合并。

-- -------------------------------------------------------------
-- 5.5 POST_COMMENT 评论表（重命名自 v1 COMMENT，§0.2）
-- -------------------------------------------------------------
CREATE TABLE POST_COMMENT (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '评论主键',
  post_id      bigint       NOT NULL COMMENT '所属帖子，删除帖子级联删除评论（沿用 v1）',
  user_id      bigint       NOT NULL COMMENT '评论人，关联行为记录 CASCADE',
  parent_id    bigint       NULL COMMENT '直接父级评论，自关联 CASCADE（§5.5 业务约束）',
  root_id      bigint       NULL COMMENT '所属顶层评论 ID，楼中楼分页用；不建自关联外键，删除链路由 parent_id CASCADE 覆盖，取值由服务层保证',
  floor_no     int          NOT NULL DEFAULT 0 COMMENT '楼层号（前端 Comment.floor），顶层从 1 开始，子评论为 0',
  reply_no     int          NOT NULL DEFAULT 0 COMMENT '楼内序号',
  role         varchar(16)  NOT NULL DEFAULT 'user' COMMENT '评论人身份徽标 user/author/expert（前端 roleOf，author 用于作者自评）',
  content      varchar(500) NOT NULL COMMENT '内容；前端限 300 字（PostDetail.vue:285），列宽留余量',
  like_count   int          NOT NULL DEFAULT 0 COMMENT '有用数（v1 无，前端 cCount），由 USER_LIKE 事件增量维护',
  reply_count  int          NOT NULL DEFAULT 0 COMMENT '子评论数，用于「查看全部 N 条回复」',
  accepted     tinyint      NOT NULL DEFAULT 0 COMMENT '是否被作者采纳（采纳态同时体现在 EXPERT_ANSWER，本列用于评论式回答）',
  status       varchar(16)  NOT NULL DEFAULT 'published' COMMENT 'published/hidden/deleted',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at   datetime     NULL COMMENT '软删除时间，运营侧回收站用',
  PRIMARY KEY (id),
  KEY idx_post_floor_time (post_id, floor_no, created_at),
  KEY idx_root_time (root_id, created_at),
  KEY idx_parent_id (parent_id),
  KEY idx_user_created (user_id, created_at),
  CONSTRAINT fk_comment_post FOREIGN KEY (post_id) REFERENCES COMMUNITY_POST (id) ON DELETE CASCADE,
  CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT fk_comment_parent FOREIGN KEY (parent_id) REFERENCES POST_COMMENT (id) ON DELETE CASCADE,
  CONSTRAINT chk_comment_role CHECK (role IN ('user', 'author', 'expert')),
  CONSTRAINT chk_comment_accepted CHECK (accepted IN (0, 1)),
  CONSTRAINT chk_comment_status CHECK (status IN ('published', 'hidden', 'deleted'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '帖子评论表（含楼中楼）';

-- 业务约束（§5.5）：层级最多 2 层（顶层 + 楼中楼），root_id 为顶层 ID，禁止三级嵌套，服务层校验。

-- -------------------------------------------------------------
-- 5.6 EXPERT_ANSWER 专家解答表（v1 明确删除，v2 恢复）
-- -------------------------------------------------------------
CREATE TABLE EXPERT_ANSWER (
  id            bigint       NOT NULL AUTO_INCREMENT COMMENT '回答主键',
  post_id       bigint       NOT NULL COMMENT '所回答的帖子，纯子记录 CASCADE（§1.6）',
  user_id       bigint       NOT NULL COMMENT '专家账号，建议具备 EXPERT 角色；RESTRICT：解答是可复盘内容，不随账号级联删除',
  organization  varchar(128) NULL COMMENT '机构，如 市中医院、海屋筹',
  department    varchar(64)  NULL COMMENT '科室，如 治未病科、随访组',
  expert_title  varchar(64)  NULL COMMENT '职称，如 副主任医师、健康管理师',
  content       text         NOT NULL COMMENT '回答正文',
  accepted      tinyint      NOT NULL DEFAULT 0 COMMENT '是否被采纳为最佳回答 0 否 1 是',
  accepted_by   bigint       NULL COMMENT '采纳操作人（通常是发帖人），可复盘记录：FK RESTRICT',
  accepted_at   datetime     NULL COMMENT '采纳时间',
  accepted_uk   bigint GENERATED ALWAYS AS (IF(accepted = 1, post_id, NULL)) STORED COMMENT '生成列：一个问答帖最多一个采纳答案的唯一性载体（做法同 §2.3）',
  like_count    int          NOT NULL DEFAULT 0 COMMENT '有用数（前端 helped），由 USER_LIKE 事件增量维护',
  audit_status  varchar(16)  NOT NULL DEFAULT 'pending' COMMENT '医疗类内容必须审核 pending/approved/rejected（§1.8）',
  audit_reason  varchar(255) NULL COMMENT '拒绝原因',
  status        varchar(16)  NOT NULL DEFAULT 'pending' COMMENT 'pending/published/hidden（§1.8）',
  created_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at    datetime     NULL COMMENT '软删除时间；取消采纳用 accepted=0 而非软删，否则 uk_accepted_per_post 仍占位',
  PRIMARY KEY (id),
  UNIQUE KEY uk_accepted_per_post (accepted_uk),
  KEY idx_post_accepted (post_id, accepted, created_at),
  KEY idx_user_time (user_id, created_at),
  KEY idx_audit_status (audit_status),
  KEY idx_accepted_by (accepted_by),
  CONSTRAINT fk_answer_post FOREIGN KEY (post_id) REFERENCES COMMUNITY_POST (id) ON DELETE CASCADE,
  CONSTRAINT fk_answer_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT fk_answer_accepted_by FOREIGN KEY (accepted_by) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT chk_answer_accepted CHECK (accepted IN (0, 1)),
  CONSTRAINT chk_answer_audit_status CHECK (audit_status IN ('pending', 'approved', 'rejected')),
  CONSTRAINT chk_answer_status CHECK (status IN ('pending', 'published', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '专家解答表';

-- 业务约束（§5.6）：仅 type='qa' 的帖子可被专家回答，COMMUNITY_POST.answer_count 与本表数量同步；
-- 采纳后向专家发 USER_NOTIFICATION(msg_type='community')，帖子状态不变；
-- 前端把专家回答与评论分两块渲染，接口分别返回 answers 与 comments。

-- -------------------------------------------------------------
-- 5.7 POST_PRODUCT 帖子关联商品表
-- -------------------------------------------------------------
CREATE TABLE POST_PRODUCT (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  post_id     bigint       NOT NULL COMMENT '所属帖子，纯子记录 CASCADE',
  product_id  bigint       NOT NULL COMMENT '商品，跨模块逻辑引用（§1.6），只建索引不建物理外键',
  sku_id      bigint       NULL COMMENT '指定规格，跨模块逻辑引用，只建索引不建物理外键',
  remark      varchar(255) NULL COMMENT '作者说明，如「我用的是这个型号」',
  sort_order  int          NOT NULL DEFAULT 0 COMMENT '帖内展示排序',
  created_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_post_sort (post_id, sort_order),
  KEY idx_product (product_id),
  KEY idx_sku (sku_id),
  CONSTRAINT fk_product_link_post FOREIGN KEY (post_id) REFERENCES COMMUNITY_POST (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '帖子关联商品表';

-- FK(跨模块): ALTER TABLE POST_PRODUCT ADD CONSTRAINT fk_product_link_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE RESTRICT;
-- FK(跨模块): ALTER TABLE POST_PRODUCT ADD CONSTRAINT fk_product_link_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE RESTRICT;
-- 业务约束（§5.7）：单帖最多 3 个关联商品；必须是 on_sale 商品才能写入（下架商品保留但接口标记）；对应前端 PostDetail.related 与详情页「同款」位。

-- -------------------------------------------------------------
-- 5.8 USER_LIKE 点赞表
-- -------------------------------------------------------------
CREATE TABLE USER_LIKE (
  id           bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      bigint      NOT NULL COMMENT '点赞人，行为数据随账号清理 CASCADE',
  target_type  varchar(16) NOT NULL COMMENT 'post/comment/answer/review（§1.8，点赞三处 + 评价有用）',
  target_id    bigint      NOT NULL COMMENT '目标 ID，多态列：逻辑引用，只建 idx_target 不建物理外键',
  created_at   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间（取消即物理删除，只追加语义由唯一索引保证）',
  updated_at   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_target (user_id, target_type, target_id),
  KEY idx_target (target_type, target_id),
  CONSTRAINT fk_like_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_like_target_type CHECK (target_type IN ('post', 'comment', 'answer', 'review'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '点赞表（行数超 5000 万后可按 user_id 哈希分片，§1.5）';

-- FK(跨模块): ALTER TABLE USER_LIKE ADD CONSTRAINT fk_like_product_review FOREIGN KEY (target_id) REFERENCES PRODUCT_REVIEW (id) ON DELETE CASCADE;   -- 仅 target_type='review' 时有意义，多态列实际不放开
-- 业务约束（§5.8）：一个用户对同一目标只能有一条；前端「点赞/取消」是幂等切换（CommunityFeed.vue:32-36）；like_count 与本表增量同步。

-- -------------------------------------------------------------
-- 5.9 USER_FAVORITE 收藏表
-- -------------------------------------------------------------
CREATE TABLE USER_FAVORITE (
  id               bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id          bigint        NOT NULL COMMENT '收藏人，行为数据随账号清理 CASCADE',
  target_type      varchar(16)   NOT NULL COMMENT 'post/product/shop（§1.8）',
  target_id        bigint        NOT NULL COMMENT '目标 ID，多态列：逻辑引用，只建 idx_target 不建物理外键',
  folder_name      varchar(64)   NULL COMMENT '收藏夹分组，后期',
  price_snapshot   decimal(12,2) NULL COMMENT '收藏商品时的价格',
  favorited_price  decimal(12,2) NULL COMMENT '加入后最低价，支撑「我的收藏」降价排序',
  created_at       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  updated_at       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_target (user_id, target_type, target_id),
  KEY idx_target (target_type, target_id),
  KEY idx_user_time (user_id, created_at),
  CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_favorite_target_type CHECK (target_type IN ('post', 'product', 'shop'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '收藏表（帖子/商品/店铺统一）';

-- FK(跨模块): ALTER TABLE USER_FAVORITE ADD CONSTRAINT fk_favorite_product FOREIGN KEY (target_id) REFERENCES PRODUCT (id) ON DELETE CASCADE;   -- 仅 target_type='product' 时有意义，多态列实际不放开
-- 业务约束（§5.9）：PostDetail.vue:240 收藏帖子、ProductCard.vue:10 与 CartPage.vue:78 收藏商品、BrandStore.vue:21 店铺关注全部归入本表与 USER_FOLLOW，不再各建一张；
-- 「我的收藏」降价排序（UserFavorites.vue 的 recent|price|sale）需 price_snapshot/favorited_price 与 sold_count 联表。

-- -------------------------------------------------------------
-- 5.10 USER_FOLLOW 关注表
-- -------------------------------------------------------------
CREATE TABLE USER_FOLLOW (
  id           bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      bigint      NOT NULL COMMENT '关注人，行为数据随账号清理 CASCADE',
  target_type  varchar(16) NOT NULL COMMENT '关注对象类型 user/shop（§1.8，PostDetail.vue:188、BrandStore.vue:14）',
  target_id    bigint      NOT NULL COMMENT '被关注用户或店铺 ID，多态列：逻辑引用，只建 idx_target 不建物理外键',
  created_at   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关注时间',
  updated_at   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_target (user_id, target_type, target_id),
  KEY idx_target (target_type, target_id),
  CONSTRAINT fk_follow_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_follow_target_type CHECK (target_type IN ('user', 'shop'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '关注表（用户/店铺统一）';

-- FK(跨模块): ALTER TABLE USER_FOLLOW ADD CONSTRAINT fk_follow_shop FOREIGN KEY (target_id) REFERENCES SHOP (id) ON DELETE CASCADE;   -- 仅 target_type='shop' 时有意义，多态列实际不放开
-- 业务约束（§5.10）：SHOP.follower_count 由本表增量维护；关注作者后其新帖进入关注流为后期功能，本期只落数据关系。

-- -------------------------------------------------------------
-- 5.12 CONTENT_REPORT 举报表（P2：前端未做入口，接口先于 UI）
-- -------------------------------------------------------------
CREATE TABLE CONTENT_REPORT (
  id            bigint       NOT NULL AUTO_INCREMENT COMMENT '举报主键',
  reporter_id   bigint       NOT NULL COMMENT '举报人，举报属一次性行为数据 CASCADE（§5.12）',
  target_type   varchar(16)  NOT NULL COMMENT '被举报对象 post/comment/answer/review/user',
  target_id     bigint       NOT NULL COMMENT '对象 ID，多态列：逻辑引用，只建唯一索引不建物理外键',
  reason_type   varchar(32)  NOT NULL COMMENT 'false_claims/ad/abuse/porn/privacy/copyright/other',
  reason        varchar(255) NULL COMMENT '补充说明，重复举报累加本列',
  status        varchar(16)  NOT NULL DEFAULT 'pending' COMMENT '处理状态 pending/accepted/rejected',
  handler_id    bigint       NULL COMMENT '处理人，处置结论可复盘：FK RESTRICT，账号注销不回收处理记录',
  handle_result varchar(255) NULL COMMENT '处理结论',
  handled_at    datetime     NULL COMMENT '处理时间',
  created_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '举报时间',
  updated_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_reporter_target (reporter_id, target_type, target_id),
  KEY idx_status_time (status, created_at),
  KEY idx_target (target_type, target_id),
  KEY idx_handler_id (handler_id),
  CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT fk_report_handler FOREIGN KEY (handler_id) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT chk_report_target_type CHECK (target_type IN ('post', 'comment', 'answer', 'review', 'user')),
  CONSTRAINT chk_report_reason_type CHECK (reason_type IN ('false_claims', 'ad', 'abuse', 'porn', 'privacy', 'copyright', 'other')),
  CONSTRAINT chk_report_status CHECK (status IN ('pending', 'accepted', 'rejected'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '内容举报表';

-- 业务约束（§5.12）：同一目标同一举报人只留一条，重复举报累加 reason；处理为 accepted 时把目标置 hidden。

-- =============================================================
-- 初始化数据（§7.3）
-- =============================================================

-- 话题 6 行（§5.1，名称与帖子数量级取自前端 api/community.ts:96-104）
-- post_count 为演示计数，上线后由发帖/删帖事件增量维护并每日校准；today_post_count 由发帖事件滚动，初始化置 0
-- 前端首项「全部」(count 12840) 是查询条件不是数据，不入库（api/community.ts:106 topicNames 已剔除）
INSERT INTO COMMUNITY_TOPIC (name, icon, description, post_count, today_post_count, sort_order) VALUES
  ('养生茶饮', NULL, '代茶饮、陈皮与茶饼的日常自记饮用观察', 3211, 0, 1),
  ('家庭监测', NULL, '血压计、体脂秤等家用设备的读数记录与趋势交流', 2890, 0, 2),
  ('睡眠', NULL, '入睡时间、夜醒与睡眠时长的自记观察', 2153, 0, 3),
  ('运动调理', NULL, '八段锦、快走等运动方案与身体反应记录', 1806, 0, 4),
  ('艾灸理疗', NULL, '艾灸、泡脚与穴位理疗的操作记录与体感', 1442, 0, 5),
  ('滋补膏粉', NULL, '膏方、孢子粉与灵芝类滋补品的自用观察', 1338, 0, 6);

-- 敏感词与疗效声明 6 行（§5.11，词条取自前端 api/community.ts:133 bannedClaims，实时拒绝见 stores/community.ts:104-108）
-- word_type/action/scope 与发帖规范第 2 条一致：社区只收录自记观察，不给出疗效结论
INSERT INTO SENSITIVE_WORD (word, word_type, action, scope, remark) VALUES
  ('根治', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论'),
  ('治愈', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论'),
  ('包治', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论'),
  ('停药', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论'),
  ('替代用药', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论'),
  ('替代医生', 'efficacy_claim', 'reject', 'post,comment,answer,review', '社区只收录自记观察，不给出疗效结论');
