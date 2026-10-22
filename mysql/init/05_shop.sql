-- =============================================================
-- 海屋筹 数据库初始化 v1.5：商城模块（8 张表）
-- 依据: 数据库设计v1.5.md §6
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 01_user（USER/ADDRESS/SYS_CONFIG）；本文件是全库最后一个脚本
-- 与 v2 的差异（完整形态见 mysql/v2/05_shop.sql，29 张表）:
--   不建 PRODUCT_IMAGE            —— 图集折叠进 PRODUCT.gallery_json
--   不建 PRODUCT_SPEC_GROUP/_VALUE—— 规格目录折叠进 PRODUCT.spec_groups_json，
--                                    SKU 的 spec_value_ids 换成可读的 spec_path_json
--   不建 TAG / TARGET_TAG         —— 商品标签折叠进 PRODUCT.tag_names_json
--   不建 PRODUCT_REVIEW/_MEDIA    —— 评价整块降级，只保留聚合值（review_tags_json 等）
--   不建 CONSTITUTION_MATCH       —— 按体质选品折叠进 PRODUCT.matching_json
--   不建 CONSTITUTION_KIT/_ITEM、BANNER、HOME_QUICK_ENTRY、HOME_FLOOR、PROMOTION
--   不建 COUPON / USER_COUPON     —— 券整块降级，可用券接口返回空数组
--   不建 DELIVERY_OPTION          —— 配送方式与加价走 SYS_CONFIG
--   不建 ORDER_TIMELINE           —— 时间轴折叠进 ORDER_MAIN.timeline_json
--   不建 SHIPMENT / SHIPMENT_TRACE—— 物流折叠进 ORDER_MAIN.express_* + express_tracks_json
--   不建 INVOICE                  —— 发票折叠进 ORDER_MAIN.invoice_* 三列（只留申请意图，不开票）
--   不建 AFTER_SALE               —— 售后整块降级，接口返回 8201
--   不建 PRODUCT_STOCK_LOG        —— 库存流水待 v2，本期只保留 stock 聚合列
-- 约定: 1) 金额 decimal(12,2)；状态机 varchar + CHECK，取值与 §1.8 逐字一致
--       2) 每表带 created_at / updated_at；内容型表（PRODUCT）额外带 deleted_at 软删除
--       3) 表名不使用 MySQL 保留字；不加反引号
--       4) `*_file_id` 全部逻辑引用 file-service，永不建物理外键（§1.3）
--       5) 商品、SKU、订单等演示业务数据不在本文件插入，见文末说明（§7.2）
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，
-- 00_database.sql 的 SET NAMES 不会带到本文件，必须各自声明，否则中文字面量按 latin1 双重编码
SET NAMES utf8mb4;
USE haiwu_shop;

-- -------------------------------------------------------------
-- 6.1 PRODUCT_CATEGORY 商品分类表（两级树，与 v2 §6.1 逐列一致）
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

-- 说明：唯一索引把 NULL 视为互不相等，顶级分类同名不被本索引拦住，顶级唯一性由服务层校验；
--   删一级分类级联删二级分类，但分类下有商品时被 PRODUCT.category_id 的 RESTRICT 挡住，需先迁移商品。
-- 业务约束（§6.1）：前端 6 个一级分组名带"·"（如 `养生茶饮 · 滋补膏粉`）是导航标题，不等于分类名；
--   导航分组在 v1.5 由 SYS_CONFIG.home_config_json 承载（HOME_FLOOR / HOME_QUICK_ENTRY 未建表）。

-- -------------------------------------------------------------
-- 6.2 SHOP 店铺表（与 v2 §6.2 逐列一致）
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
  follower_count      int            NOT NULL DEFAULT 0 COMMENT '关注数；v1.5 无 USER_FOLLOW 表，本列恒为 0，升 v2 后由 target_type=shop 的行回填',
  positive_rate       decimal(5, 2)  NOT NULL DEFAULT 100.00 COMMENT '好评率 0~100，两位小数；v1.5 无评价表，由运营导入',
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
--   本期只有一个自营主体；店铺「关注」按钮在 v1.5 走降级返回 8202（§0.5）。

-- -------------------------------------------------------------
-- 6.3 PRODUCT 商品表
--     v1.5 比 v2 多五个 JSON 列，顶替图集/规格/标签/评价/体质选品五组表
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
  stock               int            NOT NULL DEFAULT 0 COMMENT '总库存 = SUM(SKU stock)；v1.5 无库存流水表，由商品服务在 SKU 变更时重算',
  sold_count          int            NOT NULL DEFAULT 0 COMMENT '已售，前端 sold',
  rating              decimal(3, 2)  NULL COMMENT '评分均值（非整数），前端 rating；v1.5 无评价表，由运营导入或活动回写',
  review_count        int            NOT NULL DEFAULT 0 COMMENT '评价数；v1.5 无 PRODUCT_REVIEW 表，本列由运营导入，不做实时聚合',
  positive_rate       decimal(5, 2)  NULL COMMENT '好评率 0~100，前端 positiveRate；同上，运营导入',
  main_image_file_id  bigint         NULL COMMENT '主图文件 ID，逻辑引用 file-service（与 gallery_json 首元素同步）',
  image_alt           varchar(255)   NULL COMMENT '主图 alt 文案，前端 imageAlt 无障碍要求',
  gallery_json        json           NULL COMMENT '图集整块 [{"fileId","alt","imageType","width","height","sortOrder"}]，代 PRODUCT_IMAGE；首元素为主图，与 main_image_file_id 同步；前端 tall 由首图宽高比派生不入库；v2 拆表后此列删除',
  spec_groups_json    json           NULL COMMENT '规格目录 [{"name","hint","values":[{"name","priceDelta","stock"}]}]，代 PRODUCT_SPEC_GROUP/_VALUE；只供商详渲染，真实价格与库存以 PRODUCT_SKU 行为准；v2 拆表后此列删除',
  tag_names_json      json           NULL COMMENT '商品标签名数组 ["养肝明目"]，代 TAG/TARGET_TAG（tag_type=product）；v2 拆表后此列删除',
  review_tags_json    json           NULL COMMENT '评价印象词 [{"name","count","sentiment"}]，代 PRODUCT_REVIEW 聚合；v1.5 无评价明细，整页走空分页（§0.5）',
  matching_json       json           NULL COMMENT '按体质选品 [{"constitution","line","score"}]，代 CONSTITUTION_MATCH；constitution 取值以 §1.9 九体质常量为限；v2 拆表后此列删除',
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

-- 业务约束（§6.2）：price/stock 是 SKU 聚合的冗余列，写入只能通过商品服务，禁止直接 UPDATE。
--   按标签筛选（ProductList.vue）在 v1.5 用 JSON 包含匹配，量大时需升级到 v2 的 TARGET_TAG（§9.1）。

-- -------------------------------------------------------------
-- 6.4 PRODUCT_SKU 商品 SKU 表
--     与 v2 §6.5 唯一差别：spec_value_ids 换成 spec_path_json（规格值表未建，ID 无处可指）
-- -------------------------------------------------------------
CREATE TABLE PRODUCT_SKU (
  id              bigint         NOT NULL AUTO_INCREMENT COMMENT 'SKU 主键',
  product_id      bigint         NOT NULL COMMENT '所属商品',
  sku_code        varchar(64)    NOT NULL COMMENT 'SKU 编码，前端已用 sku-chenpu 这类可读码，落库保留业务可读前缀',
  sku_name        varchar(128)   NULL COMMENT 'SKU 名称',
  spec_text       varchar(255)   NOT NULL COMMENT '规格组合可读文本，用 ` · ` 连接（前端 CartLine.specs、OrderItem.specs）',
  spec_path_json  json           NOT NULL COMMENT '可读规格路径 ["规格:180g×2罐","烘焙度:中度"]，代 spec_value_ids（规格值表在 v1.5 不存在）；升 v2 时由 PRODUCT_SPEC_VALUE 反查 ID 回填 spec_value_ids',
  spec_combo_key  varchar(255)   NOT NULL COMMENT '规格路径升序拼接的组合串（如 烘焙度:中度|规格:180g×2罐），JSON 列无法建唯一索引，本列用于数据库级组合唯一性兜底（§6.4）',
  price           decimal(12, 2) NOT NULL COMMENT '实际售价 = 商品基准价 + 各 price_delta 之和，冗余存最终值',
  market_price    decimal(12, 2) NULL COMMENT '该规格划线价',
  stock           int            NOT NULL DEFAULT 0 COMMENT '可售库存，下单扣减的唯一权威行',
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

-- 业务约束（§6.4）：一个商品的 SKU 是其启用规格组合的子集，组合唯一性由服务层校验、uk_product_combo 数据库级兜底；
--   前端"规格切换 → 单价变化 → 库存/缺货态"三处联动全部由 SKU 行提供：
--   unitPrice = SKU.price，delta = SKU.price - PRODUCT.price，saving = list_price - price；
--   商品无规格时也必须有一条 spec_text='默认规格' 的 SKU（数据一致性优先于"看起来多余"）。

-- -------------------------------------------------------------
-- 6.5 CART_ITEM 购物车表（与 v2 §6.11 逐列一致）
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
  CONSTRAINT chk_cart_item_quantity CHECK (quantity BETWEEN 1 AND 999),
  CONSTRAINT chk_cart_item_checked CHECK (checked IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '购物车表';

-- 业务约束（§6.2）：加购走 INSERT ... ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity)；
--   行数上限 SYS_CONFIG.cart_max_lines；未登录购物车存前端本地，登录后合并（冲突取数量相加）；
--   前端金额全部为客户端计算（stores/cart.ts:24-66），落库后服务端必须在结算预览接口重算并返回，以服务端结果为准。
-- FK(同库可放开): ALTER TABLE CART_ITEM
--   ADD CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE RESTRICT,
--   ADD CONSTRAINT fk_cart_item_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE RESTRICT;   -- 与 v2 一致，本期保持逻辑引用便于拆库

-- -------------------------------------------------------------
-- 6.6 ORDER_MAIN 订单主表
--     与 v2 §6.14 差别：去掉券/发票/评价五列，时间轴·物流·发票折成本表列
-- -------------------------------------------------------------
CREATE TABLE ORDER_MAIN (
  id                    bigint         NOT NULL AUTO_INCREMENT COMMENT '订单主键',
  order_no              varchar(32)    NOT NULL COMMENT '订单号，前缀 HW + 时间 + 6 位序列（§1.7，不能只靠时间保证唯一）',
  parent_order_no       varchar(32)    NULL COMMENT '拆单父单号，多店铺拆单用',
  user_id               bigint         NOT NULL COMMENT '下单人',
  shop_id               bigint         NOT NULL COMMENT '店铺（拆单后一单店铺一主单）',
  status                varchar(24)    NOT NULL DEFAULT 'pending_pay' COMMENT 'pending_pay/pending_ship/pending_recv/completed/closed（types/user.ts:1-6）',
  goods_amount          decimal(12, 2) NOT NULL COMMENT '商品总额（v1 total_amount 改名，语义明确）',
  discount_amount       decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '优惠合计；v1.5 无券与活动，本列恒为 0，升 v2 后变真实值',
  point_deduct_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '积分抵扣金额（Checkout.vue:119-122），v1.5 唯一真实优惠',
  used_points           int            NOT NULL DEFAULT 0 COMMENT '使用积分数',
  freight_amount        decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '运费，由 SYS_CONFIG.free_shipping_threshold / base_freight_amount / delivery_morning_extra_fee 算出',
  pay_amount            decimal(12, 2) NOT NULL COMMENT '应付金额 = goods_amount - discount_amount - point_deduct_amount + freight_amount',
  refunded_amount       decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '已退金额；v1.5 无售后表，只由人工全额退款留痕',
  delivery_type         varchar(16)    NOT NULL DEFAULT 'express' COMMENT 'express/morning/pickup（Checkout.vue:76-78）',
  delivery_slot         varchar(64)    NULL COMMENT '选定时段；v1.5 无 DELIVERY_OPTION 表，取值由服务层按常量校验',
  receiver_name         varchar(64)    NOT NULL COMMENT '收货人姓名快照',
  receiver_phone        varchar(20)    NOT NULL COMMENT '收货人电话快照',
  receiver_region_text  varchar(255)   NOT NULL COMMENT '地区文本快照（前端 addressSummary 的组成部分）',
  receiver_detail       varchar(255)   NOT NULL COMMENT '详细地址快照',
  address_id            bigint         NULL COMMENT '来源地址 ID，逻辑引用 ADDRESS(id)（跨模块，仅溯源不参与展示）',
  remark                varchar(60)    NULL COMMENT '买家备注，上限 60 字（Checkout.vue 校验），可改（OrderDetail.vue:50-63）',
  timeline_json         json           NOT NULL COMMENT '订单节点整块 [{"nodeCode","nodeLabel","happenedAt","isDone","operatorType","sortOrder","remark"}]，代 ORDER_TIMELINE；nodeCode 取值沿用 v2 §1.8 十二值不得改动；同 nodeCode 幂等只更新不追加；前端 currentIdx 取 isDone=true 的最大 sortOrder；v2 拆表后此列删除',
  express_company       varchar(64)    NULL COMMENT '物流公司，代 SHIPMENT.company；v1.5 一单一条发货信息',
  express_no            varchar(64)    NULL COMMENT '运单号，代 SHIPMENT.express_no',
  express_state         varchar(24)    NULL COMMENT '物流状态 accepted/transporting/delivering/signed 等，前端可读文本，服务层校验',
  express_eta           varchar(64)    NULL COMMENT '预计送达时间可读文本，前端 express.eta',
  express_tracks_json   json           NULL COMMENT '物流轨迹整块 [{"time","label","city"}]，代 SHIPMENT_TRACE；v2 拆表后此列删除',
  invoice_title_type    varchar(16)    NULL COMMENT '发票抬头类型 personal/company（Checkout.vue:82-83），代 INVOICE.title_type',
  invoice_title         varchar(128)   NULL COMMENT '发票抬头快照，代 INVOICE.title',
  invoice_tax_no        varchar(32)    NULL COMMENT '税号，代 INVOICE.tax_no；v1.5 只记录开票意图，不开票（返回 8201 类降级）',
  pay_method            varchar(24)    NULL COMMENT '实际支付方式快照，冗余自 PAYMENT.pay_type',
  pay_deadline_at       datetime       NULL COMMENT '支付截止时间，超时置 closed 并释放库存',
  cancel_type           varchar(16)    NULL COMMENT '关闭原因类型 user/timeout/admin（UserOrders.vue:52-71）',
  cancel_reason         varchar(255)   NULL COMMENT '关闭原因文本',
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
  KEY idx_express_no (express_no),
  CONSTRAINT fk_order_main_shop FOREIGN KEY (shop_id) REFERENCES SHOP (id) ON DELETE RESTRICT,
  CONSTRAINT chk_order_main_status CHECK (status IN ('pending_pay', 'pending_ship', 'pending_recv', 'completed', 'closed')),
  CONSTRAINT chk_order_main_delivery_type CHECK (delivery_type IN ('express', 'morning', 'pickup')),
  CONSTRAINT chk_order_main_invoice_title_type CHECK (invoice_title_type IN ('personal', 'company') OR invoice_title_type IS NULL),
  CONSTRAINT chk_order_main_cancel_type CHECK (cancel_type IN ('user', 'timeout', 'admin') OR cancel_type IS NULL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单主表';

-- 业务约束（§6.2）：金额恒等式由服务层与定时对账双重校验
--   pay_amount = goods_amount - discount_amount - point_deduct_amount + freight_amount（v1.5 discount_amount 恒 0）
--   快照不可变：receiver_* 与 invoice_* 三列写入后不再更新；状态流转
--   pending_pay →（支付成功）→ pending_ship →（发货）→ pending_recv →（确认收货）→ completed，
--   pending_pay →（用户取消/超时）→ closed，pending_ship →（未发货整单退款）→ closed；
--   pay_deadline_at 由 SYS_CONFIG.order_hold_minutes 得出，超时任务置 closed 并回补库存、回退积分；
--   前端 Order.invoice 字符串由 invoice_title_type + invoice_title 拼接生成（v2 改由 INVOICE 表提供）。
-- FK(跨模块): ALTER TABLE ORDER_MAIN ADD CONSTRAINT fk_order_main_address FOREIGN KEY (address_id) REFERENCES ADDRESS (id) ON DELETE SET NULL;   -- 同库可放开，本期只留列

-- -------------------------------------------------------------
-- 6.7 ORDER_ITEM 订单项表
--     与 v2 §6.15 差别：去掉 after_sale_status 与 reviewed 两列（售后与评价表未建）
-- -------------------------------------------------------------
CREATE TABLE ORDER_ITEM (
  id                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id          bigint         NOT NULL COMMENT '所属订单',
  product_id        bigint         NOT NULL COMMENT '商品 ID（RESTRICT，被统计与复盘引用的记录禁止级联删）',
  product_name      varchar(128)   NOT NULL COMMENT '商品名称快照',
  sku_id            bigint         NOT NULL COMMENT '规格快照 ID，逻辑引用 PRODUCT_SKU(id)（v1 只有 product_id）',
  sku_code          varchar(64)    NULL COMMENT 'SKU 编码快照',
  spec_text         varchar(255)   NOT NULL COMMENT '规格文本快照（前端 OrderItem.specs）',
  cover_file_id     bigint         NULL COMMENT '封面快照文件 ID，逻辑引用 file-service（URL 由 file-service 签发）',
  image_alt         varchar(255)   NULL COMMENT '图片 alt（前端 OrderItem.imageAlt）',
  category_id       bigint         NULL COMMENT '分类快照，用于按类目统计',
  price             decimal(12, 2) NOT NULL COMMENT '下单时原价快照（v1 price 保留）',
  unit_price        decimal(12, 2) NOT NULL COMMENT '成交单价（活动后单价）',
  quantity          int            NOT NULL COMMENT '购买数量',
  subtotal          decimal(12, 2) NOT NULL COMMENT '小计金额 = price × quantity（v1 已存，前端不算）',
  discount_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '分摊到行的优惠；v1.5 恒为 0',
  pay_amount        decimal(12, 2) NOT NULL COMMENT '行实付 = unit_price*quantity - discount_amount',
  refunded_amount   decimal(12, 2) NOT NULL DEFAULT 0 COMMENT '已退金额，人工退款按行留痕',
  created_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_order_id (order_id),
  KEY idx_product_time (product_id, created_at),
  KEY idx_sku_id (sku_id),
  KEY idx_category_id (category_id),
  CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES ORDER_MAIN (id) ON DELETE CASCADE,
  CONSTRAINT fk_order_item_product FOREIGN KEY (product_id) REFERENCES PRODUCT (id) ON DELETE RESTRICT,
  CONSTRAINT fk_order_item_category FOREIGN KEY (category_id) REFERENCES PRODUCT_CATEGORY (id) ON DELETE RESTRICT,
  CONSTRAINT chk_order_item_quantity CHECK (quantity BETWEEN 1 AND 999)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单项表';

-- 业务约束（§6.2）：SUM(pay_amount) + SUM(运费分摊) = ORDER_MAIN.pay_amount，优惠按行分摊保证尾差进最后一行。
-- FK(同库可放开): ALTER TABLE ORDER_ITEM ADD CONSTRAINT fk_order_item_sku FOREIGN KEY (sku_id) REFERENCES PRODUCT_SKU (id) ON DELETE RESTRICT;

-- -------------------------------------------------------------
-- 6.8 PAYMENT 支付记录表（与 v2 §6.17 逐列一致）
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
  status             varchar(24)    NOT NULL DEFAULT 'pending' COMMENT 'pending/success/failed/closed/partially_refunded/refunded（§1.8）',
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

-- 业务约束（§6.2）：回调必须幂等（uk_out_trade_no + 状态机校验）；退款不改写原记录、只累加 refund_amount
--   并置 partially_refunded / refunded；v1.5 无 AFTER_SALE 表，退款明细只在 ORDER_MAIN / ORDER_ITEM 的
--   refunded_amount 上留痕；本期一个订单一条支付主记录，失败尝试的多次支付日志表列为后期。

-- =============================================================
-- 初始化数据（§7.2：分类 34 行 + 自营店铺 1 行，缺一不可）
-- =============================================================

-- 商品分类 6 一级 + 28 二级（§6.1 + §7.2；取自 frontend/src/api/shop.ts:48-119 的 categoryTree）
--   id 显式给出，便于 PRODUCT.category_id 与 JSON 列里的 productId 可预期引用；新增行请沿用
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

-- 自营店铺 1 行（§6.2 + §7.2；名称、简介、资质、公告取自 frontend/src/api/shop.ts:607-611）
--   follower_count 恒 0（USER_FOLLOW 未建），positive_rate 用默认值（评价表未建），升 v2 后由真实数据回填。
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

-- 配送方式在 v1.5 不建 DELIVERY_OPTION 表，改由 SYS_CONFIG 三键承载（见 01_user.sql）：
--   express  普通快递  fee 0（满 free_shipping_threshold=199 包邮，否则 base_freight_amount=8）
--   morning  次晨达    在 express 基础上加收 delivery_morning_extra_fee=12
--   pickup   门店自提  fee 0
--   文案对应 Checkout.vue:76-78；升 v2 时按 mysql/v2/05_shop.sql §6.13 建表并插入三行。

-- =============================================================
-- 说明
-- =============================================================
-- 1) 演示商品、SKU、购物车、订单、支付样例数据由 seed 脚本注入，不进 mysql/init/（§7.2）。
-- 2) 后期建表清单（本文件不建，见 mysql/v2/05_shop.sql 与 数据库设计v1.5.md §9.1）：
--    PRODUCT_STOCK_LOG、PRODUCT_IMAGE、PRODUCT_SPEC_GROUP、PRODUCT_SPEC_VALUE、CONSTITUTION_MATCH、
--    CONSTITUTION_KIT、CONSTITUTION_KIT_ITEM、BANNER、HOME_QUICK_ENTRY、HOME_FLOOR、PROMOTION、
--    PRODUCT_REVIEW、REVIEW_MEDIA、COUPON、USER_COUPON、DELIVERY_OPTION、ORDER_TIMELINE、
--    SHIPMENT、SHIPMENT_TRACE、AFTER_SALE、INVOICE。
