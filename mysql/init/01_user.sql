-- =============================================================
-- 海屋筹 数据库初始化 v1.5：用户模块（8 张表）
-- 依据: 数据库设计v1.5.md §2（裁剪自 数据库设计v2.md §2）
-- 引擎: InnoDB   字符集: utf8mb4 / utf8mb4_0900_ai_ci
-- 依赖: 无（本文件是全库第一个业务脚本）
-- 约定: 1) 金额 decimal(12,2)；状态机 varchar + CHECK，取值与前端/接口字符串一致
--       2) 每表带 created_at / updated_at；内容型表额外带 deleted_at 软删除
--       3) 表名不使用 MySQL 保留字
-- v1.5 取舍: 去掉 ACCESS / ROLE_ACCESS（权限用 role_code 判定，动态菜单前端内置）、
--            MEMBER_LEVEL / USER_GROWTH_RECORD / USER_CHECKIN / USER_DEVICE / USER_NOTIFICATION
--            （等级阈值进 SYS_CONFIG，积分流水与消息中心为 v2 增量表）
-- =============================================================

-- docker-entrypoint-initdb.d 每个 .sql 单独起一个 mysql 客户端会话，
-- 00_database.sql 的 SET NAMES 不会带到本文件，必须各自声明，否则中文字面量按 latin1 双重编码
SET NAMES utf8mb4;
USE haiwu_user;

-- -------------------------------------------------------------
-- 2.1 USER 用户表
-- -------------------------------------------------------------
CREATE TABLE USER (
  id              bigint       NOT NULL AUTO_INCREMENT COMMENT '用户主键',
  username        varchar(64)  NULL COMMENT '用户名，可空（纯验证码注册用户）',
  nickname        varchar(64)  NOT NULL COMMENT '昵称，个人中心与帖子署名',
  phone           varchar(20)  NULL COMMENT '手机号，主登录凭证，展示时脱敏',
  email           varchar(128) NULL COMMENT '邮箱',
  password_hash   varchar(255) NULL COMMENT 'bcrypt/Argon2 哈希，禁止明文；验证码用户可为 NULL',
  avatar_file_id  bigint       NULL COMMENT '头像文件 ID，逻辑指向 file-service',
  gender          tinyint      NOT NULL DEFAULT 0 COMMENT '0 未知 1 男 2 女',
  birth_date      date         NULL COMMENT '出生日期，年龄由此推算',
  points          int          NOT NULL DEFAULT 0 COMMENT '可用积分，可被下单抵扣扣减',
  growth_value    int          NOT NULL DEFAULT 0 COMMENT '成长值，只增不减，按 SYS_CONFIG 阈值判级',
  level_code      varchar(32)  NULL COMMENT '等级编码 BRONZE/SILVER/GOLD，v1.5 无 MEMBER_LEVEL 表，由服务层按 SYS_CONFIG 成长值阈值回写',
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
  KEY idx_growth_value (growth_value),
  CONSTRAINT chk_user_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_user_status CHECK (status IN (0, 1)),
  CONSTRAINT chk_user_points CHECK (points >= 0),
  CONSTRAINT chk_user_growth CHECK (growth_value >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户表';

-- -------------------------------------------------------------
-- 2.2 ROLE 角色表（v1.5 只到角色粒度，不做接口级权限）
-- -------------------------------------------------------------
CREATE TABLE ROLE (
  id         bigint       NOT NULL AUTO_INCREMENT COMMENT '角色主键',
  role_name  varchar(64)  NOT NULL COMMENT '角色名称',
  role_code  varchar(64)  NOT NULL COMMENT '角色编码 USER/EXPERT/OPERATION/ADMIN',
  remark     varchar(255) NULL COMMENT '说明',
  status     tinyint      NOT NULL DEFAULT 1 COMMENT '0 停用 1 启用',
  created_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code),
  CONSTRAINT chk_role_status CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色表';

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
-- 2.4 REGION 地区字典表（省市区街四级）
-- -------------------------------------------------------------
CREATE TABLE REGION (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '地区主键',
  parent_id    bigint       NULL COMMENT '上级地区 ID，顶级为 NULL',
  name         varchar(64)  NOT NULL COMMENT '地区名称',
  short_name   varchar(32)  NULL COMMENT '简称',
  full_name    varchar(255) NOT NULL COMMENT '上级名称拼接结果，如 浙江省 杭州市 西湖区',
  code         varchar(20)  NOT NULL COMMENT '国家行政区划代码',
  region_level tinyint      NOT NULL COMMENT '层级 1 省 2 市 3 区县 4 街道镇',
  path         varchar(255) NOT NULL COMMENT '祖先 ID 链，形如 /13/1301/130106/',
  sort_order   int          NOT NULL DEFAULT 0 COMMENT '排序',
  created_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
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
  address_tag  varchar(16)  NULL COMMENT '地址标签 家/公司/父母 或自定义',
  is_default   tinyint      NOT NULL DEFAULT 0 COMMENT '是否默认地址 0 否 1 是',
  default_uk   bigint GENERATED ALWAYS AS (IF(is_default = 1, user_id, NULL)) VIRTUAL COMMENT '生成列：默认地址唯一性载体；须 VIRTUAL——基列 user_id 带 ON DELETE CASCADE，MySQL 不允许 STORED 生成列的基列做级联删除',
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
-- 2.7 SYS_CONFIG 业务阈值配置表（v1.5 同时承载会员等级阈值）
-- -------------------------------------------------------------
CREATE TABLE SYS_CONFIG (
  id           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
  config_key   varchar(64)  NOT NULL COMMENT '配置键',
  config_value varchar(2048) NOT NULL COMMENT '配置值，字符串存储；json 类（体质量表）整块存放，故宽于普通标量',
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
  ('入驻专家', 'EXPERT', '可回答问答帖、被采纳为最佳回答'),
  ('运营', 'OPERATION', '帖子审核与敏感词维护'),
  ('超级管理员', 'ADMIN', '全量权限');

-- 业务阈值（§2.7，键名与前端常量一一对应；16 键，v1.5 用配置代替 v2 的
--   MEMBER_LEVEL / DELIVERY_OPTION / HOME_QUICK_ENTRY / HOME_FLOOR 四张表）
INSERT INTO SYS_CONFIG (config_key, config_value, value_type, unit, name, remark) VALUES
  ('free_shipping_threshold', '199', 'decimal', '元', '包邮门槛', 'stores/cart.ts:26,52'),
  ('base_freight_amount', '8', 'decimal', '元', '基础运费', 'stores/cart.ts:52'),
  ('delivery_morning_extra_fee', '12', 'decimal', '元', '次晨达加价', 'Checkout.vue:76-78；v1.5 用配置代替 DELIVERY_OPTION 表'),
  ('low_stock_threshold', '50', 'int', '件', '低库存提示阈值', '详情页 80 与购物车 50 不一致，统一为配置'),
  ('cart_max_lines', '50', 'int', '行', '购物车行数上限', ''),
  ('order_hold_minutes', '30', 'int', '分钟', '待支付订单保留时长', '超时置 closed 并释放库存'),
  ('points_deduct_min_points', '200', 'int', '分', '积分抵扣起步分数', 'Checkout.vue:17'),
  ('points_deduct_max_amount', '2.00', 'decimal', '元', '单笔积分抵扣上限', 'Checkout.vue:18'),
  ('points_per_yuan', '100', 'int', '分/元', '消费 1 元获得积分', ''),
  ('level_silver_growth', '3000', 'int', '成长值', '银卡门槛', 'v1.5 用配置代替 MEMBER_LEVEL 表'),
  ('level_gold_growth', '6000', 'int', '成长值', '金卡门槛', 'v1.5 用配置代替 MEMBER_LEVEL 表'),
  ('community_banned_claims_enabled', '1', 'bool', '', '发帖疗效声明审核开关', ''),
  ('community_media_max', '3', 'int', '张', '单帖媒体上限', 'postLimits.mediaMax'),
  ('community_tag_max', '5', 'int', '个', '单帖标签上限', 'PostCompose.vue:61'),
  ('address_max_count', '20', 'int', '条', '单用户地址上限', ''),
  ('home_config_json', '{"quickEntries":["tongue","blood-pressure","tea","moxa"],"floors":[{"title":"当季食养","categoryIds":[1,4]},{"title":"家用监测","categoryIds":[5]}]}', 'json', '', '首页运营位配置', 'v1.5 用配置代替 BANNER/HOME_QUICK_ENTRY/HOME_FLOOR 三表，楼层排序与埋点降级'),
  ('constitution_questionnaire_json', '{"version":"1.0","title":"中医体质自评（简版）","scale":{"min":1,"max":5,"labels":["没有","很少","有时","经常","总是"]},"items":[{"code":"QX1","constitution":"气虚质","text":"您精力充沛吗？","reversed":true},{"code":"QY1","constitution":"阳虚质","text":"您怕冷、手足发凉吗？","reversed":false},{"code":"QYU1","constitution":"气郁质","text":"您感到闷闷不乐、情绪低沉吗？","reversed":false},{"code":"QS1","constitution":"痰湿质","text":"您感到胸闷或腹部胀满吗？","reversed":false},{"code":"QR1","constitution":"湿热质","text":"您感到脸部和鼻部油光多吗？","reversed":false},{"code":"QYIN1","constitution":"阴虚质","text":"您手心侧肢体发热吗？","reversed":false},{"code":"QXUE1","constitution":"血瘀质","text":"您面部有色斑吗？","reversed":false},{"code":"QTE1","constitution":"特禀质","text":"您容易过敏吗？","reversed":false},{"code":"QP1","constitution":"平和质","text":"您精力充沛、睡眠良好吗？","reversed":false}],"constitutionOrder":["气虚质","痰湿质","阳虚质","平和质","湿热质","气郁质","阴虚质","血瘀质","特禀质"],"rules":{"scoring":"单题原始分 reversed 时取 6-value，否则取 value；该体质得分 = (原始分-1)/4*100，取整","peaceful":"平和质得分最高即判定为平和质","primary":"否则取得分最高的偏颇体质为 primary_constitution","secondaryThresholdRatio":0.6}}', 'json', '', '体质自评量表', 'Q5 决策：v1.5 无图像识别，体质判定来自问卷。演示级简版（九体质各一题），正式量表 v2 接入；形状与判定口径以 API接口文档.md §3.1 为准，version 不可变更语义');

-- 地区字典示例（§2.4，完整数据由行政区划导入脚本注入，不进 mysql/init/）
INSERT INTO REGION (id, parent_id, name, short_name, full_name, code, region_level, path) VALUES
  (1, NULL, '浙江省', '浙', '浙江省', '330000', 1, '/1/'),
  (2, 1, '杭州市', '杭', '浙江省 杭州市', '330100', 2, '/1/2/'),
  (3, 2, '西湖区', '西', '浙江省 杭州市 西湖区', '330106', 3, '/1/2/3/'),
  (4, 3, '文三路街道', NULL, '浙江省 杭州市 西湖区 文三路街道', '330106001', 4, '/1/2/3/4/');
