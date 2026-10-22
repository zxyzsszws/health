-- =============================================================
-- 海屋筹 数据库初始化：AI 模块（4 张表）
-- 依据: 数据库设计v2.md §4
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user.sql（USER）、02_health.sql（HEALTH_PROFILE、CONSTITUTION）
-- 约定: 1) 状态机 varchar + CHECK，取值与 §1.8 枚举对齐表逐字一致，不做数字映射
--       2) 每表带 created_at / updated_at；*_RECORD 与流水表不软删，只归档
--       3) 舌象特征值直接用中文原样存值，本期不建中医术语码表（§4.2 说明）
--       4) image_file_id / sublingual_file_id 逻辑指向 file-service，不建物理外键
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，必须各自声明字符集
SET NAMES utf8mb4;
USE haiwu_health;

-- -------------------------------------------------------------
-- 4.1 TONGUE_RECORD 舌象记录表
-- -------------------------------------------------------------
CREATE TABLE TONGUE_RECORD (
  id                    bigint        NOT NULL AUTO_INCREMENT      COMMENT '舌象记录主键',
  user_id               bigint        NOT NULL                     COMMENT '所属用户',
  health_profile_id     bigint        NOT NULL                     COMMENT '归档到的健康档案，报告对比需要',
  image_file_id         bigint        NOT NULL                     COMMENT '舌象图片文件 ID，逻辑指向 file-service',
  sublingual_file_id    bigint        NULL                         COMMENT '舌下络脉照文件 ID，sublingual_vein 判定的依据图',
  capture_time          datetime      NOT NULL                     COMMENT '拍摄时间，历史列表按此排序',
  capture_source        varchar(16)   NOT NULL DEFAULT 'camera'    COMMENT '采集方式 camera 拍照 / upload 相册上传',
  device_info           varchar(128)  NULL                         COMMENT '拍摄设备，冗余自 environment_json.device，用于按机型统计失败率',
  environment_json      json          NULL                         COMMENT '拍摄环境，固定形状 {"device":"iPhone 15 前置","light":"自然散射光，色温偏中性","distance":"约 20cm"}；device 冗余到 device_info，用于按机型统计失败率',
  status                varchar(16)   NOT NULL DEFAULT 'pending'   COMMENT '分析状态，analyzing 为异步队列与前端 4 步进度预留',
  progress              tinyint       NOT NULL DEFAULT 0           COMMENT '分析进度，前端 4 步 = 25/50/75/100',
  fail_reason_code      varchar(32)   NULL                         COMMENT '失败原因编码，前端"光线不足"一类文案的来源',
  fail_reason           varchar(255)  NULL                         COMMENT '失败原因可读文本',
  retry_count           tinyint       NOT NULL DEFAULT 0           COMMENT '重试次数，failed 重新分析复用本行并 +1，不新增记录',
  analysis_duration_ms  int           NULL                         COMMENT '分析耗时，用于监控',
  created_at            datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at            datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_capture (user_id, capture_time),
  KEY idx_profile_capture (health_profile_id, capture_time),
  KEY idx_status (status),
  KEY idx_fail_code (fail_reason_code),
  CONSTRAINT fk_tongue_record_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,  -- FK(跨模块) 拆库时改为逻辑引用
  CONSTRAINT fk_tongue_record_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,  -- FK(跨模块)
  CONSTRAINT chk_tongue_record_status CHECK (status IN ('pending', 'analyzing', 'analyzed', 'failed')),
  CONSTRAINT chk_tongue_record_capture_source CHECK (capture_source IN ('camera', 'upload')),
  CONSTRAINT chk_tongue_record_fail_reason CHECK (fail_reason_code IN ('low_light', 'blur', 'no_tongue', 'timeout', 'engine_error') OR fail_reason_code IS NULL),
  CONSTRAINT chk_tongue_record_progress CHECK (progress BETWEEN 0 AND 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '舌象记录表';

-- -------------------------------------------------------------
-- 4.2 TONGUE_ANALYSIS 舌象分析结果表
--    只有 TONGUE_RECORD.status='analyzed' 才存在本表记录（§4.1 业务约束）
-- -------------------------------------------------------------
CREATE TABLE TONGUE_ANALYSIS (
  id                     bigint        NOT NULL AUTO_INCREMENT  COMMENT '分析结果主键',
  tongue_record_id       bigint        NOT NULL                 COMMENT '所属舌象记录，1:1，级联删除',
  primary_constitution   varchar(32)   NOT NULL                 COMMENT '主体质（CONSTITUTION.name），= 得分最高的偏颇体质或平和质',
  secondary_constitution varchar(32)   NULL                     COMMENT '次要体质',
  tongue_color           varchar(32)   NULL                     COMMENT '舌色：淡白/淡红/红/绛',
  tongue_shape           varchar(32)   NULL                     COMMENT '舌形：胖大/瘦薄/裂纹/齿痕；前端存组合串时本列放主形，组合描述进 feature_json',
  coating_color          varchar(32)   NULL                     COMMENT '苔色：白/黄/灰黑',
  coating_thickness      varchar(32)   NULL                     COMMENT '苔质：薄/厚/腻/薄腻/厚腻/燥',
  tooth_mark             varchar(16)   NULL                     COMMENT '齿痕：无/轻度/中度/重度',
  sublingual_vein        varchar(32)   NULL                     COMMENT '舌下络脉：平直/轻度迂曲/中度迂曲/怒张',
  feature_json           json          NULL                     COMMENT '特征标签数组，如 ["舌淡胖","边有齿痕","苔白腻"]，前端特征词云直接取用',
  cause_analysis         json          NULL                     COMMENT '病因分析数组，TongueReport 展示的四条',
  syndrome               varchar(64)   NULL                     COMMENT '证型倾向，如 气虚质兼痰湿',
  confidence             decimal(5, 2) NULL                     COMMENT '整体置信度 0~100，为空时前端不显示置信度区块',
  summary                text          NULL                     COMMENT '结论正文',
  suggestion             varchar(512)  NULL                     COMMENT '一句话建议',
  engine_code            varchar(64)   NULL                     COMMENT '识别引擎标识',
  engine_version         varchar(32)   NULL                     COMMENT '模型版本，用于结果可追溯',
  raw_result             json          NULL                     COMMENT '引擎原始返回，仅审计与回归对比，不参与展示',
  analyzed_at            datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '分析完成时间',
  created_at             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_tongue_record (tongue_record_id),
  KEY idx_syndrome (syndrome),
  KEY idx_primary_constitution (primary_constitution),
  KEY idx_analyzed_at (analyzed_at),
  CONSTRAINT fk_tongue_analysis_record FOREIGN KEY (tongue_record_id) REFERENCES TONGUE_RECORD (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '舌象分析结果表';

-- -------------------------------------------------------------
-- 4.3 TONGUE_CONSTITUTION_SCORE 体质得分明细表
--    每次分析固定写 9 行（九种体质全量），缺失按 0 分并标注
-- -------------------------------------------------------------
CREATE TABLE TONGUE_CONSTITUTION_SCORE (
  id                bigint         NOT NULL AUTO_INCREMENT  COMMENT '体质得分主键',
  analysis_id       bigint         NOT NULL                 COMMENT '所属分析，级联删除',
  constitution_code varchar(32)    NOT NULL                 COMMENT '体质编码，引用 CONSTITUTION.code',
  constitution_name varchar(32)    NOT NULL                 COMMENT '名称快照，避免字典变更后历史报告改名',
  score             decimal(5, 2)  NOT NULL                 COMMENT '得分，前端雷达图 0~100',
  rank_no           int            NOT NULL                 COMMENT '本次分析内排名，Top4 直接按此过滤',
  created_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_analysis_constitution (analysis_id, constitution_code),
  KEY idx_constitution_score (constitution_code, score),
  KEY idx_analysis_rank (analysis_id, rank_no),
  CONSTRAINT fk_tongue_score_analysis FOREIGN KEY (analysis_id) REFERENCES TONGUE_ANALYSIS (id) ON DELETE CASCADE,
  CONSTRAINT fk_tongue_score_constitution FOREIGN KEY (constitution_code) REFERENCES CONSTITUTION (code) ON DELETE RESTRICT,  -- FK(跨模块) 被引用列 uk_code 为 UNIQUE KEY，InnoDB 允许
  CONSTRAINT chk_tongue_score_value CHECK (score BETWEEN 0 AND 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '舌象体质得分明细表';

-- -------------------------------------------------------------
-- 4.4 AI_USAGE_LOG AI 调用流水表（P2，只追加）
--    每人每日舌诊次数配额走 Redis 计数，本表用于事后核对
-- -------------------------------------------------------------
CREATE TABLE AI_USAGE_LOG (
  id                bigint         NOT NULL AUTO_INCREMENT  COMMENT '调用流水主键',
  user_id           bigint         NOT NULL                 COMMENT '发起人',
  biz_type          varchar(32)    NOT NULL                 COMMENT '业务类型 tongue/chat/report_parse/plan_generate',
  biz_id            bigint         NULL                     COMMENT '业务对象 ID，如舌象记录 ID',
  model             varchar(64)    NOT NULL                 COMMENT '模型名',
  prompt_tokens     int            NOT NULL DEFAULT 0       COMMENT '输入 token',
  completion_tokens int            NOT NULL DEFAULT 0       COMMENT '输出 token',
  total_tokens      int            NOT NULL DEFAULT 0       COMMENT '合计 token',
  cost_amount       decimal(10, 4) NOT NULL DEFAULT 0       COMMENT '成本，单位元',
  latency_ms        int            NULL                     COMMENT '耗时',
  status            varchar(16)    NOT NULL                 COMMENT '调用结果 success/failed/timeout',
  error_code        varchar(64)    NULL                     COMMENT '错误码',
  created_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '流水时间',
  updated_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_time (user_id, created_at),
  KEY idx_biz (biz_type, biz_id),
  KEY idx_model_time (model, created_at),
  CONSTRAINT fk_ai_usage_log_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,  -- FK(跨模块) 拆库时改为逻辑引用
  CONSTRAINT chk_ai_usage_log_biz_type CHECK (biz_type IN ('tongue', 'chat', 'report_parse', 'plan_generate')),
  CONSTRAINT chk_ai_usage_log_status CHECK (status IN ('success', 'failed', 'timeout'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'AI 调用流水表';

-- =============================================================
-- 说明
-- =============================================================
-- 1) 本模块无初始化数据：体质字典 CONSTITUTION 的 9 行由 02_health.sql 注入（§7.3）；
--    演示舌象与分析数据由 seed 脚本注入，不进 mysql/init/（§7.3 下方引注）。
-- 2) 后期建表清单（本文件不建）：AI_CONVERSATION / AI_MESSAGE（AI 悬浮窗对话），
--    结构与触发条件见 数据库设计v2.md §9。
