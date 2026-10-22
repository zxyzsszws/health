-- =============================================================
-- 海屋筹 数据库初始化：商城模块（29 张表）
-- 依据: 数据库设计v2.md §6
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user（USER/ADDRESS/SYS_CONFIG）、02_health（CONSTITUTION）、04_community（TAG/TARGET_TAG）
--       本文件是全库最后一个脚本，可以引用前面所有模块的表
-- 约定: 1) 金额 decimal(12,2)；状态机 varchar + CHECK，取值与 §1.8 / §6 的字符串完全一致
--       2) 每表带 created_at / updated_at；内容型表（PRODUCT、PRODUCT_REVIEW）额外带 deleted_at 软删除
--       3) 表名不使用 MySQL 保留字；不加反引号，字段/表名如需转义由工具统一处理
--       4) `*_file_id` / `file_id` 全部逻辑引用 file-service，永不建物理外键（§1.3）
--       5) 跨模块引用列只建索引不建物理外键，可放开的语句以 "-- FK(跨模块)" 注释保留，拆库时删除（§1.6 / §7.1）
--       6) 商品、SKU、订单、帖子等演示业务数据不在本文件插入，见文末说明（§7.3）
--       7) 与文档的有意偏离（均在对应表下方注明）：CONSTITUTION_MATCH / CONSTITUTION_KIT 的体质外键
--          用 RESTRICT（§6.6 表格写 CASCADE）；INVOICE.order_id 用 RESTRICT（§6.20 写 CASCADE）；
--          ORDER_ITEM.quantity、AFTER_SALE.quantity、DELIVERY_OPTION.option_code 补了文档未列的 CHECK。
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，必须各自声明字符集
SET NAMES utf8mb4;
USE haiwu_health;

-- =============================================================
-- 一、商品与店铺（§6.1 - §6.10）
-- 建表顺序满足模块内外键依赖：分类 → 店铺 → 商品 → 库存流水 / 图集 / 规格三件套
--   → 体质选品与调理套组 → 运营位 → 促销 → 评价
-- =============================================================

-- -------------------------------------------------------------
-- 6.1 PRODUCT_CATEGORY 商品分类表（v1 用字符串分类，v2 提升为两级树）
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_CATEGORY (
  id             bigint       NOT NULL AUTO_INCREMENT COMMENT '分类主键',
  parent_id      bigint       NULL COMMENT '上级分类 ID，顶级为 NULL（自关联）',
  name           varchar(64)  NOT NULL COMMENT '分类名，如 养生茶饮 / 陈皮普洱',
  icon           varchar(32)  NULL COMMENT '图标名，前端 CategoryNode.icon（api/shop.ts:48-119）',
  level          tinyint      NOT NULL DEFAULT 1 COMMENT '层级 1 一级 2 二级，前端为两级，预留 3',
  is_hot         tinyint      NOT NULL DEFAULT 0 COMMENT '是否热门叶子，前端 children[].hot',
  sort_order     int          NOT NULL DEFAULT 0 COMMENT '同级排序',
  product_count  int          NOT NULL DEFAULT 0 COMMENT '在售商品数，列表页展示，由商品上下架维护',
  status         varchar(16)  NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_parent_name (parent_id, name),
  KEY idx_parent_sort (parent_id, sort_order),
  KEY idx_status (status),
  CONSTRAINT fk_product_category_parent FOREIGN KEY (parent_id) REFERENCES PRODUCT_CATEGORY (id) ON DELETE CASCADE,
  CONSTRAINT chk_product_category_level CHECK (level IN (1, 2, 3)),
  CONSTRAINT chk_product_category_hot CHECK (is_hot IN (0, 1)),
  CONSTRAINT chk_product_category_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品分类表';

-- 说明：MySQL 唯一索引把 NULL 视为互不相等，顶级分类（parent_id IS NULL）同名不被本索引拦住，
--       顶级唯一性由服务层校验；删除策略：删一级分类级联删二级分类，但分类下有商品时被
--       PRODUCT.category_id 的 RESTRICT 挡住，需先迁移商品。
-- 业务约束（§6.1）：前端 6 个一级分组名带"·"（如 `养生茶饮 · 滋补膏粉`）是导航标题，
--       不等于分类名；导航分组由 HOME_FLOOR / HOME_QUICK_ENTRY 承载，避免分类树被导航文案污染。

-- -------------------------------------------------------------
-- 6.2 SHOP 店铺表（v1 无，对应前端 BrandShop，api/shop.ts:606-653）
-- -------------------------------------------------------------
CREATE TABLE SHOP (
  id                  bigint         NOT NULL AUTO_INCREMENT COMMENT '店铺主键',
  shop_no             varchar(32)    NOT NULL COMMENT '店铺编号，对外可读，前端 shopId（sku- 前缀的是 SKU 编码，不是店铺）',
  shop_name           varchar(64)    NOT NULL COMMENT '店铺主体名，前端 name',
  display_name        varchar(64)    NULL COMMENT '展示名，与主体名可不同，前端 display',
  shop_type           varchar(16)    NOT NULL DEFAULT 'self' COMMENT 'self 平台自营/origin 产地直供/direct 品牌直营/distributor 严选分销（前端 tag 四值）',
  brand_name          varchar(64)    NULL COMMENT '品牌名，本期不单独建 BRAND 表，品牌维度只用于展示与筛选',
  tagline             varchar(128)   NULL COMMENT '一句话简介，前端 tagline',
  place               varchar(64)    NULL COMMENT '所在地，如 浙江杭州',
  since_year          smallint       NULL COMMENT '起始年份，前端 since',
  main_image_file_id  bigint         NULL COMMENT '店铺头图文件 ID，逻辑引用 file-service',
  follower_count      int            NOT NULL DEFAULT 0 COMMENT '关注数，由 USER_FOLLOW 表 target_type = shop 的行维护',
  positive_rate       decimal(5, 2)  NOT NULL DEFAULT 100.00 COMMENT '好评率 0~100，两位小数',
  ship_hours          int            NOT NULL DEFAULT 24 COMMENT '承诺发货时效（小时）',
  qualifications      json           NULL COMMENT '资质数组 [{"label":"营业执照","value":"9133..."}]，整块展示不查询',
  notices             json           NULL COMMENT '公告数组 ["顺丰冷链","7 天无理由"]',
  status              varchar(16)    NOT NULL DEFAULT 'open' COMMENT 'open/closed/banned',
  created_at          datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at          datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_shop_no (shop_no),
  KEY idx_type_status (shop_type, status),
  CONSTRAINT chk_shop_type CHECK (shop_type IN ('self', 'origin', 'direct', 'distributor')),
  CONSTRAINT chk_shop_status CHECK (status IN ('open', 'closed', 'banned'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '店铺表';

-- 业务约束（§6.2）：qualifications/notices 明确不建关联表，只整块读写、从不按条件查（§1.3 JSON 取舍）。
-- 本期只有一个自营主体，多店铺上线后 PRODUCT.shop_id 已就位。

-- -------------------------------------------------------------
-- 6.3 PRODUCT 商品表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT (
  id                  bigint         NOT NULL AUTO_INCREMENT COMMENT '商品主键',
  shop_id             bigint         NOT NULL COMMENT '所属店铺',
  brand_name          varchar(64)    NULL COMMENT '品牌名快照，前端 Product.brand',
  category_id         bigint         NOT NULL COMMENT '分类 ID（替代 v1 字符串 category）',
  name                varchar(128)   NOT NULL COMMENT '商品名',
  subtitle            varchar(255)   NULL COMMENT '副标题，前端 Product.subtitle（v1 无）',
  description         text           NULL COMMENT '商品详情正文（沿用 v1）',
  price               decimal(12, 2) NOT NULL COMMENT '在售价 = 最低 SKU 价，冗余用于列表与排序',
  list_price          decimal(12, 2) NULL COMMENT '划线价，前端 listPrice，"省 ¥N" 由此派生',
  stock               int            NOT NULL DEFAULT 0 COMMENT '总库存 = SUM(SKU stock)，由库存流水维护',
  sold_count          int            NOT NULL DEFAULT 0 COMMENT '已售，前端 sold',
  rating              decimal(3, 2)  NULL COMMENT '评分均值（非整数），前端 rating',
  review_count        int            NOT NULL DEFAULT 0 COMMENT '评价数，落库后由真实评价回写（前端造数 sold*0.12 作废）',
  positive_rate       decimal(5, 2)  NULL COMMENT '好评率 0~100，前端 positiveRate',
  main_image_file_id  bigint         NULL COMMENT '主图文件 ID，逻辑引用 file-service（v1 cover_file_id 改名，与 PRODUCT_IMAGE 中 image_type = main 的行同步）',
  image_alt           varchar(255)   NULL COMMENT '主图 alt 文案，前端 imageAlt 无障碍要求',
  free_shipping       tinyint        NOT NULL DEFAULT 0 COMMENT '是否单品包邮 0 否 1 是（"满 199 包邮"之外的标记）',
  shipping_origin     varchar(128)   NULL COMMENT '发货地（ProductDetail.vue:373）',
  ship_hours          int            NOT NULL DEFAULT 24 COMMENT '承诺发货时效（小时）',
  attributes          json           NULL COMMENT '规格参数 [{"label":"净含量","value":"250g"}]',
  services            json           NULL COMMENT '服务承诺 [{"icon":"truck","title":"顺丰包邮","line":"48 小时内送达"}]',
  highlights          json           NULL COMMENT '卖点区块，前端 highlights[{title,body}]',
  detail_blocks       json           NULL COMMENT '图文详情区块，前端 sections[{title,paras[]}]；正文超 64KB 时改存 file-service',
  status              varchar(16)    NOT NULL DEFAULT 'draft' COMMENT 'draft/on_sale/off_sale，下架详情页返回 404 语义文案',
  sort_weight         int            NOT NULL DEFAULT 0 COMMENT '运营权重',
  created_at          datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at          datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at          datetime       NULL COMMENT '软删除时间（内容型表，§1.4）',
  PRIMARY KEY (id),
  KEY idx_category_status_weight (category_id, status, sort_weight),
  KEY idx_shop_status (shop_id, status),
  KEY idx_price (price),
  KEY idx_sold (sold_count),
  KEY idx_rating (rating),
  KEY idx_brand (brand_name),
  CONSTRAINT fk_product_shop FOREIGN KEY (shop_id) REFERENCES SHOP (id) ON DELETE RESTRICT,
  CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES PRODUCT_CATEGORY (id) ON DELETE RESTRICT,
  CONSTRAINT chk_product_stock CHECK (stock >= 0),
  CONSTRAINT chk_product_free_shipping CHECK (free_shipping IN (0, 1)),
  CONSTRAINT chk_product_status CHECK (status IN ('draft', 'on_sale', 'off_sale'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品表';

-- 业务约束（§6.3）：price/stock 是 SKU 聚合的冗余列，写入只能通过库存与价格服务，禁止直接 UPDATE（§6.3.1）。
-- 前端瀑布流卡片的 tall 是布局提示，由 PRODUCT_IMAGE.width/height 派生，不入库。
-- 商品标签走通用 TAG/TARGET_TAG（§5.4，tag_type='product'、target_type='product'），本文件不建标签表。

-- -------------------------------------------------------------
-- 6.3.1 PRODUCT_STOCK_LOG 库存变更流水表（P2，只追加）
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_STOCK_LOG (
  id            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id    bigint       NOT NULL COMMENT '商品 ID，逻辑引用 PRODUCT(id)（流水不随商品删除丢失，§6.3.1 不建外键）',
  sku_id        bigint       NULL COMMENT 'SKU ID，逻辑引用 PRODUCT_SKU(id)，商品级变更为 NULL',
  change_qty    int          NOT NULL COMMENT '变更数量，正增负减',
  before_stock  int          NOT NULL COMMENT '变更前库存',
  after_stock   int          NOT NULL COMMENT '变更后库存',
  change_type   varchar(32)  NOT NULL COMMENT 'order_lock/order_deduct/order_release/after_sale_return/manual_in/manual_adjust/init',
  ref_type      varchar(32)  NULL COMMENT '关联业务类型 order/after_sale/manual',
  ref_id        bigint       NULL COMMENT '关联业务 ID，纯人工调整可为 NULL',
  operator_id   bigint       NULL COMMENT '操作人，逻辑引用 USER(id)（后台账号）',
  remark        varchar(255) NULL COMMENT '备注',
  created_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '流水时间',
  updated_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_product_time (product_id, created_at),
  KEY idx_sku_time (sku_id, created_at),
  KEY idx_ref (ref_type, ref_id),
  CONSTRAINT chk_stock_log_change_type CHECK (change_type IN ('order_lock', 'order_deduct', 'order_release', 'after_sale_return', 'manual_in', 'manual_adjust', 'init'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '库存变更流水表';

-- 业务约束（§6.3.1）：只追加、不软删只归档；扣减必须在 stock >= change_qty 前提下用
--   UPDATE ... WHERE id = ? AND stock >= ? 乐观扣减并同事务写流水；
--   order_lock / order_release 支撑待支付超时释放（SYS_CONFIG.order_hold_minutes）。

-- -------------------------------------------------------------
-- 6.4 PRODUCT_IMAGE 商品图集表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_IMAGE (
  id          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id  bigint        NOT NULL COMMENT '所属商品',
  file_id     bigint        NOT NULL COMMENT '图片文件 ID，逻辑引用 file-service',
  image_type  varchar(16)   NOT NULL COMMENT 'main/gallery/detail/sku/review_example',
  width       int           NULL COMMENT '图片宽度 px，前端瀑布流 tall 布局提示由此派生',
  height      int           NULL COMMENT '图片高度 px',
  alt_text    varchar(255)  NULL COMMENT 'alt 文案，前端 gallery[{src,alt}]',
  sku_id      bigint        NULL COMMENT 'image_type = sku 时对应的规格图，逻辑引用 PRODUCT_SKU(id)',
  sort_order  int           NOT NULL DEFAULT 0 COMMENT '同类型内排序',
  main_uk     bigint GENERATED ALWAYS AS (IF(image_type = 'main', product_id, NULL)) STORED COMMENT '生成列：主图唯一性载体（同 ADDRESS.default_uk 做法）',
  created_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_main_per_product (main_uk),
  KEY idx_product_type_sort (product_id, image_type, sort_order),
  KEY idx_sku_id (sku_id),
  CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE,
  CONSTRAINT chk_product_image_type CHECK (image_type IN ('main', 'gallery', 'detail', 'sku', 'review_example'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品图集表';

-- 业务约束（§6.4）：main 有且仅有一张（uk_main_per_product 兜底，与 PRODUCT.main_image_file_id 同步）；
--   gallery 上限 12；前端 gallery 与详情区块图分别取 gallery/detail。
-- FK(跨模块): ALTER TABLE PRODUCT_IMAGE
--   ADD CONSTRAINT fk_product_image_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE CASCADE;

-- -------------------------------------------------------------
-- 6.5 PRODUCT_SPEC_GROUP 规格组表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_SPEC_GROUP (
  id          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id  bigint        NOT NULL COMMENT '所属商品',
  name        varchar(32)   NOT NULL COMMENT '规格组名：规格/烘焙度/等级/配方/破壁率/版本/配件（api/shop.ts:443-550）',
  hint        varchar(255)  NULL COMMENT '选择提示，前端 SkuGroup.hint',
  required    tinyint       NOT NULL DEFAULT 1 COMMENT '是否必选组 0 否 1 是',
  sort_order  int           NOT NULL DEFAULT 0 COMMENT '组内顺序，决定 SKU.spec_value_ids 排列顺序',
  created_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_product_sort (product_id, sort_order),
  CONSTRAINT fk_spec_group_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE,
  CONSTRAINT chk_spec_group_required CHECK (required IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品规格组表';

-- -------------------------------------------------------------
-- 6.5 PRODUCT_SPEC_VALUE 规格值表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_SPEC_VALUE (
  id              bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  spec_group_id   bigint         NOT NULL COMMENT '所属规格组',
  name            varchar(64)    NOT NULL COMMENT '规格值名，如 礼盒 250g × 2',
  price_delta     decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '相对商品基准价的加价，可为负，前端 SkuValue.priceDelta',
  stock           int            NULL COMMENT '该维度可用量参考，真实可售卖以 SKU 为准',
  image_file_id   bigint         NULL COMMENT '规格值图片文件 ID，逻辑引用 file-service',
  sort_order      int            NOT NULL DEFAULT 0 COMMENT '组内排序',
  status          varchar(16)    NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_group_name (spec_group_id, name),
  KEY idx_group_sort (spec_group_id, sort_order),
  CONSTRAINT fk_spec_value_group FOREIGN KEY (spec_group_id) REFERENCES PRODUCT_SPEC_GROUP (id) ON DELETE CASCADE,
  CONSTRAINT chk_spec_value_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品规格值表';

-- -------------------------------------------------------------
-- 6.5 PRODUCT_SKU 商品 SKU 表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_SKU (
  id              bigint         NOT NULL AUTO_INCREMENT COMMENT 'SKU 主键',
  product_id      bigint         NOT NULL COMMENT '所属商品',
  sku_code        varchar(64)    NOT NULL COMMENT 'SKU 编码，前端已用 sku-chenpu 这类可读码，落库保留业务可读前缀',
  sku_name        varchar(128)   NULL COMMENT 'SKU 名称',
  spec_text       varchar(255)   NOT NULL COMMENT '规格组合可读文本，用 ` · ` 连接（前端 CartLine.specs、OrderItem.specs）',
  spec_value_ids  json           NOT NULL COMMENT '规格值 ID 数组，如 [11,23,31]，顺序与 PRODUCT_SPEC_GROUP.sort_order 一致',
  spec_combo_key  varchar(255)   NOT NULL COMMENT '规格值 ID 升序排序后的组合串（如 11-23-31），JSON 列无法建唯一索引，本列用于数据库级组合唯一性兜底（§6.5）',
  price           decimal(12, 2) NOT NULL COMMENT '实际售价 = 商品基准价 + 各 price_delta 之和，冗余存最终值',
  market_price    decimal(12, 2) NULL COMMENT '该规格划线价',
  stock           int            NOT NULL DEFAULT 0 COMMENT '可售库存',
  sales           int            NOT NULL DEFAULT 0 COMMENT '已售',
  weight_gram     int            NULL COMMENT '重量（克），运费计算用',
  barcode         varchar(64)    NULL COMMENT '条码',
  status          varchar(16)    NOT NULL DEFAULT 'on_sale' COMMENT 'on_sale/off_sale',
  created_at      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_sku_code (sku_code),
  UNIQUE KEY uk_product_combo (product_id, spec_combo_key),
  KEY idx_product_status (product_id, status),
  KEY idx_price (price),
  CONSTRAINT fk_sku_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE,
  CONSTRAINT chk_sku_stock CHECK (stock >= 0),
  CONSTRAINT chk_sku_status CHECK (status IN ('on_sale', 'off_sale'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品 SKU 表';

-- 业务约束（§6.5）：一个商品的 SKU 是其启用规格值的笛卡尔子集；组合唯一性由服务层校验，
--   uk_product_combo 做数据库级兜底。前端"规格切换 → 单价变化 → 库存/缺货态"三处联动全部由 SKU 行提供：
--   unitPrice = SKU.price，delta = SKU.price - PRODUCT.price，saving = list_price - price。
--   商品无规格时也必须有一条 spec_text='默认规格' 的 SKU（数据一致性优先于"看起来多余"）。

-- -------------------------------------------------------------
-- 6.6 CONSTITUTION_MATCH 按体质选品表（首页横向轨道 + 商详 matching）
-- -------------------------------------------------------------
CREATE TABLE CONSTITUTION_MATCH (
  id                 bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  constitution_code  varchar(32)   NOT NULL COMMENT '体质编码，引用 02_health 的 CONSTITUTION(code)（§7.1：单库脚本按顺序建物理外键，拆库时改为逻辑引用）',
  product_id         bigint        NOT NULL COMMENT '商品 ID，逻辑引用 PRODUCT(id)（跨表引用只建索引，商品下架保留配置行）',
  score              decimal(5, 2) NOT NULL COMMENT '匹配度 0~100，前端 matching.score（v1 无，前端硬编码）',
  match_line         varchar(255)  NOT NULL COMMENT '匹配理由文案，如 理气化痰，适合苔腻人群',
  source             varchar(16)   NOT NULL DEFAULT 'manual' COMMENT 'algorithm 算法产出/manual 运营配置',
  status             varchar(16)   NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_constitution_product (constitution_code, product_id),
  KEY idx_constitution_score (constitution_code, score),
  KEY idx_product (product_id),
  CONSTRAINT fk_constitution_match_constitution FOREIGN KEY (constitution_code) REFERENCES CONSTITUTION (code) ON DELETE RESTRICT,
  CONSTRAINT chk_constitution_match_score CHECK (score BETWEEN 0 AND 100),
  CONSTRAINT chk_constitution_match_source CHECK (source IN ('algorithm', 'manual')),
  CONSTRAINT chk_constitution_match_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '按体质选品表';

-- 注：§6.6 表格把 constitution_code 外键写作 ON DELETE CASCADE，本脚本实现为 RESTRICT——
--   体质字典被选品配置引用时不允许静默级联删配置，需运营先摘除（被引用列 CONSTITUTION.code 有唯一键，物理外键可用）。
-- 业务约束（§6.6）：同一体质轨道取 score >= 60 按分数降序前 N 个；商品下架时保留记录，接口过滤 PRODUCT.status = on_sale。
-- FK(跨模块): ALTER TABLE CONSTITUTION_MATCH
--   ADD CONSTRAINT fk_constitution_match_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE;

-- -------------------------------------------------------------
-- 6.7 CONSTITUTION_KIT 体质调理套组表（api/shop.ts:346-403 constitutionKits）
-- -------------------------------------------------------------
CREATE TABLE CONSTITUTION_KIT (
  id                   bigint         NOT NULL AUTO_INCREMENT COMMENT '套组主键',
  kit_code             varchar(64)    NOT NULL COMMENT '套组编码，对外可读，如 KIT-YANGXU',
  name                 varchar(128)   NOT NULL COMMENT '套组名',
  constitution_code    varchar(32)    NOT NULL COMMENT '适用体质编码，引用 CONSTITUTION(code)',
  syndrome             varchar(64)    NULL COMMENT '匹配的证型串，供按证型选套组的字符串包含判定（前端当前即用 indexOf）',
  summary              varchar(500)   NULL COMMENT '套组说明文案',
  total_price          decimal(12, 2) NULL COMMENT '成套价，NULL 表示按 SKU 合计',
  cover_image_file_id  bigint         NULL COMMENT '封面文件 ID，逻辑引用 file-service',
  sort_order           int            NOT NULL DEFAULT 0 COMMENT '排序',
  status               varchar(16)    NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_kit_code (kit_code),
  KEY idx_constitution_status (constitution_code, status),
  CONSTRAINT fk_constitution_kit_constitution FOREIGN KEY (constitution_code) REFERENCES CONSTITUTION (code) ON DELETE RESTRICT,
  CONSTRAINT chk_constitution_kit_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体质调理套组表';

-- -------------------------------------------------------------
-- 6.7 CONSTITUTION_KIT_ITEM 套组成品明细表
-- -------------------------------------------------------------
CREATE TABLE CONSTITUTION_KIT_ITEM (
  id           bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  kit_id       bigint        NOT NULL COMMENT '所属套组',
  product_id   bigint        NOT NULL COMMENT '商品 ID，逻辑引用 PRODUCT(id)',
  sku_id       bigint        NULL COMMENT '指定规格，逻辑引用 PRODUCT_SKU(id)，NULL 表示由用户自选',
  quantity     int           NOT NULL DEFAULT 1 COMMENT '成套数量',
  is_required  tinyint       NOT NULL DEFAULT 1 COMMENT '1 必选（一键加购成组）0 可选（加购前提示）',
  reason       varchar(255)  NULL COMMENT '搭配理由，前端套组卡片文案',
  sort_order   int           NOT NULL DEFAULT 0 COMMENT '组内排序',
  created_at   datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_kit_sort (kit_id, sort_order),
  KEY idx_product (product_id),
  KEY idx_sku_id (sku_id),
  CONSTRAINT fk_kit_item_kit FOREIGN KEY (kit_id) REFERENCES CONSTITUTION_KIT (id) ON DELETE CASCADE,
  CONSTRAINT chk_kit_item_quantity CHECK (quantity BETWEEN 1 AND 99),
  CONSTRAINT chk_kit_item_required CHECK (is_required IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '体质调理套组明细表';

-- 业务约束（§6.7）：套组内 SKU 必须属于对应商品且为 on_sale；一键加购按 is_required = 1 成组。
-- FK(跨模块): ALTER TABLE CONSTITUTION_KIT_ITEM
--   ADD CONSTRAINT fk_kit_item_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE,
--   ADD CONSTRAINT fk_kit_item_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE CASCADE;

-- -------------------------------------------------------------
-- 6.8 BANNER 运营位横幅表（BannerCarousel.vue / promoTiles）
-- -------------------------------------------------------------
CREATE TABLE BANNER (
  id             bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  title          varchar(128)  NOT NULL COMMENT '主文案，前端 Banner.title',
  body           varchar(255)  NULL COMMENT '副文案，前端 Banner.body',
  action_text    varchar(64)   NULL COMMENT '按钮文案，前端 Banner.action',
  image_file_id  bigint        NOT NULL COMMENT '图片文件 ID，逻辑引用 file-service',
  alt_text       varchar(255)  NOT NULL COMMENT '无障碍文案，前端 Banner.imageAlt',
  position       varchar(24)   NOT NULL COMMENT 'home_carousel/home_promo/activity_header/shop_header',
  link_type      varchar(16)   NOT NULL COMMENT 'product/category/kit/url/none',
  link_ref       varchar(256)  NULL COMMENT '跳转目标：类型由 link_type 决定，可能是商品/分类/套组 ID 或外链，逻辑引用',
  sort_order     int           NOT NULL DEFAULT 0 COMMENT '同位置排序',
  start_at       datetime      NULL COMMENT '投放开始时间',
  end_at         datetime      NULL COMMENT '投放结束时间',
  status         varchar(16)   NOT NULL DEFAULT 'active' COMMENT 'active/scheduled/expired/hidden',
  created_at     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_position_status_sort (position, status, sort_order),
  KEY idx_time_range (start_at, end_at),
  KEY idx_link (link_type, link_ref(64)),
  CONSTRAINT chk_banner_position CHECK (position IN ('home_carousel', 'home_promo', 'activity_header', 'shop_header')),
  CONSTRAINT chk_banner_link_type CHECK (link_type IN ('product', 'category', 'kit', 'url', 'none')),
  CONSTRAINT chk_banner_status CHECK (status IN ('active', 'scheduled', 'expired', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '运营位横幅表';

-- 业务约束（§6.8）：link_ref 是多态引用（语义随 link_type 变化），只建组合索引不建物理外键。

-- -------------------------------------------------------------
-- 6.8 HOME_QUICK_ENTRY 首页快捷入口表（api/shop.ts quickEntries）
-- -------------------------------------------------------------
CREATE TABLE HOME_QUICK_ENTRY (
  id          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  name        varchar(64)   NOT NULL COMMENT '入口名',
  subtitle    varchar(128)  NULL COMMENT '副标题',
  icon        varchar(32)   NULL COMMENT '图标名',
  link_type   varchar(16)   NOT NULL COMMENT 'category/list/kit/url/none',
  link_ref    varchar(256)  NULL COMMENT '跳转目标，类型由 link_type 决定，逻辑引用',
  sort_order  int           NOT NULL DEFAULT 0 COMMENT '排序',
  status      varchar(16)   NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_status_sort (status, sort_order),
  KEY idx_link (link_type, link_ref(64)),
  CONSTRAINT chk_home_quick_entry_link_type CHECK (link_type IN ('category', 'list', 'kit', 'url', 'none')),
  CONSTRAINT chk_home_quick_entry_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '首页快捷入口表';

-- -------------------------------------------------------------
-- 6.8 HOME_FLOOR 首页楼层表（ShopHome.vue:30-45 的轮换与两楼层取数改按本表下发）
-- -------------------------------------------------------------
CREATE TABLE HOME_FLOOR (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  title        varchar(64)  NOT NULL COMMENT '楼层标题',
  subtitle     varchar(128) NULL COMMENT '楼层副标题',
  layout       varchar(16)  NOT NULL COMMENT 'list/grid/split/rail',
  data_type    varchar(24)  NOT NULL COMMENT 'manual/category/constitution/sales_rank/keyword',
  data_config  json         NOT NULL COMMENT '取数配置，如 {"productIds":[1,2]} 或 {"categoryId":3,"limit":8}',
  keywords     json         NULL COMMENT '楼层搜索词数组，前端 floorKeywords',
  banner_id    bigint       NULL COMMENT '楼层关联横幅，逻辑引用 BANNER(id)（跨表只建索引）',
  sort_order   int          NOT NULL DEFAULT 0 COMMENT '楼层顺序',
  start_at     datetime     NULL COMMENT '生效开始时间',
  end_at       datetime     NULL COMMENT '生效结束时间',
  status       varchar(16)  NOT NULL DEFAULT 'active' COMMENT 'active/hidden',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_status_sort (status, sort_order),
  KEY idx_banner_id (banner_id),
  CONSTRAINT chk_home_floor_layout CHECK (layout IN ('list', 'grid', 'split', 'rail')),
  CONSTRAINT chk_home_floor_data_type CHECK (data_type IN ('manual', 'category', 'constitution', 'sales_rank', 'keyword')),
  CONSTRAINT chk_home_floor_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '首页楼层表';

-- 业务约束（§6.8）：data_type = manual 时 data_config.productIds 上限 20，服务层校验。

-- -------------------------------------------------------------
-- 6.9 PROMOTION 促销活动表
-- -------------------------------------------------------------
CREATE TABLE PROMOTION (
  id              bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  name            varchar(128)  NOT NULL COMMENT '活动名',
  promotion_type  varchar(24)   NOT NULL COMMENT 'flash_sale/full_reduction/installment/member_price/bundle/newcomer（前端已出现 12 期免息、礼盒装成套两类）',
  scope_type      varchar(16)   NOT NULL COMMENT 'product/category/shop/all',
  scope_ids       json          NULL COMMENT '范围 ID 数组，随 scope_type 指向不同表，逻辑引用',
  rules           json          NOT NULL COMMENT '规则体，如 {"terms":12}、{"threshold":300,"reduce":50}、{"rate":0.9}',
  stackable       tinyint       NOT NULL DEFAULT 0 COMMENT '是否可与优惠券叠加 0 否 1 是',
  start_at        datetime      NOT NULL COMMENT '开始时间',
  end_at          datetime      NOT NULL COMMENT '结束时间',
  status          varchar(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/active/expired/offline',
  created_at      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_type_status_time (promotion_type, status, start_at),
  KEY idx_time_range (start_at, end_at),
  CONSTRAINT chk_promotion_type CHECK (promotion_type IN ('flash_sale', 'full_reduction', 'installment', 'member_price', 'bundle', 'newcomer')),
  CONSTRAINT chk_promotion_scope_type CHECK (scope_type IN ('product', 'category', 'shop', 'all')),
  CONSTRAINT chk_promotion_stackable CHECK (stackable IN (0, 1)),
  CONSTRAINT chk_promotion_status CHECK (status IN ('draft', 'active', 'expired', 'offline'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '促销活动表';

-- 业务约束（§6.9）：优惠计算顺序固定为 活动价 → 满减/满折 → 优惠券 → 积分抵扣 → 运费，
--   顺序写入服务层单测，任何一步不得跳过。

-- -------------------------------------------------------------
-- 6.10 PRODUCT_REVIEW 商品评价表
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_REVIEW (
  id             bigint         NOT NULL AUTO_INCREMENT COMMENT '评价主键',
  product_id     bigint         NOT NULL COMMENT '被评价商品',
  order_id       bigint         NOT NULL COMMENT '来源订单，逻辑引用 ORDER_MAIN(id)（禁止同一订单重复评价同一商品）',
  order_item_id  bigint         NULL COMMENT '来源订单项，逻辑引用 ORDER_ITEM(id)；为 NULL 时不参与 uk_order_item 去重，由服务层校验',
  sku_id         bigint         NULL COMMENT '购买规格，逻辑引用 PRODUCT_SKU(id)',
  user_id        bigint         NOT NULL COMMENT '评价人',
  rating         tinyint        NOT NULL COMMENT '星级 1~5（单次评分，均值存 PRODUCT.rating）',
  content        varchar(1000)  NULL COMMENT '评价正文，上限读 SYS_CONFIG.review_max_length（500 字）',
  specs_text     varchar(255)   NULL COMMENT '规格快照，前端 Review.specs',
  anonymous      tinyint        NOT NULL DEFAULT 0 COMMENT '是否匿名 0 否 1 是，匿名时昵称脱敏',
  reply          varchar(512)   NULL COMMENT '商家回复，前端 Review.reply',
  replied_at     datetime       NULL COMMENT '回复时间',
  like_count     int            NOT NULL DEFAULT 0 COMMENT '有用数（前端"有用"按钮，明细存 USER_LIKE target_type = review）',
  is_repurchase  tinyint        NOT NULL DEFAULT 0 COMMENT '是否复购评价 0 否 1 是（前端评价卡显示"复购"）',
  status         varchar(16)    NOT NULL DEFAULT 'published' COMMENT 'pending/published/hidden，命中敏感词转 pending',
  created_at     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
  updated_at     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at     datetime       NULL COMMENT '软删除时间（内容型表，§1.4）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_item (order_id, order_item_id),
  KEY idx_product_time_status (product_id, status, created_at),
  KEY idx_product_rating (product_id, rating),
  KEY idx_user_time (user_id, created_at),
  KEY idx_order_item_id (order_item_id),
  KEY idx_sku_id (sku_id),
  CONSTRAINT fk_review_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE CASCADE,
  CONSTRAINT fk_review_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_review_rating CHECK (rating BETWEEN 1 AND 5),
  CONSTRAINT chk_review_anonymous CHECK (anonymous IN (0, 1)),
  CONSTRAINT chk_review_repurchase CHECK (is_repurchase IN (0, 1)),
  CONSTRAINT chk_review_status CHECK (status IN ('pending', 'published', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品评价表';

-- 业务约束（§6.10）：只有 completed（或 pending_recv 后确认收货）的订单项可评价，一单一项一次；追加评价本期不做。
--   印象标签由 TAG + TARGET_TAG（tag_type = review、target_type = product_review）聚合得出，
--   sentiment 由 rating >= 4 判定为 pos 否则 neg；分布、好评率、均值随评价写入回写 PRODUCT。
--   前端评价页 18 条造数池与哈希挑选（ProductReviews.vue:18-90、api/shop.ts:596-604）落库后全部由 SQL 分页替代。
-- FK(跨模块): ALTER TABLE PRODUCT_REVIEW
--   ADD CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE RESTRICT,
--   ADD CONSTRAINT fk_review_order_item FOREIGN KEY (order_item_id) REFERENCES ORDER_ITEM (id) ON DELETE RESTRICT,
--   ADD CONSTRAINT fk_review_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE SET NULL;

-- -------------------------------------------------------------
-- 6.10 REVIEW_MEDIA 评价媒体表
-- -------------------------------------------------------------
CREATE TABLE REVIEW_MEDIA (
  id          bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  review_id   bigint        NOT NULL COMMENT '所属评价',
  file_id     bigint        NOT NULL COMMENT '媒体文件 ID，逻辑引用 file-service',
  media_type  varchar(16)   NOT NULL COMMENT 'image/video',
  width       int           NULL COMMENT '宽度 px',
  height      int           NULL COMMENT '高度 px',
  sort_order  int           NOT NULL DEFAULT 0 COMMENT '排序，前端 Review.media[{src,alt}]',
  created_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_review_sort (review_id, sort_order),
  CONSTRAINT fk_review_media_review FOREIGN KEY (review_id) REFERENCES PRODUCT_REVIEW (id) ON DELETE CASCADE,
  CONSTRAINT chk_review_media_type CHECK (media_type IN ('image', 'video'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '评价媒体表';

-- 业务约束（§6.10）：单评价最多 6 图 1 视频，服务层校验。

-- =============================================================
-- 二、交易（§6.11 - §6.20）
-- 建表顺序满足依赖：购物车 → 券 → 配送方式 → 订单主表 → 订单项 → 时间轴
--   → 支付 → 物流 → 售后 → 发票（INVOICE 依赖 ORDER_MAIN，ORDER_MAIN.invoice_id 只做逻辑引用避免环形依赖）
-- =============================================================

-- -------------------------------------------------------------
-- 6.11 CART_ITEM 购物车表（v1 列为后期）
-- -------------------------------------------------------------
CREATE TABLE CART_ITEM (
  id           bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id      bigint         NOT NULL COMMENT '所属用户',
  product_id   bigint         NOT NULL COMMENT '商品 ID，逻辑引用 PRODUCT(id)（便于商品下架后仍保留行）',
  sku_id       bigint         NOT NULL COMMENT '规格 ID，逻辑引用 PRODUCT_SKU(id)',
  quantity     int            NOT NULL DEFAULT 1 COMMENT '数量，上限取 min(SKU.stock, 999)',
  checked      tinyint        NOT NULL DEFAULT 1 COMMENT '是否勾选 0 否 1 是（前端 CartLine.selected，服务端持久化勾选态）',
  added_price  decimal(12, 2) NOT NULL COMMENT '加购时单价，用于"比加入时降 ¥N"提示',
  added_at     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加购时间',
  updated_at   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_sku (user_id, sku_id),
  KEY idx_user_checked (user_id, checked),
  KEY idx_product (product_id),
  KEY idx_sku_id (sku_id),
  CONSTRAINT fk_cart_item_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_cart_item_quantity CHECK (quantity BETWEEN 1 AND 999),
  CONSTRAINT chk_cart_item_checked CHECK (checked IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '购物车表';

-- 业务约束（§6.11）：加购走 INSERT ... ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity)；
--   行数上限 SYS_CONFIG.cart_max_lines；未登录购物车存前端本地，登录后合并（冲突取数量相加），本期不建 GUEST_CART；
--   前端金额全部为客户端计算（stores/cart.ts:24-66），落库后服务端必须在结算预览接口重算并返回，以服务端结果为准。
-- FK(跨模块): ALTER TABLE CART_ITEM
--   ADD CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE RESTRICT,
--   ADD CONSTRAINT fk_cart_item_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE RESTRICT;

-- -------------------------------------------------------------
-- 6.12 COUPON 优惠券模板表（v1 列为后期）
-- -------------------------------------------------------------
CREATE TABLE COUPON (
  id                   bigint         NOT NULL AUTO_INCREMENT COMMENT '券模板主键',
  coupon_code          varchar(64)    NOT NULL COMMENT '券编码',
  title                varchar(128)   NOT NULL COMMENT '券名，前端 Coupon.title',
  description          varchar(255)   NULL COMMENT '说明文案，前端 Coupon.line',
  coupon_type          varchar(24)    NOT NULL DEFAULT 'threshold_reduction' COMMENT 'threshold_reduction/discount/cash/freight（本期前端只有满减，其余预留）',
  threshold_amount     decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '使用门槛（前端 Coupon.threshold：100/150/300/500/800）',
  discount_amount      decimal(12, 2) NULL COMMENT '满减/立减金额（前端 Coupon.value）',
  discount_rate        decimal(4, 2)  NULL COMMENT '折扣率，coupon_type = discount 时用，0.85 = 85 折',
  max_discount_amount  decimal(12, 2) NULL COMMENT '折扣券封顶金额',
  scope_type           varchar(16)    NOT NULL DEFAULT 'all' COMMENT 'all/category/shop/product（前端 Coupon.scope 文案落库按类型 + ID）',
  scope_ids            json           NULL COMMENT '范围 ID 数组，随 scope_type 指向 PRODUCT_CATEGORY/SHOP/PRODUCT，逻辑引用',
  total_count          int            NOT NULL DEFAULT 0 COMMENT '发放总量，0 表示不限量',
  claimed_count        int            NOT NULL DEFAULT 0 COMMENT '已领取',
  per_user_limit       int            NOT NULL DEFAULT 1 COMMENT '每人限领张数',
  valid_type           varchar(16)    NOT NULL DEFAULT 'fixed' COMMENT 'fixed 固定期/relative 领取后 N 天',
  valid_start_at       datetime       NULL COMMENT '固定期开始时间',
  valid_end_at         datetime       NULL COMMENT '固定期结束时间（前端 Coupon.expires）',
  valid_days           int            NULL COMMENT '相对有效天数，valid_type = relative 时必填',
  status               varchar(16)    NOT NULL DEFAULT 'draft' COMMENT 'draft/active/expired/offline',
  created_at           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_coupon_code (coupon_code),
  KEY idx_status_time (status, valid_end_at),
  CONSTRAINT chk_coupon_type CHECK (coupon_type IN ('threshold_reduction', 'discount', 'cash', 'freight')),
  CONSTRAINT chk_coupon_scope_type CHECK (scope_type IN ('all', 'category', 'shop', 'product')),
  CONSTRAINT chk_coupon_total_count CHECK (total_count >= 0),
  CONSTRAINT chk_coupon_valid_type CHECK (valid_type IN ('fixed', 'relative')),
  CONSTRAINT chk_coupon_status CHECK (status IN ('draft', 'active', 'expired', 'offline'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '优惠券模板表';

-- -------------------------------------------------------------
-- 6.12 USER_COUPON 用户优惠券表
-- -------------------------------------------------------------
CREATE TABLE USER_COUPON (
  id              bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id         bigint        NOT NULL COMMENT '所属用户',
  coupon_id       bigint        NOT NULL COMMENT '券模板 ID',
  state           varchar(16)   NOT NULL DEFAULT 'unused' COMMENT 'unused/used/expired（与前端 Coupon.state 完全一致）',
  received_at     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间',
  receive_source  varchar(32)   NOT NULL COMMENT 'system_grant/claim/activity/after_sale_compensation',
  expire_at       datetime      NOT NULL COMMENT '失效时间，定时任务据此把 unused 置 expired',
  used_at         datetime      NULL COMMENT '核销时间',
  order_id        bigint        NULL COMMENT '核销订单，逻辑引用 ORDER_MAIN(id)（跨表只建索引）',
  lock_token      varchar(64)   NULL COMMENT '下单预占令牌，结算页与下单接口之间幂等用',
  created_at      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_state (user_id, state, expire_at),
  KEY idx_coupon (coupon_id),
  KEY idx_order (order_id),
  CONSTRAINT fk_user_coupon_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT fk_user_coupon_coupon FOREIGN KEY (coupon_id) REFERENCES COUPON (id) ON DELETE RESTRICT,
  CONSTRAINT chk_user_coupon_state CHECK (state IN ('unused', 'used', 'expired')),
  CONSTRAINT chk_user_coupon_source CHECK (receive_source IN ('system_grant', 'claim', 'activity', 'after_sale_compensation'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户优惠券表';

-- 业务约束（§6.12）：一单最多一券（SYS_CONFIG.coupon_max_per_order）；核销校验 state = unused 且
--   expire_at > NOW() 且订单金额满足 threshold_amount；"可用券 + 不可用原因"（Checkout.vue:94-126）在结算预览
--   一次返回，原因文案对应 门槛未满足/已过期/不适用当前商品；门槛变化时前端自动摘券（CartPage.vue:59-67），
--   服务端同样重算，二者结果必须一致。
-- FK(跨模块): ALTER TABLE USER_COUPON
--   ADD CONSTRAINT fk_user_coupon_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE SET NULL;

-- -------------------------------------------------------------
-- 6.13 DELIVERY_OPTION 配送方式表（v1 无）
-- -------------------------------------------------------------
CREATE TABLE DELIVERY_OPTION (
  id                       bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  option_code              varchar(32)    NOT NULL COMMENT 'express/morning/pickup',
  name                     varchar(64)    NOT NULL COMMENT '展示名：普通快递/次晨达/门店自提',
  fee_amount               decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '加价金额（前端 +¥12）',
  free_threshold_amount    decimal(12, 2) NULL COMMENT '包邮门槛，NULL 表示读 SYS_CONFIG.free_shipping_threshold',
  slots                    json           NULL COMMENT '可选时段数组 ["09:00-12:00","14:00-18:00"]（Checkout.vue:76-78）',
  remark                   varchar(255)   NULL COMMENT '说明文案',
  sort_order               int            NOT NULL DEFAULT 0 COMMENT '排序',
  status                   varchar(16)    NOT NULL DEFAULT 'active' COMMENT 'active/hidden，未开通的方式置 hidden 并在前端标注',
  created_at               datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at               datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_option_code (option_code),
  KEY idx_status_sort (status, sort_order),
  CONSTRAINT chk_delivery_option_code CHECK (option_code IN ('express', 'morning', 'pickup')),
  CONSTRAINT chk_delivery_option_status CHECK (status IN ('active', 'hidden'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '配送方式表';

-- 业务约束（§6.13）：运费 = base_freight_amount + fee_amount；勾选商品满 free_shipping_threshold 时
--   base_freight_amount 置 0，加价是否免收由 fee_amount 是否参与减免在服务层单测固定。
-- 注：§6.13 只给 status 定 CHECK，本表额外把 option_code 收紧为三值，与 ORDER_MAIN.delivery_type 对齐。

-- -------------------------------------------------------------
-- 6.14 ORDER_MAIN 订单主表（v1 的 ORDER，保留字改名）
-- -------------------------------------------------------------
CREATE TABLE ORDER_MAIN (
  id                    bigint         NOT NULL AUTO_INCREMENT COMMENT '订单主键',
  order_no              varchar(32)    NOT NULL COMMENT '订单号，前缀 HW + 时间 + 6 位序列（§1.7，不能只靠时间保证唯一）',
  parent_order_no       varchar(32)    NULL COMMENT '拆单父单号，多店铺拆单用',
  user_id               bigint         NOT NULL COMMENT '下单人',
  shop_id               bigint         NOT NULL COMMENT '店铺（拆单后一单店铺一主单）',
  status                varchar(24)    NOT NULL DEFAULT 'pending_pay' COMMENT 'pending_pay/pending_ship/pending_recv/completed/closed（types/user.ts:1-6）',
  goods_amount          decimal(12, 2) NOT NULL COMMENT '商品总额（v1 total_amount 改名，语义明确）',
  discount_amount       decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '优惠合计（券 + 活动）',
  coupon_amount         decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '券抵扣，明细留痕',
  promotion_amount      decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '活动抵扣',
  point_deduct_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '积分抵扣金额（Checkout.vue:119-122）',
  used_points           int            NOT NULL DEFAULT 0 COMMENT '使用积分数',
  freight_amount        decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '运费',
  pay_amount            decimal(12, 2) NOT NULL COMMENT '应付金额',
  refunded_amount       decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '已退金额',
  user_coupon_id        bigint         NULL COMMENT '使用的用户券 ID，逻辑引用 USER_COUPON(id)，核销后回写 USER_COUPON.order_id',
  delivery_type         varchar(16)    NOT NULL DEFAULT 'express' COMMENT 'express/morning/pickup（Checkout.vue:76-78）',
  delivery_slot         varchar(64)    NULL COMMENT '选定时段，取自 DELIVERY_OPTION.slots',
  receiver_name         varchar(64)    NOT NULL COMMENT '收货人姓名快照',
  receiver_phone        varchar(20)    NOT NULL COMMENT '收货人电话快照',
  receiver_region_text  varchar(255)   NOT NULL COMMENT '地区文本快照（前端 addressSummary 的组成部分）',
  receiver_detail       varchar(255)   NOT NULL COMMENT '详细地址快照',
  address_id            bigint         NULL COMMENT '来源地址 ID，逻辑引用 ADDRESS(id)（跨模块，仅溯源不参与展示）',
  remark                varchar(60)    NULL COMMENT '买家备注，上限 60 字（Checkout.vue 校验），可改（OrderDetail.vue:50-63）',
  pay_method            varchar(24)    NULL COMMENT '实际支付方式快照，冗余自 PAYMENT.pay_type',
  pay_deadline_at       datetime       NULL COMMENT '支付截止时间，超时置 closed 并释放库存',
  cancel_type           varchar(16)    NULL COMMENT '关闭原因类型 user/timeout/admin（UserOrders.vue:52-71）',
  cancel_reason         varchar(255)   NULL COMMENT '关闭原因文本',
  invoice_id            bigint         NULL COMMENT '发票 ID，逻辑引用 INVOICE(id)（INVOICE 依赖本表，不建物理外键避免环形依赖）',
  reviewed              tinyint        NOT NULL DEFAULT 0 COMMENT '是否已评价 0 否 1 是，驱动"待评价"角标',
  created_at            datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间（前端 createdAt）',
  paid_at               datetime       NULL COMMENT '支付时间',
  shipped_at            datetime       NULL COMMENT '发货时间',
  received_at           datetime       NULL COMMENT '确认收货时间',
  completed_at          datetime       NULL COMMENT '交易完成时间',
  closed_at             datetime       NULL COMMENT '关闭时间',
  updated_at            datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user_status_time (user_id, status, created_at),
  KEY idx_user_time (user_id, created_at),
  KEY idx_shop_time (shop_id, created_at),
  KEY idx_status_deadline (status, pay_deadline_at),
  CONSTRAINT fk_order_main_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE RESTRICT,
  CONSTRAINT fk_order_main_shop FOREIGN KEY (shop_id) REFERENCES SHOP (id) ON DELETE RESTRICT,
  CONSTRAINT chk_order_main_status CHECK (status IN ('pending_pay', 'pending_ship', 'pending_recv', 'completed', 'closed')),
  CONSTRAINT chk_order_main_delivery_type CHECK (delivery_type IN ('express', 'morning', 'pickup')),
  CONSTRAINT chk_order_main_cancel_type CHECK (cancel_type IN ('user', 'timeout', 'admin') OR cancel_type IS NULL),
  CONSTRAINT chk_order_main_reviewed CHECK (reviewed IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单主表';

-- 业务约束（§6.14）：金额恒等式由服务层与定时对账双重校验
--   pay_amount = goods_amount - discount_amount - point_deduct_amount + freight_amount
--   discount_amount = coupon_amount + promotion_amount
--   快照不可变：receiver_* 与 ORDER_ITEM 快照列写入后不再更新；状态流转
--   pending_pay →（支付成功）→ pending_ship →（发货）→ pending_recv →（确认收货）→ completed，
--   pending_pay →（用户取消/超时）→ closed，pending_ship →（未发货整单退款）→ closed；
--   v1 的 pending/paid/shipped/completed/cancelled 依次对应本表五值；
--   前端 Order.invoice 字符串由 INVOICE.title_type + title 拼接生成，本表不再有 v1 的发票文本列。

-- -------------------------------------------------------------
-- 6.15 ORDER_ITEM 订单项表
-- -------------------------------------------------------------
CREATE TABLE ORDER_ITEM (
  id                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id          bigint         NOT NULL COMMENT '所属订单',
  product_id        bigint         NOT NULL COMMENT '商品 ID（v2 用 RESTRICT，被统计与复盘引用的记录禁止级联删）',
  product_name      varchar(128)   NOT NULL COMMENT '商品名称快照',
  sku_id            bigint         NOT NULL COMMENT '规格快照 ID，逻辑引用 PRODUCT_SKU(id)（v1 只有 product_id）',
  sku_code          varchar(64)    NULL COMMENT 'SKU 编码快照',
  spec_text         varchar(255)   NOT NULL COMMENT '规格文本快照（前端 OrderItem.specs）',
  cover_file_id     bigint         NULL COMMENT '封面快照文件 ID，逻辑引用 file-service（v1 含糊的 product_cover 字符串列在 v2 明确为文件 ID，URL 由 file-service 签发）',
  image_alt         varchar(255)   NULL COMMENT '图片 alt（前端 OrderItem.imageAlt）',
  category_id       bigint         NULL COMMENT '分类快照，用于按类目售后统计',
  price             decimal(12, 2) NOT NULL COMMENT '下单时原价快照（v1 price 保留）',
  unit_price        decimal(12, 2) NOT NULL COMMENT '成交单价（活动后单价）',
  quantity          int            NOT NULL COMMENT '购买数量',
  subtotal          decimal(12, 2) NOT NULL COMMENT '小计金额 = price × quantity（v1 已存，前端不算）',
  discount_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '分摊到行的优惠',
  pay_amount        decimal(12, 2) NOT NULL COMMENT '行实付 = unit_price*quantity - discount_amount',
  refunded_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '已退金额',
  after_sale_status varchar(24)    NOT NULL DEFAULT 'none' COMMENT '行售后态，退款按行处理',
  reviewed          tinyint        NOT NULL DEFAULT 0 COMMENT '是否已评价 0 否 1 是',
  created_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_order_id (order_id),
  KEY idx_product_time (product_id, created_at),
  KEY idx_after_sale (after_sale_status),
  KEY idx_sku_id (sku_id),
  CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE CASCADE,
  CONSTRAINT fk_order_item_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE RESTRICT,
  CONSTRAINT fk_order_item_category FOREIGN KEY (category_id) REFERENCES PRODUCT_CATEGORY (id) ON DELETE RESTRICT,
  CONSTRAINT chk_order_item_quantity CHECK (quantity BETWEEN 1 AND 999),
  CONSTRAINT chk_order_item_after_sale_status CHECK (after_sale_status IN ('none', 'pending', 'processing', 'refunded', 'rejected', 'closed')),
  CONSTRAINT chk_order_item_reviewed CHECK (reviewed IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单项表';

-- 业务约束（§6.15）：优惠按行分摊需保证 SUM(discount_amount) = ORDER_MAIN.discount_amount（尾差进最后一行），
--   SUM(pay_amount) + SUM(运费分摊) = ORDER_MAIN.pay_amount。
-- 注：§6.15 未给 quantity 定 CHECK，此处与 CART_ITEM 的 1~999 上限对齐，防止绕过购物车写入异常行。
-- FK(跨模块): ALTER TABLE ORDER_ITEM
--   ADD CONSTRAINT fk_order_item_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE RESTRICT;

-- -------------------------------------------------------------
-- 6.16 ORDER_TIMELINE 订单节点表（v1 无；纯流水，不软删只归档）
-- -------------------------------------------------------------
CREATE TABLE ORDER_TIMELINE (
  id             bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id       bigint        NOT NULL COMMENT '所属订单',
  node_code      varchar(24)   NOT NULL COMMENT '节点编码 submit/pay/preparing/outbound/transport/delivering/received/completed/timeout_close/cancelled/refund/remind_ship',
  node_label     varchar(64)   NOT NULL COMMENT '展示名（前端 timeline[].label：提交订单/等待付款/支付成功/商家备货/仓库出库/运输中/配送完成/交易完成/超时未支付/订单关闭）',
  happened_at    datetime      NULL COMMENT '发生时间，未发生为 NULL（前端 timeline[].time）',
  is_done        tinyint       NOT NULL DEFAULT 0 COMMENT '是否已完成 0 否 1 是（前端 timeline[].done）',
  remark         varchar(255)  NULL COMMENT '备注，如 已通知仓库优先处理（催发货）',
  operator_type  varchar(16)   NOT NULL DEFAULT 'system' COMMENT '触发方 user/system/shop/admin',
  sort_order     int           NOT NULL DEFAULT 0 COMMENT '排序',
  created_at     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_node (order_id, node_code),
  KEY idx_order_sort (order_id, sort_order),
  CONSTRAINT fk_order_timeline_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE CASCADE,
  CONSTRAINT chk_order_timeline_node_code CHECK (node_code IN ('submit', 'pay', 'preparing', 'outbound', 'transport', 'delivering', 'received', 'completed', 'timeout_close', 'cancelled', 'refund', 'remind_ship')),
  CONSTRAINT chk_order_timeline_is_done CHECK (is_done IN (0, 1)),
  CONSTRAINT chk_order_timeline_operator_type CHECK (operator_type IN ('user', 'system', 'shop', 'admin'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单节点时间轴表';

-- 业务约束（§6.16）：时间轴是订单状态变化的投影，节点幂等（uk_order_node）；
--   currentIdx（OrderDetail.vue:43-47）由 is_done = 1 的最大 sort_order 得出，不由前端猜。
-- 单表行数预计超 5000 万，可按 order_id 哈希分片（§1.5，本脚本不分片）。

-- -------------------------------------------------------------
-- 6.17 PAYMENT 支付记录表
-- -------------------------------------------------------------
CREATE TABLE PAYMENT (
  id                 bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id           bigint         NOT NULL COMMENT '所属订单，本期保留 1:1',
  pay_no             varchar(64)    NOT NULL COMMENT '支付流水号，服务端生成',
  pay_type           varchar(24)    NOT NULL COMMENT 'wechat/alipay/huabei/balance（v1 三值 + huabei，前端"花呗 3 期"）',
  installment_terms  tinyint        NOT NULL DEFAULT 0 COMMENT '分期期数，0 表示不分期',
  amount             decimal(12, 2) NOT NULL COMMENT '应付金额',
  paid_amount        decimal(12, 2) NULL COMMENT '实付金额',
  refund_amount      decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '累计已退',
  status             varchar(24)    NOT NULL DEFAULT 'pending' COMMENT 'pending/success/failed/closed/partially_refunded/refunded',
  channel_trade_no   varchar(64)    NULL COMMENT '第三方流水号',
  out_trade_no       varchar(64)    NULL COMMENT '商户订单号，回调幂等键',
  channel_payload    json           NULL COMMENT '回调原文，仅排障用，整块读写不参与查询',
  notify_at          datetime       NULL COMMENT '回调时间',
  expire_at          datetime       NULL COMMENT '支付失效时间',
  paid_at            datetime       NULL COMMENT '支付成功时间',
  refunded_at        datetime       NULL COMMENT '全额退款时间',
  created_at         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_id (order_id),
  UNIQUE KEY uk_pay_no (pay_no),
  UNIQUE KEY uk_out_trade_no (out_trade_no),
  KEY idx_status (status),
  KEY idx_channel_trade_no (channel_trade_no),
  CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE RESTRICT,
  CONSTRAINT chk_payment_pay_type CHECK (pay_type IN ('wechat', 'alipay', 'huabei', 'balance')),
  CONSTRAINT chk_payment_installment CHECK (installment_terms BETWEEN 0 AND 24),
  CONSTRAINT chk_payment_status CHECK (status IN ('pending', 'success', 'failed', 'closed', 'partially_refunded', 'refunded'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '支付记录表';

-- 业务约束（§6.17）：回调必须幂等（uk_out_trade_no + 状态机校验）；退款不改写原记录，退款明细走 AFTER_SALE；
--   本期一个订单一条支付主记录，失败尝试的多次支付日志表列为后期。
-- 注：§1.8 枚举表的 PAYMENT.status 只列了四值 + partially_refunded，本脚本按 §6.17 表格补 closed 共六值。

-- -------------------------------------------------------------
-- 6.18 SHIPMENT 发货单表（v1 列为后期）
-- -------------------------------------------------------------
CREATE TABLE SHIPMENT (
  id               bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  shipment_no      varchar(64)   NOT NULL COMMENT '发货单号，服务端生成',
  order_id         bigint        NOT NULL COMMENT '所属订单（一个订单可多条发货单，前端只展示最新一条）',
  company_code     varchar(32)   NOT NULL COMMENT '承运方编码，如 sf/jd/ems',
  company_name     varchar(64)   NOT NULL COMMENT '承运方名称，前端"顺丰速运"',
  tracking_no      varchar(64)   NOT NULL COMMENT '运单号（前端 express.no）',
  tracking_url     varchar(255)  NULL COMMENT '第三方查询链接',
  courier_name     varchar(64)   NULL COMMENT '快递员姓名（v2 从轨迹文本里拆出来）',
  courier_phone    varchar(32)   NULL COMMENT '快递员电话',
  shipping_status  varchar(16)   NOT NULL DEFAULT 'created' COMMENT 'created/picked/transporting/delivering/signed/exception/returned',
  status_text      varchar(32)   NULL COMMENT '展示态文案（前端 express.state 显示 派送中）',
  eta_at           datetime      NULL COMMENT '预计送达时间',
  eta_text         varchar(64)   NULL COMMENT '预计送达文案（前端 eta，如今日 18:00 前）',
  shipped_at       datetime      NULL COMMENT '出库时间',
  signed_at        datetime      NULL COMMENT '签收时间',
  created_at       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_shipment_no (shipment_no),
  UNIQUE KEY uk_tracking (company_code, tracking_no),
  KEY idx_order (order_id),
  KEY idx_status (shipping_status),
  CONSTRAINT fk_shipment_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE CASCADE,
  CONSTRAINT chk_shipment_status CHECK (shipping_status IN ('created', 'picked', 'transporting', 'delivering', 'signed', 'exception', 'returned'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '发货单表';

-- 业务约束（§6.18）：接口按 created_at DESC 取最新发货单展示。

-- -------------------------------------------------------------
-- 6.18 SHIPMENT_TRACE 物流轨迹表（纯流水，不软删只归档）
-- -------------------------------------------------------------
CREATE TABLE SHIPMENT_TRACE (
  id           bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  shipment_id  bigint        NOT NULL COMMENT '所属发货单',
  trace_time   datetime      NOT NULL COMMENT '轨迹发生时间（前端 tracks[].time）',
  node_label   varchar(255)  NOT NULL COMMENT '轨迹文案（前端 tracks[].label）',
  node_code    varchar(32)   NULL COMMENT '轨迹节点编码，取值由承运方定义，不做 CHECK 也不与 ORDER_TIMELINE.node_code 混用',
  city         varchar(64)   NULL COMMENT '所在城市',
  sort_order   int           NOT NULL DEFAULT 0 COMMENT '排序',
  created_at   datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_shipment_time (shipment_id, trace_time),
  CONSTRAINT fk_shipment_trace_shipment FOREIGN KEY (shipment_id) REFERENCES SHIPMENT (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '物流轨迹表';

-- 业务约束（§6.18）：轨迹幂等追加，按 (shipment_id, trace_time, node_label) 去重（服务层校验，本表只建时间索引）；
--   行数预计超 5000 万，可按 shipment_id 哈希分片（§1.5）。

-- -------------------------------------------------------------
-- 6.19 AFTER_SALE 售后表（v1 列为后期）
-- -------------------------------------------------------------
CREATE TABLE AFTER_SALE (
  id                 bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  after_sale_no      varchar(32)    NOT NULL COMMENT '售后单号，服务端生成',
  order_id           bigint         NOT NULL COMMENT '原订单',
  order_item_id      bigint         NOT NULL COMMENT '售后行，逻辑引用 ORDER_ITEM(id)（退款按行处理）',
  user_id            bigint         NOT NULL COMMENT '申请人',
  apply_type         varchar(24)    NOT NULL COMMENT 'refund_only/return_refund/exchange/reship/price_diff',
  reason_type        varchar(32)    NOT NULL COMMENT 'quality/not_as_described/missing/wrong_item/no_reason/price_drop/other',
  reason_text        varchar(255)   NULL COMMENT '补充说明',
  evidence           json           NULL COMMENT '凭证图片 file id 数组，逻辑引用 file-service',
  apply_amount       decimal(12, 2) NOT NULL COMMENT '申请退款金额',
  refund_amount      decimal(12, 2) NULL COMMENT '实际退款金额',
  refund_channel     varchar(24)    NULL COMMENT '原路退回渠道，取值同 PAYMENT.pay_type',
  quantity           int            NOT NULL DEFAULT 1 COMMENT '涉及数量',
  status             varchar(24)    NOT NULL DEFAULT 'pending' COMMENT 'pending/approved/returning/received/refunding/refunded/rejected/closed（UserOverview.vue:25 售后计数）',
  auditor_id         bigint         NULL COMMENT '审核人，逻辑引用 USER(id)（后台账号）',
  audit_at           datetime       NULL COMMENT '审核时间',
  audit_remark       varchar(255)   NULL COMMENT '审核意见',
  return_tracking_no varchar(64)    NULL COMMENT '用户退货物流号',
  completed_at       datetime       NULL COMMENT '完成时间',
  created_at         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at         datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_after_sale_no (after_sale_no),
  KEY idx_user_status_time (user_id, status, created_at),
  KEY idx_order_item (order_item_id),
  KEY idx_status_time (status, created_at),
  CONSTRAINT fk_after_sale_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE RESTRICT,
  CONSTRAINT fk_after_sale_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_after_sale_apply_type CHECK (apply_type IN ('refund_only', 'return_refund', 'exchange', 'reship', 'price_diff')),
  CONSTRAINT chk_after_sale_reason_type CHECK (reason_type IN ('quality', 'not_as_described', 'missing', 'wrong_item', 'no_reason', 'price_drop', 'other')),
  CONSTRAINT chk_after_sale_quantity CHECK (quantity BETWEEN 1 AND 999),
  CONSTRAINT chk_after_sale_status CHECK (status IN ('pending', 'approved', 'returning', 'received', 'refunding', 'refunded', 'rejected', 'closed'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后表';

-- 业务约束（§6.19）：completed/closed 订单项才可申请（pending_pay 走取消，不走售后）；退款成功后回写
--   ORDER_ITEM.refunded_amount/after_sale_status、ORDER_MAIN.refunded_amount、PAYMENT.refund_amount/status，
--   并写 USER_GROWTH_RECORD（record_type = after_sale）回退积分；
--   同一订单项只允许一笔进行中的售后（服务层用 idx_order_item + status IN (pending, approved, returning, received, refunding) 校验）。
-- 注：§6.19 未给 quantity 定 CHECK，此处按 1~999 与购物车/订单项口径对齐。
-- FK(跨模块): ALTER TABLE AFTER_SALE
--   ADD CONSTRAINT fk_after_sale_order_item FOREIGN KEY (order_item_id) REFERENCES ORDER_ITEM (id) ON DELETE RESTRICT;

-- -------------------------------------------------------------
-- 6.20 INVOICE 发票表（v1 无，v1 是 ORDER 上的文本列）
-- -------------------------------------------------------------
CREATE TABLE INVOICE (
  id                bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id          bigint        NOT NULL COMMENT '所属订单，一单一票',
  user_id           bigint        NOT NULL COMMENT '申请人',
  title_type        varchar(16)   NOT NULL DEFAULT 'personal' COMMENT 'personal/company（Checkout.vue:82-83）',
  invoice_kind      varchar(16)   NOT NULL DEFAULT 'electronic' COMMENT 'electronic/paper',
  title             varchar(128)  NOT NULL COMMENT '发票抬头',
  tax_no            varchar(20)   NULL COMMENT '税号，企业必填，格式 15~20 位字母数字（与前端校验一致）',
  receiver_email    varchar(128)  NULL COMMENT '电子票接收邮箱',
  receiver_phone    varchar(20)   NULL COMMENT '纸质票联系电话',
  bank_name         varchar(128)  NULL COMMENT '开户行',
  bank_account      varchar(64)   NULL COMMENT '银行账号',
  register_address  varchar(255)  NULL COMMENT '注册地址',
  status            varchar(16)   NOT NULL DEFAULT 'applied' COMMENT 'applied/issued/mailed/void/failed',
  issued_at         datetime      NULL COMMENT '开票时间',
  file_id           bigint        NULL COMMENT '发票文件 ID，逻辑引用 file-service',
  void_reason       varchar(255)  NULL COMMENT '作废原因',
  created_at        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_id (order_id),
  KEY idx_user_status (user_id, status),
  CONSTRAINT fk_invoice_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE RESTRICT,
  CONSTRAINT fk_invoice_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_invoice_title_type CHECK (title_type IN ('personal', 'company')),
  CONSTRAINT chk_invoice_kind CHECK (invoice_kind IN ('electronic', 'paper')),
  CONSTRAINT chk_invoice_status CHECK (status IN ('applied', 'issued', 'mailed', 'void', 'failed'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '发票表';

-- 业务约束（§6.20）：不选发票时不建记录（前端 none 是选项不是数据）；pending_pay 允许填票，closed 订单不可开票；
--   抬头与税号变更需撤回重开，不做原地改写。
-- 注：§6.20 表格把 order_id 外键写作 ON DELETE CASCADE，本脚本实现为 RESTRICT——订单是财务凭证的上游，
--   删除订单前必须先归档/作废发票，不能级联静默删票。
-- ORDER_MAIN.invoice_id 与本表 order_id 互为引用，只在 INVOICE 侧建物理外键，另一侧留逻辑引用。

-- =============================================================
-- 初始化数据
-- =============================================================

-- 商品分类（§6.1 + §7.3 要求 6 个一级 + 28 个叶子）
--   一级取 §1.8 / §0.2 的五个 CategoryKey（养生茶饮、药食同源、艾灸理疗、滋补膏粉、智能监测），
--   另补一行"其他"承接前端"睡眠 · 情绪""运动 · 太极器械"两组里无法归入五类的叶子；
--   二级叶子名逐字取自 frontend/src/api/shop.ts:48-119（含 hot 标记）。
--   注意：一级/二级归属为运营初判，需人工复核（同一叶子在导航里挂在带"·"的分组标题下，
--   该标题是导航文案不是分类名，见 §6.1 业务约束）。
--   id 显式给出，便于 PRODUCT.category_id 与 COUPON.scope_ids 可预期引用；新增行请沿用
--   一级 1~6、二级 父 id × 100 + 序号 的编号段。
INSERT INTO PRODUCT_CATEGORY (id, parent_id, name, icon, level, is_hot, sort_order) VALUES
  (1, NULL, '养生茶饮', 'tea-hot', 1, 0, 10),
  (2, NULL, '药食同源', 'leaf', 1, 0, 20),
  (3, NULL, '艾灸理疗', 'flame', 1, 0, 30),
  (4, NULL, '滋补膏粉', 'tea-hot', 1, 0, 40),
  (5, NULL, '智能监测', 'activity', 1, 0, 50),
  (6, NULL, '其他', NULL, 1, 0, 90),
  (101, 1, '陈皮普洱', NULL, 2, 1, 1),
  (102, 1, '玫瑰花冠茶', NULL, 2, 0, 2),
  (103, 1, '酸枣仁百合茶', NULL, 2, 1, 3),
  (111, 2, '中宁枸杞', NULL, 2, 1, 1),
  (112, 2, '长白山黄芪', NULL, 2, 0, 2),
  (113, 2, '芡实薏米', NULL, 2, 0, 3),
  (114, 2, '茯苓块', NULL, 2, 0, 4),
  (115, 2, '桑葚干', NULL, 2, 0, 5),
  (121, 3, '艾草足浴包', NULL, 2, 1, 1),
  (122, 3, '随身灸盒', NULL, 2, 0, 2),
  (123, 3, '蕲艾条', NULL, 2, 0, 3),
  (124, 3, '肩颈热敷贴', NULL, 2, 0, 4),
  (125, 3, '经络按摩梳', NULL, 2, 0, 5),
  (131, 4, '秋梨膏', NULL, 2, 0, 1),
  (132, 4, '玉竹生津膏', NULL, 2, 0, 2),
  (133, 4, '酸枣仁膏', NULL, 2, 0, 3),
  (141, 5, '上臂式血压计', NULL, 2, 1, 1),
  (142, 5, '体脂秤', NULL, 2, 0, 2),
  (143, 5, '血氧仪', NULL, 2, 0, 3),
  (144, 5, '血糖试纸', NULL, 2, 0, 4),
  (145, 5, '健康手表', NULL, 2, 0, 5),
  (151, 6, '沉香香插', NULL, 2, 0, 1),
  (152, 6, '重力眼罩', NULL, 2, 0, 2),
  (153, 6, '白噪音机', NULL, 2, 0, 3),
  (154, 6, '八段锦教学卡', NULL, 2, 0, 4),
  (155, 6, '筋膜球', NULL, 2, 0, 5),
  (156, 6, '太极服', NULL, 2, 0, 6),
  (157, 6, '握力器', NULL, 2, 0, 7);

-- 自营店铺 1 行（§6.2 + §7.3；名称、简介、资质、公告取自 frontend/src/api/shop.ts:607-611）
--   follower_count 置 0，真实关注数由 USER_FOLLOW 维护；positive_rate 用默认值，真实好评率由评价回写。
INSERT INTO SHOP (id, shop_no, shop_name, display_name, shop_type, brand_name, tagline, place,
                  since_year, follower_count, positive_rate, ship_hours, qualifications, notices, status) VALUES
  (1, 'SHOP-HW-SELF-0001', '海屋严选', '海屋严选自营店', 'self', '海屋严选',
   '自建溯源，批次检验报告随单', '浙江 杭州', 2021, 0, 100.00, 24,
   JSON_ARRAY(
     JSON_OBJECT('label', '营业执照', 'value', '杭州市场监管 · 长期'),
     JSON_OBJECT('label', '食品经营许可证', 'value', '有效期至 2029-06'),
     JSON_OBJECT('label', '第三方检测报告', 'value', '每批随单，最近一批 2026-09-28')
   ),
   JSON_ARRAY('自营仓发货，满 199 元包邮', '支持到货 30 天内质量换新'),
   'open');

-- 配送方式 3 行（§6.13 + §7.3；fee 与文案对应 Checkout.vue:76-78,361-373）
--   morning 的 slots 用 §6.13 给出的两档整点区间；前端当前展示的是"今日 18-20 时"一类中文文案
--   （Checkout.vue:77），落库后以本表配置为准，展示格式由服务端下发。
INSERT INTO DELIVERY_OPTION (id, option_code, name, fee_amount, free_threshold_amount, slots, remark, sort_order, status) VALUES
  (1, 'express', '普通快递', 0.00, NULL, NULL, '自营仓发出，勾选商品满 199 元包邮', 1, 'active'),
  (2, 'morning', '次晨达', 12.00, NULL, JSON_ARRAY('09:00-12:00', '14:00-18:00'), '下单次日送达，加价 12 元，两档时段任选', 2, 'active'),
  (3, 'pickup', '门店自提', 0.00, NULL, NULL, '到店出示取货码自提，不收运费', 3, 'active');

-- 优惠券 5 行（§6.12 + §7.3：门槛 100/150/300/500/800 满减券，券面取自 frontend/src/api/user.ts:191-197）
--   scope_type 依次取 all / category / shop / all / category；scope_ids 里
--   category 用 PRODUCT_CATEGORY.id（1 养生茶饮、5 智能监测），shop 用 SHOP.id = 1。
--   有效期统一用 fixed 固定期，区间整体落在 2026-10 之后（初始化当天 2026-10-10 处于有效期内、
--   valid_end_at 未过期），避免上线即全部失效。
INSERT INTO COUPON (id, coupon_code, title, description, coupon_type, threshold_amount, discount_amount,
                    scope_type, scope_ids, total_count, per_user_limit, valid_type,
                    valid_start_at, valid_end_at, status) VALUES
  (1, 'CP-ALL-100-20',   '新客首单',   '满 100 减 20，限一次',            'threshold_reduction', 100.00, 20.00, 'all',      NULL,          0,    1, 'fixed', '2026-10-01 00:00:00', '2026-12-31 23:59:59', 'active'),
  (2, 'CP-TEA-150-15',   '秋日茶饮券', '满 150 减 15，养生茶饮可用',      'threshold_reduction', 150.00, 15.00, 'category', JSON_ARRAY(1), 5000, 1, 'fixed', '2026-10-01 00:00:00', '2026-11-30 23:59:59', 'active'),
  (3, 'CP-SHOP-300-30',  '自营满减',   '满 300 减 30，自营仓商品可用',    'threshold_reduction', 300.00, 30.00, 'shop',     JSON_ARRAY(1), 0,    1, 'fixed', '2026-10-01 00:00:00', '2026-11-30 23:59:59', 'active'),
  (4, 'CP-ALL-500-50',   '会员生日券', '满 500 减 50，全站可用',          'threshold_reduction', 500.00, 50.00, 'all',      NULL,          0,    1, 'fixed', '2026-10-01 00:00:00', '2027-09-30 23:59:59', 'active'),
  (5, 'CP-DEV-800-78',   '设备补贴',   '满 800 减 78，智能监测类目可用',  'threshold_reduction', 800.00, 78.00, 'category', JSON_ARRAY(5), 1000, 1, 'fixed', '2026-10-01 00:00:00', '2027-01-31 23:59:59', 'active');

-- 评价印象词（§5.4 TAG 在社区模块建表，本文件按 §7.1 依赖顺序直接复用，不再各建标签表）
--   词面取自 frontend/src/api/shop.ts:698-701 与 ProductReviews.vue:66 的真实印象标签；
--   打标关系写 TARGET_TAG（tag_type = review、target_type = product_review），单评价上限 5 个。
INSERT INTO TAG (name, tag_type, use_count, is_system, status) VALUES
  ('品质稳定', 'review', 0, 1, 'active'),
  ('包装扎实', 'review', 0, 1, 'active'),
  ('效果可感', 'review', 0, 1, 'active'),
  ('物流快', 'review', 0, 1, 'active'),
  ('说明清楚', 'review', 0, 1, 'active'),
  ('有改进空间', 'review', 0, 1, 'active');

-- 演示业务数据不在本文件插入（§7.3 结尾说明）：
--   商品、PRODUCT_SKU、规格三件套、图集、体质选品与套组、运营位、促销、评价、
--   购物车、订单、支付、物流、售后、发票等样例数据由 haiwu-admin 或独立的 seed/ 脚本注入，
--   不进 mysql/init/，避免测试数据污染生产镜像。
--   依赖本文件的 seed 脚本建议顺序：PRODUCT（shop_id=1, category_id 取上面的编号段）
--   → PRODUCT_SPEC_GROUP/_VALUE（规格名取 api/shop.ts:443-550 的 规格/烘焙度/等级/配方/破壁率/版本/配件）
--   → PRODUCT_SKU（spec_combo_key 由规格值 ID 升序拼接）→ 其余表。

SET FOREIGN_KEY_CHECKS = 1;   -- 与 00_database.sql 的关闭语句配对（本文件是全库最后一个脚本）
