-- =============================================================
-- 海屋筹 数据库初始化：用户与权限模块（15 张表）
-- 依据: 数据库设计v2.md §2
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 无（本文件是全库第一个业务脚本）
-- 约定: 1) 金额 decimal(12,2)；状态机 varchar + CHECK，取值与前端/接口字符串一致
--       2) 每表带 created_at / updated_at；内容型表额外带 deleted_at 软删除
--       3) 表名不使用 MySQL 保留字；不加反引号，字段/表名如需转义由工具统一处理
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，必须各自声明字符集
SET NAMES utf8mb4;
USE haiwu_health;

-- -------------------------------------------------------------
-- 2.1 USER 用户表
-- -------------------------------------------------------------
CREATE TABLE USER (
  id              bigint       NOT NULL AUTO_INCREMENT COMMENT '用户主键',
  username        varchar(64)  NULL COMMENT '用户名，可空（纯验证码注册用户）',
  nickname        varchar(64)  NOT NULL COMMENT '昵称，个人中心与帖子/评价署名',
  phone           varchar(20)  NULL COMMENT '手机号，主登录凭证，展示时脱敏',
  email           varchar(128) NULL COMMENT '邮箱',
  password_hash   varchar(255) NULL COMMENT 'bcrypt/Argon2 哈希，禁止明文；验证码用户可为 NULL',
  avatar_file_id  bigint       NULL COMMENT '头像文件 ID，逻辑指向 file-service',
  gender          tinyint      NOT NULL DEFAULT 0 COMMENT '0 未知 1 男 2 女',
  birth_date      date         NULL COMMENT '出生日期，年龄由此推算',
  points          int          NOT NULL DEFAULT 0 COMMENT '可用积分，可被下单抵扣扣减',
  growth_value    int          NOT NULL DEFAULT 0 COMMENT '成长值，只增不减，用于判级',
  level_code      varchar(32)  NULL COMMENT '当前会员等级编码，冗余自 MEMBER_LEVEL',
  register_source varchar(16)  NOT NULL DEFAULT 'app' COMMENT '注册来源 app/h5/miniapp/admin',
  status          tinyint      NOT NULL DEFAULT 1 COMMENT '状态 0 禁用 1 正常',
  last_login_at   datetime     NULL COMMENT '最近登录时间',
  created_at      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at      datetime     NULL COMMENT '注销/软删除时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  UNIQUE KEY uk_phone (phone),
  UNIQUE KEY uk_email (email),
  KEY idx_status (status),
  KEY idx_level_code (level_code),
  CONSTRAINT chk_user_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_user_status CHECK (status IN (0, 1)),
  CONSTRAINT chk_user_points CHECK (points >= 0),
  CONSTRAINT chk_user_growth CHECK (growth_value >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户表';

-- -------------------------------------------------------------
-- 2.2 ROLE 角色表
-- -------------------------------------------------------------
CREATE TABLE ROLE (
  id         bigint      NOT NULL AUTO_INCREMENT COMMENT '角色主键',
  role_name  varchar(64) NOT NULL COMMENT '角色名称',
  role_code  varchar(64) NOT NULL COMMENT '角色编码 USER/EXPERT/OPERATION/ADMIN',
  remark     varchar(255) NULL COMMENT '说明',
  status     tinyint     NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
  created_at datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code),
  CONSTRAINT chk_role_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色表';

-- -------------------------------------------------------------
-- 2.2 ACCESS 权限/资源表（自关联树）
-- -------------------------------------------------------------
CREATE TABLE ACCESS (
  id         bigint       NOT NULL AUTO_INCREMENT COMMENT '权限主键',
  parent_id  bigint       NULL COMMENT '父权限 ID，顶级为 NULL',
  name       varchar(64)  NOT NULL COMMENT '权限名称',
  code       varchar(128) NOT NULL COMMENT '权限编码 模块:资源:动作，如 health:record:view',
  access_type varchar(20) NOT NULL COMMENT '类型 menu/button/api（type 为可读性差的通用词，v2 显式命名）',
  path       varchar(255) NULL COMMENT '前端路由或接口路径',
  method     varchar(10)  NULL COMMENT 'HTTP 方法 GET/POST/PUT/DELETE',
  icon       varchar(64)  NULL COMMENT '菜单图标名',
  sort_order int          NOT NULL DEFAULT 0 COMMENT '同级排序',
  status     tinyint      NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
  created_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_code (code),
  KEY idx_parent_id (parent_id),
  KEY idx_access_type (access_type),
  CONSTRAINT fk_access_parent FOREIGN KEY (parent_id) REFERENCES ACCESS (id) ON DELETE RESTRICT,
  CONSTRAINT chk_access_type CHECK (access_type IN ('menu', 'button', 'api')),
  CONSTRAINT chk_access_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '权限资源表';

-- -------------------------------------------------------------
-- 2.2 USER_ROLE 用户-角色关联表
-- -------------------------------------------------------------
CREATE TABLE USER_ROLE (
  id         bigint   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id    bigint   NOT NULL COMMENT '用户 ID',
  role_id    bigint   NOT NULL COMMENT '角色 ID',
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_role (user_id, role_id),
  KEY idx_role_id (role_id),
  CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES ROLE (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户角色关联表';

-- -------------------------------------------------------------
-- 2.2 ROLE_ACCESS 角色-权限关联表
-- -------------------------------------------------------------
CREATE TABLE ROLE_ACCESS (
  id         bigint   NOT NULL AUTO_INCREMENT COMMENT '主键',
  role_id    bigint   NOT NULL COMMENT '角色 ID',
  access_id  bigint   NOT NULL COMMENT '权限 ID',
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_access (role_id, access_id),
  KEY idx_access_id (access_id),
  CONSTRAINT fk_role_access_role FOREIGN KEY (role_id) REFERENCES ROLE (id) ON DELETE CASCADE,
  CONSTRAINT fk_role_access_access FOREIGN KEY (access_id) REFERENCES ACCESS (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色权限关联表';

-- -------------------------------------------------------------
-- 2.4 REGION 地区字典表（省市区街四级）
-- -------------------------------------------------------------
CREATE TABLE REGION (
  id         bigint       NOT NULL AUTO_INCREMENT COMMENT '地区主键',
  parent_id  bigint       NULL COMMENT '上级地区 ID，顶级为 NULL',
  name       varchar(64)  NOT NULL COMMENT '地区名称',
  short_name varchar(32)  NULL COMMENT '简称',
  full_name  varchar(255) NOT NULL COMMENT '上级名称拼接结果，如 浙江省 杭州市 西湖区',
  code       varchar(20)  NOT NULL COMMENT '国家行政区划代码',
  region_level tinyint    NOT NULL COMMENT '层级 1 省 2 市 3 区县 4 街道镇',
  path       varchar(255) NOT NULL COMMENT '祖先 ID 链，形如 /13/1301/130106/',
  sort_order int          NOT NULL DEFAULT 0 COMMENT '排序',
  created_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_code (code),
  KEY idx_parent_id (parent_id),
  KEY idx_level (region_level),
  KEY idx_path (path(64)),
  CONSTRAINT fk_region_parent FOREIGN KEY (parent_id) REFERENCES REGION (id) ON DELETE RESTRICT,
  CONSTRAINT chk_region_level CHECK (region_level IN (1, 2, 3, 4))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '地区字典表';

-- -------------------------------------------------------------
-- 2.3 ADDRESS 收货地址表
-- -------------------------------------------------------------
CREATE TABLE ADDRESS (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '地址主键',
  user_id      bigint       NOT NULL COMMENT '所属用户',
  region_id    bigint       NOT NULL COMMENT '最末级行政区',
  receiver     varchar(64)  NOT NULL COMMENT '收货人姓名，服务层限 20 字',
  phone        varchar(20)  NOT NULL COMMENT '收货人电话',
  detail       varchar(255) NOT NULL COMMENT '详细地址，服务层要求 >= 5 字',
  postcode     varchar(12)  NULL COMMENT '邮编',
  address_tag  varchar(16)  NULL COMMENT '地址标签 家/公司/父母 或自定义（tag 与列语义混淆，v2 加前缀）',
  is_default   tinyint      NOT NULL DEFAULT 0 COMMENT '是否默认地址 0 否 1 是',
  default_uk   bigint GENERATED ALWAYS AS (IF(is_default = 1, user_id, NULL)) STORED COMMENT '生成列：默认地址唯一性载体',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted_at   datetime     NULL COMMENT '软删除时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_default_per_user (default_uk),
  KEY idx_user_id (user_id),
  KEY idx_region_id (region_id),
  KEY idx_user_default (user_id, is_default),
  CONSTRAINT fk_address_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT fk_address_region FOREIGN KEY (region_id) REFERENCES REGION (id) ON DELETE RESTRICT,
  CONSTRAINT chk_address_default CHECK (is_default IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '收货地址表';

-- -------------------------------------------------------------
-- 2.5 VERIFICATION_CODE 验证码表
-- -------------------------------------------------------------
CREATE TABLE VERIFICATION_CODE (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  target       varchar(64)  NOT NULL COMMENT '手机号或邮箱',
  scene        varchar(32)  NOT NULL COMMENT '场景 login/register/reset_password/bind_phone/delete_account',
  code_hash    varchar(255) NOT NULL COMMENT '验证码哈希，禁止明文',
  code_text    varchar(10)  NULL COMMENT '仅 dev/test 写入便于联调，生产必须 NULL',
  status       varchar(16)  NOT NULL DEFAULT 'sent' COMMENT 'sent/verified/expired/used',
  attempts     tinyint      NOT NULL DEFAULT 0 COMMENT '已校验次数',
  max_attempts tinyint      NOT NULL DEFAULT 5 COMMENT '次数上限',
  send_ip      varchar(45)  NULL COMMENT '发送来源 IP',
  expires_at   datetime     NOT NULL COMMENT '过期时间，建议 5 分钟',
  verified_at  datetime     NULL COMMENT '校验通过时间',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_target_scene_time (target, scene, created_at),
  KEY idx_status (status),
  CONSTRAINT chk_vcode_scene CHECK (scene IN ('login', 'register', 'reset_password', 'bind_phone', 'delete_account')),
  CONSTRAINT chk_vcode_status CHECK (status IN ('sent', 'verified', 'expired', 'used')),
  CONSTRAINT chk_vcode_attempts CHECK (attempts BETWEEN 0 AND 5)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '验证码表';

-- -------------------------------------------------------------
-- 2.6 USER_TOKEN 刷新令牌表
-- -------------------------------------------------------------
CREATE TABLE USER_TOKEN (
  id                 bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id            bigint       NOT NULL COMMENT '所属用户',
  refresh_token_hash varchar(128) NOT NULL COMMENT '刷新令牌摘要，access token 不落库',
  device_info        varchar(255) NULL COMMENT 'UA 摘要',
  ip                 varchar(45)  NULL COMMENT '签发 IP',
  expires_at         datetime     NOT NULL COMMENT '过期时间',
  revoked_at         datetime     NULL COMMENT '吊销/退出时间',
  last_used_at       datetime     NULL COMMENT '最近刷新时间',
  created_at         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at         datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_refresh_token_hash (refresh_token_hash),
  KEY idx_user_expires (user_id, expires_at),
  CONSTRAINT fk_user_token_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '刷新令牌与会话表';

-- -------------------------------------------------------------
-- 2.7 MEMBER_LEVEL 会员等级表
-- -------------------------------------------------------------
CREATE TABLE MEMBER_LEVEL (
  id               bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
  level_code       varchar(32) NOT NULL COMMENT '等级编码 BRONZE/SILVER/GOLD/PLATINUM',
  level_name       varchar(32) NOT NULL COMMENT '展示名，如 铜卡会员',
  growth_threshold int         NOT NULL DEFAULT 0 COMMENT '达标成长值',
  next_level_code  varchar(32) NULL COMMENT '下一级编码',
  perks            json        NULL COMMENT '权益文案数组',
  discount_rate    decimal(4, 2) NULL COMMENT '会员折扣，0.95 = 95 折，NULL 不打折',
  sort_order       int         NOT NULL DEFAULT 0 COMMENT '排序',
  status           tinyint     NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
  created_at       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_level_code (level_code),
  KEY idx_growth_threshold (growth_threshold),
  CONSTRAINT chk_member_level_threshold CHECK (growth_threshold >= 0),
  CONSTRAINT chk_member_level_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '会员等级表';

-- 回挂 USER.level_code 的外键（先建表后加，避免建表顺序依赖）
ALTER TABLE USER
  ADD CONSTRAINT fk_user_level FOREIGN KEY (level_code) REFERENCES MEMBER_LEVEL (level_code) ON DELETE SET NULL;

-- -------------------------------------------------------------
-- 2.8 USER_GROWTH_RECORD 积分与成长值流水表（只追加）
-- -------------------------------------------------------------
CREATE TABLE USER_GROWTH_RECORD (
  id              bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id         bigint       NOT NULL COMMENT '所属用户',
  record_type     varchar(32)  NOT NULL COMMENT 'order_pay/order_refund/after_sale/checkin/review/post_publish/points_deduct/expire/admin_adjust/level_up',
  points_change   int          NOT NULL COMMENT '积分变动，可为负',
  growth_change   int          NOT NULL DEFAULT 0 COMMENT '成长值变动，正常不为负',
  points_balance  int          NOT NULL COMMENT '变更后积分余额',
  ref_type        varchar(32)  NULL COMMENT '关联业务类型 order/after_sale/review/post',
  ref_id          bigint       NULL COMMENT '关联业务 ID',
  remark          varchar(255) NULL COMMENT '说明文案，直接用于前端流水',
  created_at      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '流水时间',
  updated_at      datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_created (user_id, created_at),
  KEY idx_ref (ref_type, ref_id),
  CONSTRAINT fk_growth_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_growth_type CHECK (record_type IN ('order_pay', 'order_refund', 'after_sale', 'checkin', 'review', 'post_publish', 'points_deduct', 'expire', 'admin_adjust', 'level_up'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '积分与成长值流水表';

-- -------------------------------------------------------------
-- 2.9 USER_CHECKIN 每日签到表
-- -------------------------------------------------------------
CREATE TABLE USER_CHECKIN (
  id               bigint   NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id          bigint   NOT NULL COMMENT '所属用户',
  checkin_date     date     NOT NULL COMMENT '签到日期',
  points_awarded   int      NOT NULL DEFAULT 0 COMMENT '本次获得积分',
  continuous_days  int      NOT NULL DEFAULT 1 COMMENT '连续签到天数',
  created_at       datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at       datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_date (user_id, checkin_date),
  KEY idx_user_id (user_id),
  CONSTRAINT fk_checkin_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_checkin_continuous CHECK (continuous_days >= 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '每日签到表';

-- -------------------------------------------------------------
-- 2.10 USER_DEVICE 绑定设备表
-- -------------------------------------------------------------
CREATE TABLE USER_DEVICE (
  id             bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id        bigint      NOT NULL COMMENT '所属用户',
  device_no      varchar(64) NOT NULL COMMENT '设备序列号',
  device_type    varchar(32) NOT NULL COMMENT 'bp_monitor/body_scale/sleep_band/glucose_meter/other',
  brand          varchar(64) NULL COMMENT '品牌，如 微衡',
  model          varchar(64) NULL COMMENT '型号，如 BP-320',
  bind_status    tinyint     NOT NULL DEFAULT 1 COMMENT '1 绑定中 0 已解绑',
  bound_at       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
  unbound_at     datetime    NULL COMMENT '解绑时间',
  last_sync_at   datetime    NULL COMMENT '最近同步时间',
  created_at     datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_no (device_no),
  KEY idx_user_bind (user_id, bind_status),
  CONSTRAINT fk_device_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_device_type CHECK (device_type IN ('bp_monitor', 'body_scale', 'sleep_band', 'glucose_meter', 'other')),
  CONSTRAINT chk_device_bind CHECK (bind_status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户绑定设备表';

-- -------------------------------------------------------------
-- 2.11 USER_NOTIFICATION 消息通知表
-- -------------------------------------------------------------
CREATE TABLE USER_NOTIFICATION (
  id         bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id    bigint       NOT NULL COMMENT '接收人',
  msg_type   varchar(16)  NOT NULL COMMENT 'system/order/logistics/follow_up/community/audit/marketing',
  title      varchar(128) NOT NULL COMMENT '标题',
  content    varchar(500) NOT NULL COMMENT '正文',
  ref_type   varchar(32)  NULL COMMENT 'order/post/report/plan',
  ref_id     bigint       NULL COMMENT '关联业务 ID',
  jump_path  varchar(255) NULL COMMENT '前端路由，如 /user/orders/123',
  read_at    datetime     NULL COMMENT '已读时间，NULL 表示未读',
  created_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_user_read (user_id, read_at),
  KEY idx_user_type_time (user_id, msg_type, created_at),
  CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES USER (id) ON DELETE CASCADE,
  CONSTRAINT chk_notification_type CHECK (msg_type IN ('system', 'order', 'logistics', 'follow_up', 'community', 'audit', 'marketing'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '消息通知表';

-- -------------------------------------------------------------
-- 2.12 SYS_CONFIG 业务阈值配置表
-- -------------------------------------------------------------
CREATE TABLE SYS_CONFIG (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  config_key   varchar(64)  NOT NULL COMMENT '配置键',
  config_value varchar(255) NOT NULL COMMENT '配置值，字符串存储',
  value_type   varchar(16)  NOT NULL DEFAULT 'string' COMMENT '解析类型 int/decimal/string/bool/json',
  unit         varchar(16)  NULL COMMENT '单位说明，如 元/件/分钟',
  name         varchar(64)  NOT NULL COMMENT '中文名',
  remark       varchar(255) NULL COMMENT '备注与前端出处',
  updated_by   bigint       NULL COMMENT '最后修改人',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_config_key (config_key),
  CONSTRAINT chk_config_value_type CHECK (value_type IN ('int', 'decimal', 'string', 'bool', 'json'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '业务阈值配置表';

-- =============================================================
-- 初始化数据
-- =============================================================

-- 角色（§2.2）
INSERT INTO ROLE (role_name, role_code, remark) VALUES
  ('普通用户', 'USER', '前台注册用户'),
  ('入驻专家', 'EXPERT', '可回答问答帖、被采纳最佳回答'),
  ('运营', 'OPERATION', '帖子与商品审核、运营位配置'),
  ('超级管理员', 'ADMIN', '全量权限');

-- 会员等级（§2.7，成长值门槛来自前端 api/user.ts:206-207）
INSERT INTO MEMBER_LEVEL (level_code, level_name, growth_threshold, next_level_code, perks, sort_order) VALUES
  ('BRONZE', '铜卡会员', 0, 'SILVER', JSON_ARRAY('生日礼券 1 张'), 1),
  ('SILVER', '银卡会员', 3000, 'GOLD', JSON_ARRAY('免运费 3 次/月', '随访提醒优先'), 2),
  ('GOLD', '金卡会员', 6000, NULL, JSON_ARRAY('免费体检 1 次/年', '专属健康管理师'), 3);

-- 业务阈值（§2.12，键名与前端常量一一对应）
INSERT INTO SYS_CONFIG (config_key, config_value, value_type, unit, name, remark) VALUES
  ('free_shipping_threshold', '199', 'decimal', '元', '包邮门槛', 'stores/cart.ts:26,52'),
  ('base_freight_amount', '8', 'decimal', '元', '基础运费', 'stores/cart.ts:52'),
  ('low_stock_threshold', '50', 'int', '件', '低库存提示阈值', '详情页 80 与购物车 50 不一致，统一为配置'),
  ('cart_max_lines', '50', 'int', '行', '购物车行数上限', ''),
  ('order_hold_minutes', '30', 'int', '分钟', '待支付订单保留时长', '超时置 closed 并释放库存'),
  ('points_deduct_min_points', '200', 'int', '分', '积分抵扣起步分数', 'Checkout.vue:17'),
  ('points_deduct_max_amount', '2.00', 'decimal', '元', '单笔积分抵扣上限', 'Checkout.vue:18'),
  ('points_per_yuan', '100', 'int', '分/元', '消费 1 元获得积分', ''),
  ('coupon_max_per_order', '1', 'int', '张', '单笔可用券数', ''),
  ('community_banned_claims_enabled', '1', 'bool', '', '发帖疗效声明审核开关', ''),
  ('community_media_max', '3', 'int', '张', '单帖媒体上限', 'postLimits.mediaMax'),
  ('review_max_length', '500', 'int', '字', '评价正文上限', ''),
  ('address_max_count', '20', 'int', '条', '单用户地址上限', '');

-- 地区字典示例（§2.4，完整数据由行政区划导入脚本注入，不进 mysql/init/）
INSERT INTO REGION (id, parent_id, name, short_name, full_name, code, region_level, path) VALUES
  (1, NULL, '浙江省', '浙', '浙江省', '330000', 1, '/1/'),
  (2, 1, '杭州市', '杭', '浙江省 杭州市', '330100', 2, '/1/2/'),
  (3, 2, '西湖区', '西', '浙江省 杭州市 西湖区', '330106', 3, '/1/2/3/'),
  (4, 3, '文三路街道', NULL, '浙江省 杭州市 西湖区 文三路街道', '330106001', 4, '/1/2/3/4/');

-- 权限示例（§2.2 编码规范，全量权限清单随后台上线补齐）
INSERT INTO ACCESS (id, parent_id, name, code, access_type, path, method, sort_order) VALUES
  (1, NULL, '健康档案', 'health', 'menu', '/health', NULL, 10),
  (2, 1, '查看健康档案', 'health:record:view', 'api', '/api/v1/health/profile', 'GET', 1),
  (3, 1, '录入体征', 'health:vital:create', 'api', '/api/v1/health/vitals', 'POST', 2),
  (4, NULL, '社区', 'community', 'menu', '/community', NULL, 20),
  (5, 4, '发布帖子', 'community:post:create', 'api', '/api/v1/community/posts', 'POST', 1),
  (6, 4, '审核帖子', 'community:post:audit', 'api', '/api/v1/admin/community/posts/audit', 'POST', 2),
  (7, NULL, '商城', 'shop', 'menu', '/shop', NULL, 30),
  (8, 7, '发放优惠券', 'shop:coupon:grant', 'api', '/api/v1/admin/coupons/grant', 'POST', 1);
