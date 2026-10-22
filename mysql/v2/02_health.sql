-- =============================================================
-- 海屋筹 数据库初始化：健康档案模块（9 张表）
-- 依据: 数据库设计v2.md §3
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user.sql（USER、USER_DEVICE）
-- 约定: 1) 状态机 varchar + CHECK，取值与 §1.8 枚举对齐表逐字一致
--       2) 每表带 created_at / updated_at（§1.4）；本模块无内容型表，不加 deleted_at
--       3) 跨模块引用（file-service / 商品 / 套组 / 舌象分析）只建索引不建物理外键，
--          列注释标 逻辑引用，放开语句以 -- FK(跨模块) 注释保留
--       4) 表顺序 CONSTITUTION → HEALTH_PROFILE → VITAL_SIGN_RECORD →
--          PHYSICAL_EXAM_REPORT → EXAM_ITEM_RESULT → CARE_PLAN → CARE_PLAN_ITEM →
--          CARE_PLAN_PRODUCT → HEALTH_REMINDER，满足外键依赖
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，必须各自声明字符集
SET NAMES utf8mb4;
USE haiwu_health;

-- -------------------------------------------------------------
-- 3.1 CONSTITUTION 九种体质字典（全库体质字符串的唯一权威）
-- -------------------------------------------------------------
CREATE TABLE CONSTITUTION (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '体质主键',
  code         varchar(32)  NOT NULL COMMENT '体质编码，拼音稳定可读，如 PINGHE/QIXU/TANSHI',
  name         varchar(32)  NOT NULL COMMENT '体质名称 平和质/气虚质/阳虚质/阴虚质/痰湿质/湿热质/血瘀质/气郁质/特禀质',
  is_balanced  tinyint      NOT NULL DEFAULT 0 COMMENT '是否平和质 0 否 1 是，判定逻辑要用',
  feature_desc varchar(500) NULL COMMENT '体质特征描述',
  direction    varchar(255) NULL COMMENT '调理总则，如 补气健脾',
  sort_order   int          NOT NULL DEFAULT 0 COMMENT '雷达图顶点固定顺序，前端不再自行排序',
  status       tinyint      NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_code (code),
  UNIQUE KEY uk_name (name),
  KEY idx_sort_order (sort_order),
  CONSTRAINT chk_constitution_balanced CHECK (is_balanced IN (0, 1)),
  CONSTRAINT chk_constitution_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '九种体质字典';

-- -------------------------------------------------------------
-- 3.2 HEALTH_PROFILE 健康档案表（一个用户一份，首次访问自动创建）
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
  main_constitution   varchar(32)   NULL COMMENT '最近判定的体质名，逻辑引用 CONSTITUTION.name，不建物理外键',
  main_syndrome       varchar(64)   NULL COMMENT '最近判定的证型倾向，如 气虚质兼痰湿',
  constitution_source varchar(16)   NULL COMMENT '结论来源 tongue/questionnaire/doctor',
  constitution_at     datetime      NULL COMMENT '结论更新时间，前端 profile.updatedAt',
  status              varchar(16)   NOT NULL DEFAULT 'active' COMMENT '档案状态 active/merged/archived',
  created_at          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_id (user_id),
  KEY idx_main_constitution (main_constitution),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_profile_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_profile_status CHECK (status IN ('active', 'merged', 'archived'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '健康档案表';

-- -------------------------------------------------------------
-- 3.3 VITAL_SIGN_RECORD 体征记录表（value1/value2 双值设计兼容血压）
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
  device_id         bigint         NULL COMMENT '来源设备，source=device 时填',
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
  CONSTRAINT fk_vital_device FOREIGN KEY (device_id) REFERENCES USER_DEVICE (id) ON DELETE SET NULL,
  CONSTRAINT chk_vital_type CHECK (type IN ('blood_pressure', 'blood_sugar', 'weight', 'sleep', 'heart_rate')),
  CONSTRAINT chk_vital_source CHECK (source IN ('manual', 'device', 'ai', 'import')),
  CONSTRAINT chk_vital_abnormal CHECK (abnormal_state IN ('normal', 'watch', 'high', 'low')),
  CONSTRAINT chk_vital_ai_suggested CHECK (ai_suggested IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体征记录表';

-- -------------------------------------------------------------
-- 3.4 PHYSICAL_EXAM_REPORT 体检报告表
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
-- 3.5 EXAM_ITEM_RESULT 体检项目结果表（纯子记录，随报告级联删除）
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
-- 3.6 CARE_PLAN 调理方案表（保留历史版本，同一档案至多一份 active）
-- -------------------------------------------------------------
CREATE TABLE CARE_PLAN (
  id                 bigint       NOT NULL AUTO_INCREMENT COMMENT '方案主键',
  health_profile_id  bigint       NOT NULL COMMENT '所属健康档案',
  title              varchar(128) NOT NULL COMMENT '方案名，如 气虚质秋季调理',
  constitution_type  varchar(32)  NOT NULL COMMENT '体质类型，逻辑引用 CONSTITUTION.name，不建物理外键',
  syndrome           varchar(64)  NULL COMMENT '证型倾向，前端 carePlan.syndrome',
  source             varchar(16)  NOT NULL DEFAULT 'ai_tongue' COMMENT '生成来源 ai_tongue/manual/doctor/template',
  source_analysis_id bigint       NULL COMMENT '来源舌象分析 ID，逻辑引用 AI 模块 TONGUE_ANALYSIS.id，不建物理外键',
  status             varchar(16)  NOT NULL DEFAULT 'active' COMMENT '方案状态 draft/active/archived',
  valid_from         date         NULL COMMENT '生效日',
  valid_to           date         NULL COMMENT '失效日，过期后由任务转 archived',
  summary            varchar(500) NULL COMMENT '方案摘要',
  advice_json        json         NULL COMMENT '引擎原始输出整块留档，仅供审计；前端渲染读 CARE_PLAN_ITEM',
  active_uk bigint GENERATED ALWAYS AS (IF(status = 'active', health_profile_id, NULL)) STORED COMMENT '生成列：active 方案唯一性载体',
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

-- -------------------------------------------------------------
-- 3.7 CARE_PLAN_ITEM 调理建议条目表（单方案条目总数上限 40，服务层校验）
-- -------------------------------------------------------------
CREATE TABLE CARE_PLAN_ITEM (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '建议条目主键',
  plan_id     bigint       NOT NULL COMMENT '所属调理方案',
  group_code  varchar(32)  NOT NULL COMMENT '分组编码 diet/exercise/acupoint/routine/other',
  group_title varchar(32)  NOT NULL COMMENT '分组显示名 饮食/运动/穴位/作息，与 group_code 在同一方案内保持一致',
  icon        varchar(32)  NOT NULL COMMENT '图标名，前端图标库键 bowl-food/person-simple-walk/target/moon',
  content     varchar(255) NOT NULL COMMENT '建议正文',
  evidence    varchar(255) NULL COMMENT '依据说明，如 舌淡胖、边有齿痕',
  sort_order  int          NOT NULL DEFAULT 0 COMMENT '组内排序',
  created_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_plan_group_sort (plan_id, group_code, sort_order),
  CONSTRAINT fk_plan_item_plan FOREIGN KEY (plan_id) REFERENCES CARE_PLAN (id) ON DELETE CASCADE,
  CONSTRAINT chk_plan_item_group CHECK (group_code IN ('diet', 'exercise', 'acupoint', 'routine', 'other'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '调理建议条目表';

-- -------------------------------------------------------------
-- 3.8 CARE_PLAN_PRODUCT 方案关联商品表（商品下架只标记，保留行）
-- -------------------------------------------------------------
CREATE TABLE CARE_PLAN_PRODUCT (
  id          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  plan_id     bigint       NOT NULL COMMENT '所属调理方案',
  kit_id      bigint       NULL COMMENT '所属体质套组 ID，逻辑引用商城模块 CONSTITUTION_KIT.id，一键加购按此成组',
  product_id  bigint       NOT NULL COMMENT '商品 ID，逻辑引用商城模块 PRODUCT.id（跨模块不建物理外键，见 §1.6）',
  sku_id      bigint       NULL COMMENT '推荐规格 ID，逻辑引用 PRODUCT_SKU.id；前端硬编码 sku 落库后改查本表',
  reason      varchar(255) NULL COMMENT '推荐理由，前端 为什么推荐这个 文案',
  add_to_cart tinyint      NOT NULL DEFAULT 0 COMMENT '是否可一键加购整套 0 否 1 是',
  sort_order  int          NOT NULL DEFAULT 0 COMMENT '排序',
  created_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_plan_sort (plan_id, sort_order),
  KEY idx_product (product_id),
  KEY idx_sku_id (sku_id),
  KEY idx_kit_id (kit_id),
  CONSTRAINT fk_plan_product_plan FOREIGN KEY (plan_id) REFERENCES CARE_PLAN (id) ON DELETE CASCADE,
  CONSTRAINT chk_plan_product_add_cart CHECK (add_to_cart IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '方案关联商品表';

-- FK(跨模块): ALTER TABLE CARE_PLAN_PRODUCT ADD CONSTRAINT fk_plan_product_prod FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE; -- 05_shop.sql 同库时可放开
-- FK(跨模块): ALTER TABLE CARE_PLAN_PRODUCT ADD CONSTRAINT fk_plan_product_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE SET NULL; -- 05_shop.sql 同库时可放开
-- FK(跨模块): ALTER TABLE CARE_PLAN_PRODUCT ADD CONSTRAINT fk_plan_product_kit FOREIGN KEY (kit_id) REFERENCES CONSTITUTION_KIT (id) ON DELETE SET NULL; -- 05_shop.sql 同库时可放开

-- -------------------------------------------------------------
-- 3.9 HEALTH_REMINDER 随访提醒表（完成时同步 USER_NOTIFICATION）
-- -------------------------------------------------------------
CREATE TABLE HEALTH_REMINDER (
  id                bigint       NOT NULL AUTO_INCREMENT COMMENT '提醒主键',
  health_profile_id bigint       NOT NULL COMMENT '所属健康档案',
  reminder_type     varchar(16)  NOT NULL COMMENT '提醒类型 recheck/measure/medication/plan/tongue',
  content           varchar(255) NOT NULL COMMENT '提醒文案，直接用于前端随访卡片',
  remind_date       date         NOT NULL COMMENT '提醒日期',
  status            varchar(16)  NOT NULL DEFAULT 'pending' COMMENT '状态 pending/done/skipped/cancelled',
  ref_type          varchar(32)  NULL COMMENT '关联业务类型 report/plan/analysis',
  ref_id            bigint       NULL COMMENT '关联业务 ID，随 ref_type 指向不同表，逻辑引用不建物理外键',
  done_at           datetime     NULL COMMENT '用户勾选完成时间',
  created_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_profile_status_date (health_profile_id, status, remind_date),
  KEY idx_ref (ref_type, ref_id),
  CONSTRAINT fk_reminder_profile FOREIGN KEY (health_profile_id) REFERENCES HEALTH_PROFILE (id) ON DELETE CASCADE,
  CONSTRAINT chk_reminder_type CHECK (reminder_type IN ('recheck', 'measure', 'medication', 'plan', 'tongue')),
  CONSTRAINT chk_reminder_status CHECK (status IN ('pending', 'done', 'skipped', 'cancelled'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '随访提醒表';

-- FK(跨模块): ALTER TABLE HEALTH_REMINDER ADD CONSTRAINT fk_reminder_plan FOREIGN KEY (ref_id) REFERENCES CARE_PLAN (id) ON DELETE CASCADE; -- 仅 ref_type=plan 时成立，多态引用默认不放开

-- =============================================================
-- 初始化数据
-- =============================================================

-- 九种体质（§3.1，名称取自前端 api/community.ts:108-118 constitutionTags；
-- sort_order 按 §3.1 给定的雷达图顶点顺序 气虚质、痰湿质、阳虚质、平和质、湿热质、
-- 气郁质、阴虚质、血瘀质、特禀质；is_balanced 仅平和质为 1）
INSERT INTO CONSTITUTION (code, name, is_balanced, feature_desc, direction, sort_order) VALUES
  ('QIXU', '气虚质', 0, '元气不足，以疲乏气短、懒言声低、自汗易倦、头晕目眩为主要特征；舌淡红、舌边齿痕、脉虚无力，易感冒且感冒后恢复慢。', '补气健脾，宜山药、黄芪、大枣等甘补之品，配柔和舒缓运动，忌过度耗气劳倦', 1),
  ('TANSHI', '痰湿质', 0, '痰湿凝聚，以形体肥胖、腹部松软黏滞、面垢油光、胸闷痰多、身体困重为主要特征；舌体胖大、苔白腻、脉滑，午后犯困明显。', '健脾利湿、化痰泄浊，饮食清淡少甜腻，配快走等有氧运动微汗为度', 2),
  ('YANGXU', '阳虚质', 0, '阳气不足，以畏寒怕冷、手足不温、喜热饮、精神不振为主要特征；舌淡胖嫩、苔白润、脉沉迟，耐夏不耐冬，易受寒湿侵袭。', '温补阳气、散寒助阳，宜姜、羊肉、艾叶灸关元命门，忌生冷寒凉', 3),
  ('PINGHE', '平和质', 1, '阴阳气血调和，体态适中、面色红润、精力充沛、睡眠良好、二便正常；舌淡红、苔薄白、脉和缓有力，适应环境与抗压能力强。', '平衡调养、因时制宜，饮食有节起居有常，维持现有状态不偏补偏泻', 4),
  ('SHIRE', '湿热质', 0, '湿热内蕴，以面垢油光、口苦口干、身重困倦、大便黏滞不爽、小便短黄为主要特征；舌质偏红、苔黄腻、脉滑数，易生痤疮粉刺。', '清热利湿、通利三焦，宜赤小豆、薏苡仁、冬瓜，忌辛辣炙煿与酒', 5),
  ('QIYU', '气郁质', 0, '气机郁滞，以情绪低落敏感、忧虑紧张、胸胁胀满、善太息、咽中如有物阻为主要特征；舌淡红、苔薄白、脉弦，多思虑、易失眠。', '疏肝行气、解郁安神，宜玫瑰花、陈皮代茶饮，配群体运动与社交疏导', 6),
  ('YINXU', '阴虚质', 0, '阴液亏少，以口燥咽干、手足心热、潮热盗汗、形体消瘦、目干涩为主要特征；舌红少苔或少津、脉细数，耐冬不耐夏，易心烦不寐。', '滋阴清热、补养肺肾，宜银耳、百合、梨等甘润，忌辛辣燥热与熬夜耗阴', 7),
  ('XUEYU', '血瘀质', 0, '血行不畅，以肤色晦暗、面部色斑、口唇色暗、痛有定处拒按、健忘为主要特征；舌质紫暗或有瘀点瘀斑、舌下络脉青紫、脉涩。', '活血化瘀、行气通络，宜山楂、醋、玫瑰，配规律运动，忌寒凝久坐', 8),
  ('TEBING', '特禀质', 0, '先天失常、禀赋不耐，以过敏反应为主要特征，易鼻塞喷嚏、哮喘、皮肤瘙痒荨麻疹、药物食物过敏；适应环境能力差，多为过敏体质或遗传病背景。', '益气固表、滋阴凉血，重在查明并规避过敏原，居室忌花草虫毛，勿妄投补药', 9);
