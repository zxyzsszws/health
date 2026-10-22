-- =============================================================
-- 海屋筹 数据库初始化 v1.5：健康档案模块（5 张表）
-- 依据: 数据库设计v1.5.md §3
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user.sql（USER）
-- 与 v2 的差异（完整形态见 mysql/v2/02_health.sql，9 张表）:
--   不建 CONSTITUTION      —— 九种体质名由服务层常量维护（§1.9），name/code 取值固定
--   不建 CARE_PLAN_ITEM    —— 建议条目折叠进 CARE_PLAN.advice_json，且该列升为 NOT NULL 渲染源
--   不建 CARE_PLAN_PRODUCT —— 方案关联商品折叠进 CARE_PLAN.products_json
--   不建 HEALTH_REMINDER   —— 随访提醒整块降级，接口计数返回 0（§0.5）
--   VITAL_SIGN_RECORD      —— device_id 列与索引保留，fk_vital_device 不建（USER_DEVICE 未建表）
-- 约定: 1) 状态机 varchar + CHECK，取值与 §1.8 枚举对齐表逐字一致
--       2) 每表带 created_at / updated_at（§1.4）；本模块无内容型表，不加 deleted_at
--       3) 跨模块引用（file-service / 商品 / 套组 / 舌象分析）只建索引不建物理外键
--       4) 本模块无初始化数据（体质字典 9 行在 v2 的 02_health.sql 里）
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，
-- 00_database.sql 的 SET NAMES 不会带到本文件，必须各自声明，否则中文字面量按 latin1 双重编码
SET NAMES utf8mb4;
USE haiwu_health;

-- -------------------------------------------------------------
-- 3.1 HEALTH_PROFILE 健康档案表（一个用户一份，首次访问自动创建）
-- -------------------------------------------------------------
CREATE TABLE HEALTH_PROFILE (
  id                  bigint        NOT NULL AUTO_INCREMENT COMMENT '档案主键',
  user_id             bigint        NOT NULL COMMENT '所属用户，一个用户一份档案',
  gender              tinyint       NOT NULL DEFAULT 0 COMMENT '0 未知 1 男 2 女，与 USER.gender 同口径，档案可独立修正',
  blood_type          varchar(10)   NULL COMMENT '血型 A/B/AB/O',
  height_cm           decimal(5, 1) NULL COMMENT '身高 cm，档案页展示（前端 profile.height）',
  target_weight_kg    decimal(5, 2) NULL COMMENT '体重目标 kg，趋势线目标位',
  allergy_history     json          NULL COMMENT '过敏史，字符串数组，如 ["花粉","青霉素"]；服务层限单元素 64 字、最多 50 项',
  chronic_disease     json          NULL COMMENT '慢性病史，字符串数组，括注随访状态，如 ["高血压前期（随访中）"]',
  medical_history     json          NULL COMMENT '既往病史，字符串数组，如 ["2019 年阑尾炎手术"]',
  main_constitution   varchar(32)   NULL COMMENT '最近判定的体质名，v1.5 无 CONSTITUTION 表，取值以 §1.9 九体质常量为限',
  main_syndrome       varchar(64)   NULL COMMENT '最近判定的证型倾向，如 气虚质兼痰湿',
  constitution_source varchar(16)   NULL COMMENT '结论来源 tongue/questionnaire/doctor',
  constitution_at     datetime      NULL COMMENT '结论更新时间，前端 profile.updatedAt',
  status              varchar(16)   NOT NULL DEFAULT 'active' COMMENT '档案状态 active/merged/archived',
  created_at          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_id (user_id),
  KEY idx_main_constitution (main_constitution),
  CONSTRAINT chk_profile_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_profile_status CHECK (status IN ('active', 'merged', 'archived'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '健康档案表';

-- 业务约束（§3.2）：首次进入 /health 自动建档，用 uk_user_id + INSERT ... ON DUPLICATE KEY UPDATE 保幂等；
-- v2 在此处另有 fk_profile 之外的一致性校验（main_constitution → CONSTITUTION.name），v1.5 由服务层常量兜底。

-- -------------------------------------------------------------
-- 3.2 VITAL_SIGN_RECORD 体征记录表（value1/value2 双值设计兼容血压）
-- -------------------------------------------------------------
CREATE TABLE VITAL_SIGN_RECORD (
  id                bigint         NOT NULL AUTO_INCREMENT COMMENT '体征记录主键，行数过 5000 万可按 health_profile_id 哈希分片',
  health_profile_id bigint         NOT NULL COMMENT '所属健康档案',
  type              varchar(32)    NOT NULL COMMENT '体征类型 blood_pressure/blood_sugar/weight/sleep/heart_rate',
  value1            decimal(10, 2) NULL COMMENT '主数值：收缩压/血糖/体重/睡眠时长/心率',
  value2            decimal(10, 2) NULL COMMENT '副数值：仅 blood_pressure 使用（舒张压），其余类型必须为 NULL，服务层校验',
  unit              varchar(16)    NOT NULL COMMENT '单位 mmHg/mmol/L/kg/小时/次每分，服务层按 type 校验，不入库字典',
  abnormal_state    varchar(16)    NULL COMMENT '判定结果 normal/watch/high/low，前端 VitalCard.state 直接取此值，阈值来自 SYS_CONFIG',
  source            varchar(16)    NOT NULL DEFAULT 'manual' COMMENT '来源 manual/device/ai/import',
  device_id         bigint         NULL COMMENT '来源设备，source=device 时填；v1.5 无 USER_DEVICE 表，只留列与索引',
  device_name       varchar(64)    NULL COMMENT '设备名快照，如 微衡 BP-320，设备解绑后仍可展示来源',
  source_ref        varchar(64)    NULL COMMENT '外部记录号，设备/导入去重用；同一档案同类型同时刻允许多条',
  ai_suggested      tinyint        NOT NULL DEFAULT 0 COMMENT '是否为 AI 建议补录 0 否 1 是',
  remark            varchar(255)   NULL COMMENT '备注，如 晨起空腹',
  measured_at       datetime       NOT NULL COMMENT '测量时间；delta 与 trend 由查询期计算，不落库',
  created_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_profile_type_time (health_profile_id, type, measured_at),
  KEY idx_measured_at (measured_at),
  KEY idx_profile_state (health_profile_id, abnormal_state),
  KEY idx_source_ref (source_ref),
  KEY idx_device_id (device_id),
  CONSTRAINT fk_vital_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,
  CONSTRAINT chk_vital_type CHECK (type IN ('blood_pressure', 'blood_sugar', 'weight', 'sleep', 'heart_rate')),
  CONSTRAINT chk_vital_source CHECK (source IN ('manual', 'device', 'ai', 'import')),
  CONSTRAINT chk_vital_abnormal CHECK (abnormal_state IN ('normal', 'watch', 'high', 'low')),
  CONSTRAINT chk_vital_ai_suggested CHECK (ai_suggested IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体征记录表';

-- FK(后期): ALTER TABLE VITAL_SIGN_RECORD ADD CONSTRAINT fk_vital_device FOREIGN KEY (device_id) REFERENCES USER_DEVICE (id) ON DELETE SET NULL;   -- v2 建 USER_DEVICE 后放开（mysql/v2/02_health.sql）
-- 业务约束（§3.2）：value1/value2 的双值只为血压服务，跨列条件由服务层校验（不建 CHECK，避免可读性差的跨列约束）。

-- -------------------------------------------------------------
-- 3.3 PHYSICAL_EXAM_REPORT 体检报告表
-- -------------------------------------------------------------
CREATE TABLE PHYSICAL_EXAM_REPORT (
  id                bigint       NOT NULL AUTO_INCREMENT COMMENT '报告主键',
  health_profile_id bigint       NOT NULL COMMENT '所属健康档案',
  report_no         varchar(64)  NULL COMMENT '报告编号，机构原始编号',
  hospital          varchar(128) NULL COMMENT '体检医院/机构',
  report_date       date         NOT NULL COMMENT '报告日期',
  file_id           bigint       NULL COMMENT '原始报告文件 ID，逻辑引用 file-service，不建物理外键',
  summary           text         NULL COMMENT '总体小结',
  conclusion        varchar(500) NULL COMMENT '机构结论原文',
  item_count        int          NOT NULL DEFAULT 0 COMMENT '检查项总数，由 EXAM_ITEM_RESULT 聚合回写，读列表不再 COUNT',
  abnormal_count    int          NOT NULL DEFAULT 0 COMMENT '异常项数，由 EXAM_ITEM_RESULT 聚合回写',
  source            varchar(16)  NOT NULL DEFAULT 'manual' COMMENT '录入方式 manual/ocr/import',
  parse_status      varchar(16)  NOT NULL DEFAULT 'pending' COMMENT '解析状态 pending/parsing/parsed/failed',
  parse_fail_reason varchar(255) NULL COMMENT '解析失败原因',
  parsed_at         datetime     NULL COMMENT '解析完成时间',
  created_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_report_no (report_no),
  KEY idx_profile_report_date (health_profile_id, report_date),
  KEY idx_parse_status (parse_status),
  KEY idx_file_id (file_id),
  CONSTRAINT fk_report_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,
  CONSTRAINT chk_report_item_count CHECK (item_count >= 0),
  CONSTRAINT chk_report_abnormal_count CHECK (abnormal_count >= 0),
  CONSTRAINT chk_report_source CHECK (source IN ('manual', 'ocr', 'import')),
  CONSTRAINT chk_report_parse_status CHECK (parse_status IN ('pending', 'parsing', 'parsed', 'failed'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体检报告表';

-- FK(跨模块): ALTER TABLE PHYSICAL_EXAM_REPORT ADD CONSTRAINT fk_report_file FOREIGN KEY (file_id) REFERENCES haiwu_file.FILE (id) ON DELETE SET NULL; -- file-service 落库后再放开

-- -------------------------------------------------------------
-- 3.4 EXAM_ITEM_RESULT 体检项目结果表（纯子记录，随报告级联删除）
-- -------------------------------------------------------------
CREATE TABLE EXAM_ITEM_RESULT (
  id                     bigint         NOT NULL AUTO_INCREMENT COMMENT '项目结果主键',
  report_id              bigint         NOT NULL COMMENT '所属体检报告',
  health_profile_id      bigint         NOT NULL COMMENT '冗余档案 ID，用于跨报告做同一项目趋势查询',
  item_group             varchar(64)    NULL COMMENT '项目组，如 血常规/血脂四项/肝功能',
  item_name              varchar(128)   NOT NULL COMMENT '项目全称，如 低密度脂蛋白胆固醇 LDL-C',
  short_name             varchar(32)    NOT NULL COMMENT '简称，如 LDL，趋势对比与列名用；同一报告内唯一（服务层校验）',
  item_value             varchar(64)    NOT NULL COMMENT '结果原文，兼容 阴性/+/1.29（v1 的 value 改名避开关键字）',
  numeric_value          decimal(12, 4) NULL COMMENT '结果数值，可解析时写入，用于差值与阈值判定',
  ref_text               varchar(64)    NULL COMMENT '参考范围原文，如 < 3.37、155 - 357',
  ref_low                decimal(12, 4) NULL COMMENT '参考下限',
  ref_high               decimal(12, 4) NULL COMMENT '参考上限',
  abnormal_flag          varchar(16)    NULL COMMENT '异常标记 normal/high/low/critical，critical 为危急值预留',
  unit                   varchar(32)    NULL COMMENT '单位',
  sort_order             int            NOT NULL DEFAULT 0 COMMENT '展示顺序',
  western_interpretation varchar(512)   NULL COMMENT '西医解读，v1 的 255 常超一行',
  tcm_interpretation     varchar(512)   NULL COMMENT '中医解读',
  created_at             datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at             datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_report_sort (report_id, sort_order),
  KEY idx_profile_short_time (health_profile_id, short_name),
  KEY idx_abnormal_flag (abnormal_flag),
  KEY idx_item_group (item_group),
  CONSTRAINT fk_exam_item_report FOREIGN KEY (report_id) REFERENCES PHYSICAL_EXAM_REPORT (id) ON DELETE CASCADE,
  CONSTRAINT fk_exam_item_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,
  CONSTRAINT chk_exam_item_flag CHECK (abnormal_flag IN ('normal', 'high', 'low', 'critical'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体检项目结果表';

-- -------------------------------------------------------------
-- 3.5 CARE_PLAN 调理方案表（保留历史版本，同一档案至多一份 active）
--     v1.5 里 advice_json / products_json 是渲染来源，不是审计留档
-- -------------------------------------------------------------
CREATE TABLE CARE_PLAN (
  id                 bigint       NOT NULL AUTO_INCREMENT COMMENT '方案主键',
  health_profile_id  bigint       NOT NULL COMMENT '所属健康档案',
  title              varchar(128) NOT NULL COMMENT '方案名，如 气虚质秋季调理',
  constitution_type  varchar(32)  NOT NULL COMMENT '体质类型，v1.5 无 CONSTITUTION 表，取值以 §1.9 九体质常量为限',
  syndrome           varchar(64)  NULL COMMENT '证型倾向，前端 carePlan.syndrome',
  source             varchar(16)  NOT NULL DEFAULT 'ai_tongue' COMMENT '生成来源 ai_tongue/manual/doctor/template',
  source_analysis_id bigint       NULL COMMENT '来源舌象分析 ID，逻辑引用 AI 模块 TONGUE_ANALYSIS.id，不建物理外键',
  status             varchar(16)  NOT NULL DEFAULT 'active' COMMENT '方案状态 draft/active/archived',
  valid_from         date         NULL COMMENT '生效日',
  valid_to           date         NULL COMMENT '失效日，过期后由任务转 archived',
  summary            varchar(500) NULL COMMENT '方案摘要',
  advice_json        json         NOT NULL COMMENT '建议条目整块，代 CARE_PLAN_ITEM，结构见 §1.9；v2 拆表后降级为仅审计留档',
  products_json      json         NULL COMMENT '方案关联商品整块，代 CARE_PLAN_PRODUCT，结构见 §1.9（含 productId/skuId/reason/sortOrder；v1.5 无套组故无 kitId）',
  active_uk bigint GENERATED ALWAYS AS (IF(status = 'active', health_profile_id, NULL)) VIRTUAL COMMENT '生成列：active 方案唯一性载体；须 VIRTUAL——基列 health_profile_id 带 ON DELETE CASCADE',
  created_at         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_active_per_profile (active_uk),
  KEY idx_profile_constitution (health_profile_id, constitution_type),
  KEY idx_profile_status (health_profile_id, status),
  KEY idx_source_analysis (source_analysis_id),
  CONSTRAINT fk_care_plan_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,
  CONSTRAINT chk_care_plan_source CHECK (source IN ('ai_tongue', 'manual', 'doctor', 'template')),
  CONSTRAINT chk_care_plan_status CHECK (status IN ('draft', 'active', 'archived'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '调理方案表';

-- FK(跨模块): ALTER TABLE CARE_PLAN ADD CONSTRAINT fk_care_plan_analysis FOREIGN KEY (source_analysis_id) REFERENCES TONGUE_ANALYSIS (id) ON DELETE SET NULL; -- AI 模块 03_ai.sql 同库时可放开
-- 业务约束（§3.2）：advice_json 写入时服务层校验 groupCode ∈ diet/exercise/acupoint/routine/other、条目总数 ≤ 40；
-- products_json 里的 productId/skuId 是商城模块逻辑引用，商品下架只在接口层标记，不改写本列。
