# 海屋筹 API 接口文档

> **2026-10-24 媒体扩展（优先于下文历史 R12 降级）**：user/shop 的真实文件 ID、媒体路径、权限与私有桶规则见 [MinIO接入.md](MinIO接入.md)。新增 `POST /api/v1/user/media/avatar`、`GET /api/v1/user/media/{id}`、`GET /api/v1/shop/media/{id}`；后两者为 GET 白名单。媒体成功响应为图片二进制，不套 ApiResponse；不存在返回 HTTP 404。业务上传仍用统一响应，参数非法 `400`，权限不足 `403`。用户概要/资料新增 `avatarFileId`/`avatarUrl`，商品卡片新增 `mainImageUrl`、图集新增 `url`；购物车/订单可按非零文件 ID 读取 shop 媒体。旧 0 值兼容保留。§5.2 Feign 七条边不变，AI/社区降级不变。

> 版本：**v1.5-contract-1.0**（对应 `docs/数据库设计v1.5.md`，29 表 / 455 列；验证码已迁 Redis）
> 定位：前后端**唯一权威契约**。后端照本文实现，前端照本文切换真接口；与代码冲突时，以本文为准并修改代码。
> 上游依据：`docs/后端技术方案.md`（版本基线）、`docs/数据库设计v1.5.md`（字段与枚举权威）、`docs/后端完整路线.md`（阶段划分与 Q1–Q5 决策）、`frontend/src/types/*`（前端现有形状）。

---

## 0. 先读这里：15 条定稿裁决

这一节是本文档全部争议口径的落槌结果。每条都写明「现状是什么」和「定稿是什么」，便于评审时逐条推翻。**未列入本节的口径不意味着没有争议，只是尚未发现。**

| # | 议题 | 现状 | 定稿裁决 | 落地成本 |
| :-- | :-- | :-- | :-- | :-- |
| R1 | HTTP 状态码语义 | `GlobalExceptionHandler` 三种分支：`BizException`→200、参数校验→400、未知异常→500，而 `code` 又复用 400/401/500 这类 HTTP 数字 | **业务结果一律 HTTP 200，语义全在 `body.code`**。非 200 只留给网关/基础设施故障（连接失败、502、429 限流）。 | 改 `GlobalExceptionHandler` 两个 `@ResponseStatus` |
| R2 | `traceId` 有名无实 | `ApiResponse.traceId` 字段存在但**从未被赋值**；`TraceIdFilter` 只写 MDC 和响应头 | 新增 `ResponseBodyAdvice` 把 MDC 的 `traceId` 回填进响应包。**所有响应必须带非空 `traceId`**，前端错误提示要展示它。 | 新增 1 个类 |
| R3 | bigint 主键溢出 JS | `id` 全为 `Long` + `IdType.AUTO`，工程**没有任何 Jackson 配置** | 新增 Jackson 定制：`Long`/`long` 包装类型序列化为**字符串**（覆盖所有 id/FK/fileId），`Integer` 保持数字（计数、库存、阈值、进度）。与 `数据库设计v1.5.md:172` 的既有承诺一致。 | 新增 1 个 `JacksonConfig` |
| R4 | 金额与小数精度 | DB 金额单位**全部是元**、`decimal(12,2)`，实体用 `BigDecimal`；前端类型是 `number` 并有两处 `Math.round(x*100)/100` | **所有 `decimal` 列序列化为字符串，保留 DB 原始小数位**：`"79.90"`、`"4.80"`、`"87.40"`、`"100.00"`。字符串是为了杜绝 JS 浮点误差，不参与运算的字段也由前端 `Number()` 显式转换。 | 前端 6 处类型 `number → string` |
| R5 | tinyint 布尔语义 | DB `tinyint + CHECK (x IN (0,1))`，实体是 `Integer`；前端期望 `boolean`（`isDefault`/`selected`/`done`/`disclosed`/`accepted`） | **VO 层把 0/1 布尔语义列转为 `true`/`false`**；非布尔的 tinyint（`progress`、`retry_count`、`installment_terms`、`attempts`）保持数字。 | converter 规则，无 schema 变更 |
| R6 | 时间格式混战 | 前端 mock 至少 6 种格式并存：`YYYY-MM-DD HH:mm`、`MM-DD HH:mm`、`MM-DD`、`YYYY-MM-DD`、`"刚刚"/"2 小时前"/"昨天 21:14"`、`"2021"` | **统一输出**：`datetime` → `"yyyy-MM-dd HH:mm:ss"`，`date` → `"yyyy-dd-mm"` 修正为 `"yyyy-MM-dd"`，时区 `Asia/Shanghai`（JDBC 已配 `serverTimezone`，MySQL 容器 `--default-time-zone=+08:00`）。**相对时间是前端职责**，接口绝不返回 `"2 小时前"`。 | 前端新增 formatter，替换 mock 文本 |
| R7 | 分页 | 已有 `PageResult{total,page,pageSize,records}`，但**没有分页请求 DTO**；前端列表全量返回、零分页概念 | 请求参数固定 `page`（1 起）+ `pageSize`（默认 20，上限 50，越界报 400）；响应沿用 `PageResult`。**不开放 `sort` 自由参数**，每个列表接口在 §4 钉死排序键，只有商品列表开放白名单 `sortBy`。 | 新增 `PageQuery` |
| R8 | 下单金额链路 | `stores/cart.ts` 的 8 个 getter 在客户端算出 `subtotal/goodsTotal/discount/freight/payTotal/applicableCoupons/activeCoupon/groups`，`Coupon.scope` 文本存在但**从未参与过滤** | **新增「试单」接口 `POST /api/v1/shop/order-main/preview` 作为唯一金额权威**（§4.2.6）。前端可以保留本地 getter 做即时响应，但**提交前的数字必须来自服务端**，且 `payAmount` 不一致即拒绝下单（`2009`）。 | 前端 checkout 流程改造 |
| R9 | 路径与已有 controller | 30 个空壳 controller 已占用 `/api/v1/<service>/<kebab表名>`；网关**无 StripPrefix**，下游自带全路径；`/api/v1/user/user`、`/api/v1/shop/shop`、`/api/v1/community/community-post` 是叠词现状 | **保留全部已有 base 路径，不改名**（改名要动网关路由与前端 base，收益为负）。但**只有本文档登记过的资源才允许实现方法**；未登记的空壳保持无方法（自动 404），这是安全边界而非疏漏。业务动作接口挂 `<base>/<action>`。 | 无 |
| R10 | 鉴权完全未落地 | 无 jjwt 依赖引入、无网关 `GlobalFilter`、无 `UserContext`，`ErrorCode.UNAUTHORIZED` 是空号；前端 `loggedIn` 硬编码 `true` | 本文档 §2 定稿 `Authorization: Bearer` + access(30min JWT，不落库)/refresh(30d 不透明串，SHA-256 摘要落 `USER_TOKEN`) 双令牌。P0 必须新增 `AuthController` 与网关 `AuthGlobalFilter`。 | 新增 2 个类 + 引入 jjwt |
| R11 | 注册入口 | `USER` 允许 `username/password_hash` 为 NULL（验证码用户），但前端只有「手机号+验证码」一种登录方式 | **v1.5 无独立注册接口**：验证码登录时手机号不存在即自动建号（`register_source='app'`）。健康档案**不由 user 服务创建**，由前端首访 `/health` 时调 `POST /api/v1/health/health-profile`（`uk_user_id` 幂等 upsert）。 | 无表变更 |
| R12 | **文件服务缺位**（新发现的真实缺口） | 29 表中有 8 个 `*_file_id` / `file_id` 列逻辑引用 `file-service`，**该服务与库在本仓库根本不存在**；而 `TONGUE_RECORD.image_file_id` 是 `NOT NULL`、`POST_MEDIA.file_id` 也是 `NOT NULL` | **v1.5 所有 `fileId` 恒为 `0`**，语义「未接入对象存储」；后端**不返回任何图片 URL**，前端继续用 `src/assets` 按 `skuCode`/`productId`/`postId` 的本地映射渲染。媒体上传能力整体标 `8213 未开通`。此条需回写为 `数据库设计v1.5.md` §0.5 的第 15 条降级项。 | 无表变更；前端保留素材映射 |
| R13 | 错误码太少 | `ErrorCode` 枚举只有 10 个值，类注释写「完整码表在 API接口文档.md 定稿后扩充」 | 本文档 §6 定稿编码规则与全量码表（约 90 个），**`ErrorCode` 枚举须按 §6 扩充**；`4221`/`8201`/`8202` 三个已被其它文档引用的码值不得改动。 | 扩充枚举 |
| R14 | 敏感列与实现细节列 | 实体直出即泄露（`password_hash`、明文 `phone`、`channel_payload`、`raw_result`）；生成列与兜底列（`default_uk`/`active_uk`/`accepted_uk`/`spec_combo_key`）是实现细节 | 见 §1.10 黑名单，**一律不得出现在任何响应**。`phone` 只在两处返回明文（地址 CRUD 回填、下单快照写入），展示位一律脱敏 `"138****6620"`。 | VO 层约束 |
| R15 | 积分与成长值基数 | `SYS_CONFIG.points_per_yuan=100`（1 元 = 100 积分）、`level_silver_growth=3000`/`level_gold_growth=6000`，但**没有任何文档定义过成长值的获取速率** | 定稿：确认收货时 `points += floor(payAmount × pointsPerYuan)`、`growth_value += floor(payAmount)`，即**成长值 1 元 = 1 点，与积分不同基数**。若两者同用 100 基数，30 元即银卡、60 元即金卡，门槛形同虚设。**产品已于 2026-10-23 确认该口径**，P2 已按此实现发放（详见 §4.2.13） | 已确认，P2 落地 |

**贯穿全文档的一条硬约束**：本文档不新增表、不新增列。v1.5 的 29 表 / 455 列不变量优先于任何接口便利性。凡接口形状需要新字段而 DB 无处安放的，一律进 §7 降级清单，而不是改 schema。

---

## 1. 通用规范

### 1.1 基础地址与网关路由

| 环境 | Base URL | 说明 |
| :-- | :-- | :-- |
| 本地开发 | `http://127.0.0.1:8080` | `haiwu-gateway`，唯一对外入口。前端 Vite 配 `server.proxy['/api'] → 127.0.0.1:8080` |
| 服务直连 | `http://127.0.0.1:<port>` | 仅用于排障与集成测试，**前端禁止直连**（会绕过鉴权与 traceId 注入） |

| serviceId | 端口 | 网关 Path 谓词 | 数据库 schema（规划，当前仍在 `haiwu_health`） |
| :-- | :-- | :-- | :-- |
| `haiwu-gateway` | 8080 | — | — |
| `haiwu-user` | 8081 | `/api/v1/user/**` | `haiwu_user` |
| `haiwu-shop` | 8082 | `/api/v1/shop/**` | `haiwu_shop` |
| `haiwu-health` | 8083 | `/api/v1/health/**` | `haiwu_health` |
| `haiwu-ai` | 8084 | `/api/v1/ai/**` | `haiwu_ai` |
| `haiwu-community` | 8085 | `/api/v1/community/**` | `haiwu_community` |

- 网关 **不做路径重写**（现状无 `StripPrefix`/`RewritePath`），因此下游 controller 的 `@RequestMapping` 必须写全 `/api/v1/<service>/...`。
- 网关 `connect-timeout: 3000ms`、`response-timeout: 10s`。技术方案 §六.4 要求网关超时**大于所有下游**，故下游任何接口不得设计为 >8s；耗时能力（舌象分析、报告解析）必须走**异步 + 轮询**（§4.4），不得同步长阻塞。
- **内部接口不对外**：`/internal/v1/**` 不在任何 Path 谓词内（见 §5），网关不路由即天然隔离，无需额外黑名单。
- **CORS**：现状未配置。定稿由网关统一处理（`allowedOriginPatterns` = `http://localhost:*` + `http://127.0.0.1:*`，`allow-credentials: true`，暴露 `X-Trace-Id`），下游服务**不得各自 `@CrossOrigin`**。列为 P0 落地项。

### 1.2 统一响应包

沿用工程已有的 `com.asher.haiwu.common.api.ApiResponse<T>`，字段名不得改写：

```json
{
  "code": 0,
  "message": "ok",
  "data": { },
  "traceId": "9f2c1b4a7d3e4f5a"
}
```

| 字段 | 类型 | 必现 | 说明 |
| :-- | :-- | :-- | :-- |
| `code` | number(int) | 是 | `0` 成功；非 0 见 §6。**不要用 HTTP 状态码判断业务结果**（R1） |
| `message` | string | 是 | 可直接展示给用户的中文提示。成功固定 `"ok"` |
| `data` | any \| null | 是 | 业务载荷。无返回值的写操作返回 `null`（**不是省略字段**）；列表返回 `PageResult`；标量包成对象，不裸返回 |
| `traceId` | string | **是** | 32 位十六进制（去横线 UUID）。由 `X-Trace-Id` 传入或网关生成（R2）。**错误响应必须展示它**，否则无法排障 |

请求方约定：客户端可传 `X-Trace-Id` 请求头（前端为每次写操作生成），服务端未收到时自行生成并原样回传。该值同时写入日志 MDC 与响应头。

### 1.3 状态码与判定顺序

```
1. 网络/网关层失败（非 2xx 且响应体不是 ApiResponse 结构）→ 提示"网络异常"，不猜业务含义
2. HTTP 200 → 读 body.code
     code == 0            → 取 body.data
     code == 401          → 用 refreshToken 静默续期（§2.4），一次失败即跳登录
     code in 8201..8299   → 「本期未开通」，入口置灰，不弹错误 toast（§7）
     其余                 → 弹 message，写操作附带 traceId
```

- `code=404` 仅用于「路径不存在」，资源不存在用各域业务码（如 `2101 订单不存在`），不要复用 404。
- `409` 保留为通用「当前状态不允许该操作」，各域有更具体码时优先用具体码。

### 1.4 标识符与序列化 ★（`数据库设计v1.5.md:172`、`v2:139` 指向本节）

| Java | JSON | 适用范围 | 例子 |
| :-- | :-- | :-- | :-- |
| `Long` / `long` 包装 | **string** | 所有主键、所有外键、`fileId`、`*Id` | `"id": "128"`、`"skuId": "512"`、`"avatarFileId": "0"` |
| `Integer` / `int` | number | 计数、库存、阈值、进度、排序 | `"stock": 86`、`"quantity": 2`、`"progress": 50` |
| `BigDecimal` | **string** | 金额、评分、百分比、置信度、体征值、检验值 | `"price": "79.90"`、`"rating": "4.80"` |
| `Boolean` | boolean | R5 定义的 0/1 布尔语义列 | `"isDefault": true` |
| `String` | string | 业务可读编号 | `"orderNo": "HW202610080912000123"` |

要点：
1. **`PageResult` 的 `total`/`page`/`pageSize` 是 `long` 原始类型**，R3 的 `Long` 序列化器不作用于原始类型，因此分页字段保持 number，前端可直接 `v-for`。
2. 业务可读编号（`orderNo`/`payNo`/`skuCode`/`shopNo`/`region.code`）**不是主键**，是 string 列，原样返回。路径参数一律用主键 `id`，`orderNo` 只用于展示与查询参数。
3. `order_no` 生成规则：`HW + yyyyMMddHHmm + 6 位序列`（共 20 字符，`varchar(32)` 有余量）。**不能只靠时间保证唯一**（`数据库设计v1.5.md:173`），序列号取 Redis `INCR`。
4. 前端语义 ID（`sku-chenpu`、`p-me1`、`ad1`）**不再作为主键**：`skuCode` 列保留可读前缀（`uk_sku_code` 全表唯一），其余语义 ID 一律废除，改用数字主键的字符串形式。

### 1.5 金额口径

- 单位：**元**，与 DB 一致（`SYS_CONFIG.unit` 实测值 `"元"`，全库无「分」口径）。接口不做任何 ×100 转换。
- 精度：`decimal(12,2)`，字符串 `"199.00"`；**服务端是唯一计算权威**，尾差处理规则固定为「分摊到最后一行」（`ORDER_ITEM` 对账式）。
- 订单恒等式（必须逐单成立，违反即数据错误 `2009`）：
  ```
  payAmount = goodsAmount − discountAmount − pointDeductAmount + freightAmount
  ```
  v1.5 `discountAmount` **恒为 `"0.00"`**（无优惠券表，§7）。
- 订单项两个小计**都**返回，语义不同，前端不要混用：`subtotal = price × quantity`（原价小计），`payAmount = unitPrice × quantity − discountAmount`（成交小计）。
- 运费：`goodsAmount − discountAmount ≥ free_shipping_threshold(199)` 免运费，否则 `base_freight_amount(8)`；`deliveryType='morning'` 加收 `delivery_morning_extra_fee(12)`；`PRODUCT.free_shipping=1` 的单品 v1.5 **不参与门槛计算**（整单口径简化，`数据库设计v1.5.md:822`）。

### 1.6 时间与日期

| DB 类型 | JSON 格式 | 例 |
| :-- | :-- | :-- |
| `datetime` | `"yyyy-MM-dd HH:mm:ss"` | `"2026-10-08 09:12:30"` |
| `date` | `"yyyy-MM-dd"` | `"2026-10-08"` |
| `smallint` 年份 | number | `"sinceYear": 2021` |

- 时区固定 `Asia/Shanghai`，不返回 UTC、不带 `Z`、不带偏移量。
- 相对时间（`"刚刚"`、`"2 小时前"`）由前端 formatter 生成，接口只提供绝对时间。
- `created_at`/`updated_at`/`added_at` 由 `AuditMetaObjectHandler` 自动填充，**请求体一律禁止传入**（R14 之外的写侧约束）。
- `CART_ITEM` 无 `created_at`，用 `addedAt`（`数据库设计v1.5.md` §1.4 已登记的真实例外）。

### 1.7 布尔、枚举与常量

- 枚举值**照抄 DB `CHECK` 原文**，小写下划线，不得改写为驼峰或大写。例：订单状态是 `"pending_pay"`，不是 `"PENDING_PAY"` 也不是 `"pendingPay"`。
- 字段名驼峰、取值小写：`"status": "on_sale"`。
- **九种体质是有序常量**（`数据库设计v1.5.md:249`，`CONSTITUTION` 表 v1.5 不建）：
  `气虚质、痰湿质、阳虚质、平和质、湿热质、气郁质、阴虚质、血瘀质、特禀质`
  `constitutionScores` 数组**必须按此顺序返回全部 9 个元素**，前端雷达图顶点依赖顺序，双方都不得自行排序。判定规则：平和质得分最高即平和，否则取最高偏颇体质为 `primaryConstitution`。
- 无 CHECK 但被注释限定的取值（`level_code`、`register_source`、`blood_type`、`express_state`、`delivery_slot`、舌象 8 个中文特征列）→ **接口层必须自带白名单**，DB 不兜底（`TONGUE_ANALYSIS` 一个 CHECK 都没有）。

### 1.8 分页

```
GET ...?page=1&pageSize=20
```

| 参数 | 类型 | 默认 | 约束 |
| :-- | :-- | :-- | :-- |
| `page` | int | 1 | ≥1 |
| `pageSize` | int | 20 | 1–50，超限报 `400` |

```json
{ "total": 128, "page": 1, "pageSize": 20, "records": [] }
```

- `records` 恒存在，空结果返回 `[]` 而非 `null`。
- **不设 `pages`/`hasNext`**，前端自行 `Math.ceil(total/pageSize)`。
- 排序在各接口定义里钉死（R7）。唯一开放排序入口的是商品列表 `sortBy ∈ {composite, sales, priceAsc, priceDesc, newest}`。

### 1.9 字段命名映射

- DB `snake_case` ↔ JSON `camelCase`，由 `mybatis-plus.configuration.map-underscore-to-camel-case: true` + 实体 `@TableField` 保证。**转换规则唯一：按 `_` 分段，首段全小写，其余段首字母大写。**
- JSON 列（`*_json`）在 VO 层**解析为结构化数组/对象**，内部字段名沿用 `数据库设计v1.5.md` §1.9 已定稿的 camelCase 形状，不得二次发明。例：`timeline_json` → `timeline: [{nodeCode,nodeLabel,happenedAt,isDone,operatorType,sortOrder,remark}]`。
- `SENTIVE_WORD.scope`（`"post,comment"` 逗号多值）→ 响应拆为 `scope: ["post","comment"]` 数组，写侧接收数组后由服务端拼接。

### 1.10 屏蔽、脱敏与只读

**任何响应都不得包含**（VO 层物理不存在该字段，而非置 null）：

| 列 | 原因 |
| :-- | :-- |
| `USER.password_hash` | 凭据 |
| `USER_TOKEN.refresh_token_hash`、Redis `verify:code:*` 的 `hash` 字段 | 摘要即凭据 |
| 验证码明文 | **任何环境都不下发**，唯一出口是后端日志 `[DEV-CODE]`（§2.5）。v1.5 起 `VERIFICATION_CODE.code_text` 列已随表删除 |
| `ADDRESS.default_uk`、`CARE_PLAN.active_uk`、`POST_COMMENT.accepted_uk` | 生成列，唯一性载体 |
| `PRODUCT_SKU.spec_combo_key` | JSON 无法建唯一索引的实现兜底列 |
| `PAYMENT.channel_payload`、`TONGUE_ANALYSIS.raw_result` | 排障原文，仅审计 |
| `SYS_CONFIG.updated_by` | 内部字段 |
| `deleted_at` | 软删标记；接口只返回未删数据（例外见下） |

**脱敏**：`phone` 展示位（用户中心、订单收件人、地址列表的展示字段）→ `"138****6620"`。明文只在 `GET /api/v1/user/address` 的编辑回填与下单快照写入时返回；`OrderDetail` 的收件人手机号**必须脱敏**，且脱敏在服务端做，不靠前端遮蔽。

**只读派生字段**（写接口收到即忽略，不报错）：`stock`/`price`（PRODUCT 的聚合冗余列）、`soldCount`、`reviewCount`、`viewCount`、`likeCount`、`commentCount`、`favoriteCount`、`answerCount`、`followerCount`、`postCount`、`hitCount`、`refundedAmount`。

### 1.11 幂等与并发

| 场景 | 幂等机制 | 冲突码 |
| :-- | :-- | :-- |
| 下单 | 请求体必带 `clientToken`（前端 UUID），服务端 Redis `SETNX` 占位 10 分钟 + `uk_order_no` | 重复提交返回**首次结果**，不报错 |
| 加购 | `uk_user_sku(user_id, sku_id)` + `ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity)` | `2006` 行数超限 |
| 支付回调 | `uk_out_trade_no` + `PAYMENT.status` 状态机校验 | `2105` 重复支付 |
| 点赞 / 收藏 | `uk_user_target`；POST 重复视为成功，DELETE 不存在视为成功 | 无 |
| 采纳专家回答 | `uk_accepted_per_post`；取消采纳置 `accepted=0` 而**非软删** | `4104` |
| 建健康档案 | `uk_user_id` upsert | 无 |
| 扣库存 | `UPDATE PRODUCT_SKU SET stock = stock - ? WHERE id = ? AND stock >= ?`，按受影响行数判定 | `2005` |

一致性说明：P1 阶段「下单→扣库存→支付」用**单服务本地事务**；Seata AT 在 P5 接管（路线 Q3）。积分发放、通知、发帖审核异步化在 P5 由 RabbitMQ 承接（`docs/后端技术方案.md` §四：publisher confirm + 业务唯一键幂等 + 定时补偿，**不新增幂等表**）。接口的请求/响应形状在两个阶段**保持一致**，P5 不改变前端契约。

### 1.12 版本与兼容

- 路径版本 `/api/v1/`，v1 内**只做加法**：新增字段、新增可选参数、新增枚举值。
- **禁止**：删除字段、改字段类型、改枚举含义、改金额精度。破坏性变更走 `/api/v2/` 并在网关加新路由。
- 前端必须容忍响应中出现未知字段（忽略，不报错）。

## 2. 鉴权与会话

> 现状：`jjwt` 仅在根 pom 的 `dependencyManagement` 声明版本，**没有任何模块引入**；网关只有 `GatewayApplication` 一个类；`ErrorCode.UNAUTHORIZED` 无使用点。本节是从零定稿，P0 必须落地。

### 2.1 令牌模型

| 令牌 | 形态 | 有效期 | 存储 | 说明 |
| :-- | :-- | :-- | :-- | :-- |
| `accessToken` | JWT（HS256） | **30 分钟** | **不落库** | claims：`sub`=userId(字符串)、`nickname`、`levelCode`、`roles`(数组)、`typ="access"`、`iat`、`exp`、`jti`。密钥来自 Nacos 配置 `haiwu.auth.jwt-secret`，**禁止硬编码**；v1.5 不接 KMS |
| `refreshToken` | 不透明随机串（256 bit，base64url） | **30 天** | `USER_TOKEN.refresh_token_hash` = `SHA-256(token)` 的 hex，`uk_refresh_token_hash` | 服务端只存摘要，明文仅在签发响应里出现一次 |

- **刷新即轮换**：`POST /auth/refresh` 成功后旧 `refreshToken` 立即写 `revoked_at`，返回新的。检测到已吊销的 token 被再次使用 → 吊销该用户**全部**会话并返回 `1103`（重放保护）。
- 退出登录：`revoked_at = now()`，物理保留行（会话审计）。
- 改密/封号：`USER.status=0` 时网关直接 `1102`，access token 剩余有效期不影响（每请求查 `status`，走 Caffeine 60s 本地缓存 + Redis 失效广播，与 `SYS_CONFIG` 同一套缓存策略）。

### 2.2 请求头与鉴权链路

```
客户端 --Authorization: Bearer <accessToken>--> 网关 AuthGlobalFilter
      --X-User-Id / X-Trace-Id（注入后）-->   下游服务 UserContext
```

- 下游服务**不解析 JWT**，只信任网关注入的 `X-User-Id` 请求头，由新增的 `UserContext`（ThreadLocal + `HandlerInterceptor`）承载。
- 由此产生的硬约束：下游端口 8081–8085 **必须不可被外部直达**。本地开发 `docker-compose` 只把 MySQL/Redis 等基础件绑 `127.0.0.1`，服务进程由开发者本机启动，**上线前必须在网络层（安全组 / service mesh / Ingress）验证此前提**。这是信任模型的边界，不是实现细节。
- `UserContext` 提供：`userId`、`nickname`、`levelCode`、`roles`、`traceId`。业务接口取「当前用户」一律从这里，**不接受请求体里的 `userId`**（越权防线）。

### 2.3 免鉴权白名单

| 路径 | 方法 | 理由 |
| :-- | :-- | :-- |
| `/api/v1/user/auth/verification-code` | POST | 登录前 |
| `/api/v1/user/auth/login`、`/auth/refresh` | POST | 登录前 / 持 refreshToken 即可 |
| `/api/v1/user/sys-config/public` | GET | 前端启动即需阈值 |
| `/api/v1/user/region/**` | GET | 地址级联 |
| `/api/v1/shop/product/**`、`/api/v1/shop/shop/**`、`/api/v1/shop/product-category/tree` | GET | 未登录可逛 |
| `/api/v1/community/community-post`（列表）、`/community-post/{id}`、`/community-topic`、`/post-comment`（列表） | GET | 未登录可看 |
| `/api/v1/shop/payment/notify` | POST | 渠道回调，凭签名而非 JWT（§4.2.11） |
| `/actuator/health`、`/v3/api-docs/**`、`/swagger-ui/**` | GET | 运维与文档；**生产环境关闭 swagger** |

对照前端 `meta.auth`：需要登录的路由是 `/checkout`、`/order/success`、`/user/**`、`/community/compose`。这些页面对应的接口全部**不在**白名单内，两端一致。

### 2.4 失效语义与前端拦截器

| code | 含义 | 前端动作 |
| :-- | :-- | :-- |
| `401` | 缺头 / 格式错 / access 过期 | 静默刷新后重放原请求 |
| `1103` | refreshToken 无效或已吊销 | 清本地令牌，跳 `/login?redirect=当前路由` |
| `1104` | refreshToken 过期 | 同上 |
| `1105` | 令牌类型不匹配（拿 access 去 refresh） | 同上 |
| `1102` | 账号已禁用 | 提示后登出 |

**并发只刷一次**：多个请求同时收到 `401` 时，刷新必须单飞（共享同一个 in-flight promise），否则轮换机制会把并发请求的 refreshToken 互相作废。这是前端拦截器的强制实现要求。

### 2.5 验证码（Redis，v1.5 起不落库）

验证码存在 Redis，**不再有 `VERIFICATION_CODE` 表**。对外契约（路径、参数、返回码、错误码、`data` 形状）与落库时完全一致，变的只是存储。四类键：

| 键 | 类型 | 内容 | TTL |
| :-- | :-- | :-- | :-- |
| `verify:code:{scene}:{target}` | HASH | `hash`（六位数字的 SHA-256，禁止明文）、`attempts`、`sentAt` | 5 分钟 |
| `verify:cool:{scene}:{target}` | STRING | `"1"`，存在即冷却中 | 60 秒 |
| `verify:send:{target}:{yyyyMMdd}` | STRING | 当日已发条数 | 到次日 00:00 |
| `verify:ip:{ip}` | ZSET | 发送时刻成员，用于滚动一小时窗 | 3660 秒 |

| 语义 | 实现 |
| :-- | :-- |
| `target` / `scene` | 同上；`scene` 五值不变，v1.5 只用 `login`，其余 `8214` 未开通 |
| 明文 | 从不入库也不入 Redis；唯一出口是日志 `[DEV-CODE] target=... code=...`（§1.10） |
| 单次消费 | 比对通过即在同一段 Lua 内 `DEL`，同一码第二次必然 `1001` |
| 次数上限 | 常量 5（原 `max_attempts` 默认值）。错码 `attempts += 1`；第 5 次仍错即删键并返回 `1003` |
| 过期 | 键 TTL 到期，等同原 `expires_at` 已过；「无码」与「已过期」都返回 `1001` |
| 重发 | 先 `DEL` 旧码再写新码，旧码立即失效 |

频控：同一 `(target, scene)` 60 秒内只允许 1 条、同一 IP 每小时 ≤10 条、同一 `target` 每日 ≤10 条（末条为本次迁 Redis 新增，比原方案更严）。三条限制都在写入前判定，被拒的请求不消耗配额。违反返回 `1004` 并携带 `retryAfterSeconds`。

判定与写入各由一段 Lua 脚本原子完成（`VerificationCodeStore`）：拆成多条命令会留出并发猜码与重复写入的窗口。Redis 单线程执行脚本，天然串行。

**已知代价**：Redis 未开 AOF 时，容器重启会丢失全部在途验证码，用户需重新获取（不影响已登录会话，refresh token 在 MySQL）。compose 已开 `--appendonly yes --appendfsync everysec`；另需注意 `--maxmemory-policy allkeys-lru` 在内存打满时会提前淘汰验证码键，与 TTL 一样表现为 `1001`。

v1.5 **不接真实短信/邮件网关**，验证码通过日志输出，文档如实标注为演示链路。

### 2.6 鉴权接口清单

| 方法 | 路径 | 鉴权 | 说明 |
| :-- | :-- | :-- | :-- |
| POST | `/api/v1/user/auth/verification-code` | 免 | 发送验证码 |
| POST | `/api/v1/user/auth/login` | 免 | 验证码登录，手机号不存在则建号 |
| POST | `/api/v1/user/auth/refresh` | 免(bearer 换) | 轮换刷新 |
| POST | `/api/v1/user/auth/logout` | 是 | 吊销当前 refreshToken |
| GET | `/api/v1/user/auth/me` | 是 | 当前用户概要（对齐 `stores/user.ts`） |
| GET | `/api/v1/user/user-token` | 是 | 我的会话列表（分页） |
| DELETE | `/api/v1/user/user-token/{id}` | 是 | 吊销指定会话 |

#### POST `/api/v1/user/auth/verification-code`

| 参数 | 类型 | 必填 | 约束 |
| :-- | :-- | :-- | :-- |
| `target` | string | 是 | 手机号 `^1[3-9]\d{9}$` 或邮箱 |
| `scene` | string | 是 | v1.5 固定 `login` |

`data`：`{"expiresIn":300,"intervalSeconds":60}`。错误：`1004` 发送过频、`1005` 场景未开通。

#### POST `/api/v1/user/auth/login`

| 参数 | 类型 | 必填 | 说明 |
| :-- | :-- | :-- | :-- |
| `phone` | string | 是 | 11 位手机号 |
| `code` | string | 是 | 6 位数字 |
| `deviceInfo` | string | 否 | UA 摘要，落 `USER_TOKEN.device_info`（`varchar(255)`，超长截断） |

`data`：
```json
{
  "accessToken": "eyJhbGciOi...",
  "refreshToken": "Qh8d_...",
  "tokenType": "Bearer",
  "expiresIn": 1800,
  "user": { "id": "128", "nickname": "阿哲", "phone": "138****6620", "levelCode": "SILVER", "levelName": "银卡", "points": 1280, "growthValue": 3600, "newAccount": false }
}
```
错误：`1002` 验证码错误、`1001` 已过期、`1003` 次数超限、`1102` 已禁用。
副作用：更新 `USER.last_login_at`；`newAccount=true` 表示本次为首登建号，前端据此引导建档。

#### GET `/api/v1/user/auth/me`

`data` 与登录响应的 `user` 同形，另含 `loggedIn: true`（前端 store 字段名，R11 后由接口而非硬编码提供）。`401` 表示令牌无效。

`user` 另含两个只读字段（§2.7）：

| 字段 | 类型 | 说明 |
| :-- | :-- | :-- |
| `roles` | string[] | 启用角色编码，与 JWT `roles` claim 同源。前端 `meta.roles` 与菜单过滤据此判定 |
| `permissions` | string[] | 角色展开后的权限编码（`<模块>:<资源>:<动作>`）。**只用于置灰/隐藏入口，不是安全边界**——真正的拦截在下游 `@RequiresPermission` |

前端不解 JWT：解签名需要密钥，而前端拿不到也不该拿，所以角色必须由接口下发。

### 2.7 角色

`ROLE` 种子四行：`USER` 普通用户 / `EXPERT` 入驻专家 / `OPERATION` 运营 / `ADMIN` 超级管理员。`role_code` 无 CHECK，取值由种子数据限定。

| 角色 | v1.5 在接口上的体现 |
| :-- | :-- |
| `USER` | 默认，注册即有 |
| `EXPERT` | 唯一影响对外接口的角色：发布 `role='expert'` 评论需具备，否则 `4105`。角色数据由运维直接写库，**无授予接口** |
| `OPERATION` / `ADMIN` | v1.5 **无任何后台接口**（审核、敏感词、上下架均走 SQL），标注未开通 |

#### 2.7.1 权限判定（`@RequiresPermission`）

v1.5 落地的是**运行时权限机制**，不是权限表：`ACCESS`/`ROLE_ACCESS` 仍按数据库设计 v1.5「只保留列、不建表」推迟到 v2，因为本期没有任何授予接口，建表只会得到一张没有写入方的空表。

| 组成 | 位置 | 说明 |
| :-- | :-- | :-- |
| `@RequiresPermission("<模块>:<资源>:<动作>")` | `haiwu-common-web` `web.auth` | 标在控制器方法（或类）上，多个编码**任一满足**即放行 |
| `PermissionCatalog` | 同上 | 角色 → 权限编码的**代码内静态表**。`ADMIN` 展开为通配 `*`；`EXPERT`/`OPERATION` 显式包含 `USER` 全集 |
| `PermissionInterceptor` | 同上，注册于 `WebMvcConfig` | 在 `UserContextInterceptor` **之后**执行；角色来自 `X-User-Roles`，**不查库、不查 Redis** |

四条判定规则：

1. **未标注解 = 只要求登录态**。权限是显式白名单，不是「默认全放行后逐条收紧」。
2. **fail-closed**：角色为空、编码不在目录、任何解析异常一律 `403`。权限判定没有「查不到就放过」的合理情形——与 `UserStatusCache` 的 fail-open 不同，那边放过只是少挡一个已禁用账号。
3. **HTTP 200 + `code 403`**（R1）：下游服务的业务失败一律 HTTP 200，真实 401/403 只出现在网关。
4. **`/internal/v1/**` 跳过**：内部接口的身份是 `X-Internal-Token`（§5.1），没有 `X-User-Roles`，用用户权限去卡它会把服务间调用全部打成 403。

**没有 Redis 层**。权限由 `X-User-Roles`（网关注入、源自 JWT `roles` claim）现算，不落缓存：多一层缓存只会让「角色已改、权限未生效」的窗口变长，而现算的成本是几次哈希查找。这也规避了缓存不可用时「放行还是拒绝」的两难。

v2 换成表驱动时，**控制器一行不用改**——只把 `PermissionCatalog` 的角色→编码解析换成 `ROLE_ACCESS` 查询即可。

---

## 3. 配置与字典

### 3.1 业务阈值下发

#### GET `/api/v1/user/sys-config/public`（免鉴权）

返回**按 `value_type` 解析后**的类型化对象——`config_value` 在 DB 里是字符串（`'199'`、`'1'`），原样透传会让前端拿到字符串数字，必须服务端解析。

| `config_key` | `value_type` | DB 原值 | 响应字段名 | 响应值 |
| :-- | :-- | :-- | :-- | :-- |
| `free_shipping_threshold` | decimal | `199` | `freeShippingThreshold` | `"199.00"` |
| `base_freight_amount` | decimal | `8` | `baseFreightAmount` | `"8.00"` |
| `delivery_morning_extra_fee` | decimal | `12` | `deliveryMorningExtraFee` | `"12.00"` |
| `low_stock_threshold` | int | `50` | `lowStockThreshold` | `50` |
| `cart_max_lines` | int | `50` | `cartMaxLines` | `50` |
| `order_hold_minutes` | int | `30` | `orderHoldMinutes` | `30` |
| `points_deduct_min_points` | int | `200` | `pointsDeductMinPoints` | `200` |
| `points_deduct_max_amount` | decimal | `2.00` | `pointsDeductMaxAmount` | `"2.00"` |
| `points_per_yuan` | int | `100` | `pointsPerYuan` | `100` |
| `level_silver_growth` | int | `3000` | `levelSilverGrowth` | `3000` |
| `level_gold_growth` | int | `6000` | `levelGoldGrowth` | `6000` |
| `community_banned_claims_enabled` | bool | `1` | `communityBannedClaimsEnabled` | `true` |
| `community_media_max` | int | `3` | `communityMediaMax` | `3` |
| `community_tag_max` | int | `5` | `communityTagMax` | `5` |
| `address_max_count` | int | `20` | `addressMaxCount` | `20` |
| `home_config_json` | json | `{"quickEntries":[...],"floors":[...]}` | `homeConfig` | 结构化对象 |
| `constitution_questionnaire_json` | json | 见下 | `constitutionQuestionnaire` | 结构化对象 |

规则：`bool` 的 DB 真值是 `'1'` 而非 `'true'`，解析后为 JSON `true`（R5）；`decimal` 走 R4 输出字符串；`json` 解析成对象。**只有这 17 键在 public 白名单内**，新增键需同步更新本节，未列入的键不下发。

**第 17 键**：`constitution_questionnaire_json`（Q5「靠问卷定体质」的载体，`value_type='json'`，种子已落 `mysql/init/01_user.sql`）。形状由本文档定死，避免后端各自发明：

```json
{
  "version": "1.0",
  "title": "中医体质自评（简版）",
  "scale": { "min": 1, "max": 5, "labels": ["没有", "很少", "有时", "经常", "总是"] },
  "items": [
    { "code": "QX1", "constitution": "气虚质", "text": "您精力充沛吗？", "reversed": true }
  ],
  "constitutionOrder": ["气虚质", "痰湿质", "阳虚质", "平和质", "湿热质", "气郁质", "阴虚质", "血瘀质", "特禀质"],
  "rules": {
    "scoring": "单题原始分 reversed 时取 6-value，否则取 value；该体质得分 = (原始分-1)/4*100，取整",
    "peaceful": "平和质得分最高即判定为平和质",
    "primary": "否则取得分最高的偏颇体质为 primaryConstitution",
    "secondaryThresholdRatio": 0.6
  }
}
```

- ⚠ **v1.5 种子的 `items` 是演示级简版：九体质各 1 题，共 9 题**（`mysql/init/01_user.sql` SYS_CONFIG 第 17 行）。上面样例只展开一题示意形状。正式 60+ 题量表在 v2 接入，届时**只增 `items`、`version` 递增**，`rules` 与 `constitutionOrder` 不变，前端不需要改渲染逻辑。
- `version` **必带且不可变更语义**：每条分析记录要落 `questionnaireVersion`，判定函数按记录内的版本取对应量表（路线 §6 风险 3）。判定结果写入 `TONGUE_ANALYSIS.constitution_scores`（固定 9 元素、§1.7 顺序）。
- `constitutionOrder` 就是 §1.7 的九体质常量，写进 JSON 是为了让前端雷达图顶点顺序与量表同源。
- `rules.scoring` 是字符串公式说明，**服务端按它实现判定函数**——把它写进配置而不是只写进文档，是为了让「换量表」和「换算法」是同一一次变更。
- 该键一旦下发即进入 public 白名单（第 17 行）。

### 3.2 地区字典（`REGION`）

种子 4 行（浙江省 / 杭州市 / 西湖区 / 文三路街道）显式指定 `id`，因此接口 id 稳定；完整行政区划由导入脚本注入，不进 `mysql/init/`。

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/user/region/children?parentId=` | 下一级列表；`parentId` 省略返回 `region_level=1` 顶级 |
| GET | `/api/v1/user/region/{id}` | 单节点 |
| GET | `/api/v1/user/region/{id}/chain` | 自顶向下的祖先链，用于编辑地址时回填级联选择器 |

节点响应：`{ id, parentId, name, shortName, fullName, code, regionLevel, sortOrder }`。
- `path`（`"/1/2/3/"` 形态的祖先 ID 链）**不外泄**，它是查询实现细节；需要链路时用 `/chain` 返回节点数组。
- `fullName` 用空格分隔（`"浙江省 杭州市 西湖区"`），地址快照 `receiver_region_text` 直接取它。
- `region_level` CHECK 1–4，前端级联最深 4 级（街道）。
- 地址落库要求 `regionLevel = 3`（区县级）起步，选了省级或市级提交报 `1306`。

### 3.3 商品分类（`PRODUCT_CATEGORY`）

#### GET `/api/v1/shop/product-category/tree`（免鉴权）

返回两级树（`level` CHECK 1–3，前端只用两级，3 为预留）：

```json
[ { "id": "1", "name": "养生茶饮", "icon": "tea-hot", "level": 1, "isHot": false, "sortOrder": 10,
    "children": [ { "id": "101", "name": "陈皮普洱", "isHot": true, "sortOrder": 1, "productCount": 0 } ] } ]
```

- **本表没有 `path` 列**（有 `path` 的是 `REGION`），层级只靠 `parent_id` + `level`。
- ⚠ SQL 注释里「二级 id = 父 id × 100 + 序号」与实测数据不符（父 2 的子级实为 111–115）。**接口不得做 id 编号段校验**，层级关系一律以 `parentId` 为准。
- 顶级分类同名的唯一索引拦不住（`uk_parent_name` 的 `parent_id` 可为 NULL，MySQL 唯一索引视 NULL 互不相等），由服务层保证。
- `productCount` 是冗余统计列，种子数据全为 0，上线后由商品服务重算，前端**不要**用它决定是否显示分类。

### 3.4 社区话题（`COMMUNITY_TOPIC`）

#### GET `/api/v1/community/community-topic`（免鉴权）

```json
[ { "id": "1", "name": "养生茶饮", "description": "代茶饮、陈皮与茶饼的日常自记饮用观察", "icon": null, "postCount": 3211, "todayPostCount": 0, "sortOrder": 1 } ]
```

- 前端话题栏首项「全部」**由前端自行拼接**，不入库、不由接口返回。
- `status` CHECK `active`/`hidden`，接口只返回 `active`。
- 种子 `postCount` 是演示值（非 0），`todayPostCount` 恒 0。

### 3.5 敏感词

`SENSITIVE_WORD` **不对外**。审核在服务层执行（词表本地缓存 60 秒），命中即 `4221` 并在 `data.hitWords` 回显。后台维护接口（增删词、改 `action`）v1.5 未开通。

注意取值全集远大于种子：`word_type ∈ {efficacy_claim, medical_ad, prohibited, sensitive}`、`action ∈ {reject, review, replace}`，种子 6 行全是 `efficacy_claim`/`reject`。⚠ 另：v1.5 列默认是 `'post,comment'`，v2 是 `'post'`；「v1.5 由四值改为两值」指的是种子行而非默认值，写后台接口时别混淆。

## 4. 接口清单

约定：下表「鉴权」列——`免` = §2.3 白名单；`是` = 必须带 access token；`本人` = 必须且只能操作自己的资源（越权即 `2103`/`1302`/`4008`）。所有列表接口分页见 §1.8。**§4 未列出的路径一律不得实现**（R9）。

---

### 4.1 用户域 `haiwu-user`

登记资源：`/api/v1/user/user`、`/api/v1/user/address`、`/api/v1/user/user-token`、`/api/v1/user/sys-config`、`/api/v1/user/region`。
**不登记**（保持空壳，任何方法都 404）：`/api/v1/user/role`、`/api/v1/user/user-role`、`/api/v1/user/user-token` 的裸 POST（令牌只能由 `auth` 签发）。v1.5 起 `/api/v1/user/verification-code` 也不再登记——验证码已迁 Redis，没有对应资源，任何方法同样是 404。

#### 4.1.1 GET `/api/v1/user/user/me`（本人）

当前用户完整资料，个人中心用。

```json
{
  "id": "128", "username": null, "nickname": "阿哲",
  "phone": "138****6620", "email": null,
  "gender": 1, "birthDate": "1992-03-18", "avatarFileId": "0",
  "points": 1280, "growthValue": 3600,
  "levelCode": "SILVER", "levelName": "银卡",
  "registerSource": "app", "status": 1,
  "lastLoginAt": "2026-10-15 09:12:30", "createdAt": "2026-01-04 20:11:00"
}
```

| 字段 | 来源 | 说明 |
| :-- | :-- | :-- |
| `gender` | `USER.gender` | int，CHECK `0/1/2` = 未知/男/女。**保持数字**（非布尔，R5） |
| `phone` | `USER.phone` | **脱敏**展示位 |
| `avatarFileId` | `USER.avatar_file_id` | 未上传为 `"0"`；上传后为真实字符串 ID，`avatarUrl` 为网关相对路径（媒体扩展） |
| `levelCode` / `levelName` | `USER.level_code` + §3.1 阈值 | CHECK 无，白名单 `{BRONZE, SILVER, GOLD, PLATINUM}`（PLATINUM 为 v2 预留，v1.5 不产出）；`levelName` 中文，由 `level_*_growth` + `growthValue` 现算（§0.5 第 8 条） |
| `status` | `USER.status` | 0 禁用 / 1 正常 |

#### 4.1.2 PUT `/api/v1/user/user/me`（本人）

| 参数 | 类型 | 必填 | 约束 |
| :-- | :-- | :-- | :-- |
| `nickname` | string | 否 | 1–20 字，违反 `1202` |
| `gender` | int | 否 | `0/1/2`，违反 `1203` |
| `birthDate` | string | 否 | `yyyy-MM-dd`，不得为未来日期 |
| `email` | string | 否 | ≤128，格式校验 |

**不接受**：`points`、`growthValue`、`levelCode`、`status`、`roleCodes`、`phone`（改绑手机走 `bind_phone` 场景，v1.5 未开通 `8214`）、`avatarFileId`（媒体未接入 `8213`）。`data` 返回 `null`，前端重新拉 `me`。

#### 4.1.3 GET `/api/v1/user/user/member-stats`（本人）

个人中心会员卡片，替代前端写死的 `memberStats` 常量。

```json
{
  "points": 1280, "growthValue": 3600,
  "currentLevel": { "code": "SILVER", "name": "银卡", "need": 3000 },
  "nextLevel": { "code": "GOLD", "name": "金卡", "need": 6000, "gap": 2400 },
  "levels": [ { "code": "BRONZE", "name": "普通卡", "need": 0 }, { "code": "SILVER", "name": "银卡", "need": 3000 }, { "code": "GOLD", "name": "金卡", "need": 6000 } ],
  "checkinDays": 0,
  "orderCount": { "total": 6, "pendingPay": 1, "pendingShip": 1, "pendingRecv": 1, "completed": 3 }
}
```

- `greeting`（"早上好"）**由前端按时间生成**，接口不返回。
- 等级权益文案前端内置（§0.5 第 8 条），响应不含 `perk` 字段。
- `checkinDays` 恒 0——无签到表，`8205` 未开通，前端隐藏签到卡片。
- `orderCount` 是 §5.4 #6 的 `OrderCountVO`，由 user 经 Feign 从 shop 取回后**并入本响应**（P2）。口径与 §4.2.9 的 `OrderStatusCountVO` **不同**：用 `total` 而非 `all`，且**不含 `closed`**——个人中心只关心待办角标。`orderCount` 为 `null` 表示 shop 不可用（§7 降级），前端按 0 显示，本接口**不得**因此返回 404/500。

#### 4.1.4 地址 `/api/v1/user/address`（本人）

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/user/address` | **不分页**（上限 20 条），默认地址排首位，其余按 `updatedAt` desc |
| POST | `/api/v1/user/address` | 新增 |
| PUT | `/api/v1/user/address/{id}` | 修改 |
| DELETE | `/api/v1/user/address/{id}` | 软删（`deleted_at`） |
| PUT | `/api/v1/user/address/{id}/default` | 设为默认 |

地址对象：

```json
{
  "id": "3", "receiver": "张哲", "phone": "13800006620",
  "regionId": "3", "regionFullName": "浙江省 杭州市 西湖区",
  "detail": "文三路 101 号 3 幢 502 室", "postcode": null,
  "addressTag": "家", "isDefault": true,
  "createdAt": "2026-03-01 10:00:00", "updatedAt": "2026-10-02 18:22:10"
}
```

| 写侧字段 | 约束 | 错误码 |
| :-- | :-- | :-- |
| `receiver` | 1–20 字（服务层限，DB 是 `varchar(64)`） | `1303` |
| `phone` | `^1[3-9]\d{9}$` | `1304` |
| `regionId` | 必须存在且 `regionLevel ≥ 3` | `1306` |
| `detail` | 5–255 字 | `1305` |
| `postcode` | 可选，≤12 | `400` |
| `addressTag` | 可选，≤16，自由文本（`家/公司/父母` 或自定义，无 CHECK） | — |
| `isDefault` | boolean | — |

规则：
- 单用户地址上限 `address_max_count(20)`，超限 `1301`。
- 越权（`id` 不属于当前用户）与不存在**统一 `1307`**，不区分两者，避免探测他人地址是否存在。
- 设默认 = 同一事务内把该用户其它地址 `is_default=0`，再置目标为 1；`uk_default_per_user`（生成列 `default_uk`）是最终兜底，冲突转 `1302`。
- 列表返回**明文 `phone`**（本人编辑回填需要，§1.10）；订单快照里的收件人手机号一律脱敏。
- 订单创建后地址被删不影响订单（`ORDER_MAIN.receiver_*` 是不可变快照）。

---

### 4.2 商城域 `haiwu-shop`

登记资源：`/api/v1/shop/product`、`/api/v1/shop/product-category`、`/api/v1/shop/shop`、`/api/v1/shop/cart-item`、`/api/v1/shop/order-main`、`/api/v1/shop/payment`。
**不登记**：`/api/v1/shop/product-sku`（SKU 只在商详与购物车响应里内联，无独立对外接口）、`/api/v1/shop/order-item`（订单项随订单详情返回）。

#### 4.2.1 GET `/api/v1/shop/product`（免）

| 参数 | 类型 | 默认 | 说明 |
| :-- | :-- | :-- | :-- |
| `categoryId` | string | — | 一二级都可，二级精确、一级含子级 |
| `shopId` | string | — | v1.5 只有 1 家店 |
| `keyword` | string | — | 1–50 字，`name` + `subtitle` 模糊 |
| `sortBy` | string | `composite` | 白名单：`composite`(`sort_weight` desc, `soldCount` desc) / `sales` / `priceAsc` / `priceDesc` / `newest` |
| `page` `pageSize` | int | 1 / 20 | §1.8 |

只返回 `status='on_sale'` 且未软删的商品。`records` 项（**商品卡片 VO**）：

```json
{
  "id": "1001", "skuCode": "sku-chenpu", "name": "新会陈皮普洱礼盒", "subtitle": "180g×2罐 · 足火",
  "categoryName": "养生茶饮", "brandName": "海屋严选", "shopId": "1",
  "price": "79.90", "listPrice": "128.00", "stock": 86, "soldCount": 1240,
  "rating": "4.80", "positiveRate": "98.50", "reviewCount": 149,
  "tagNames": ["包邮", "12 期免息"], "mainImageFileId": "0", "imageAlt": "陈皮普洱礼盒正面",
  "freeShipping": true, "shipHours": 24
}
```

| 字段 | DB 来源 | 口径 |
| :-- | :-- | :-- |
| `skuCode` | `PRODUCT_SKU.sku_code` | **该商品的最低价 SKU 编码**（列表页需要它做本地素材映射 key，R12）；不是商品主键 |
| `price` / `listPrice` | `PRODUCT.price` / `list_price` | 冗余列 = 最低 SKU 价 / 划线价，服务端聚合，**写入只能经商品服务** |
| `stock` | `PRODUCT.stock` | = Σ SKU stock，聚合冗余 |
| `rating` | `PRODUCT.rating` `decimal(3,2)` | ⚠ 最大 9.99，实为 5 星制；无 CHECK，服务端写入需截断到 0–5 |
| `freeShipping` | `PRODUCT.free_shipping` tinyint | → boolean |
| `tall` | — | **不返回**。前端瀑布流布局标记，纯展示（DB 无此列） |
| `category`/`brand`/`image`/`imageAlt`/`specs` | — | 前端 mock 的 `category`(中文名)/`brand`/`image`(打包 URL)/`specs`(拼接串) 全部改名换义，见 §8 |

错误：`2001`（`categoryId` 不存在时不报错，返回空分页）。

#### 4.2.2 首页聚合（免）

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/shop/product/home-config` | 运营位：`quickEntries` + `floors`，源 `SYS_CONFIG.home_config_json` |
| GET | `/api/v1/shop/product/recommend?limit=8` | 首页主推，`limit` 1–12，排序 `composite` |
| GET | `/api/v1/shop/product/constitution-kit?constitution=气虚质` | **恒返回空数组**（无套组表，§0.5 第 12 条） |

`home-config` 响应：

```json
{
  "quickEntries": ["tongue", "blood-pressure", "tea", "moxa"],
  "floors": [ { "title": "当季食养", "categoryIds": ["1", "4"] }, { "title": "家用监测", "categoryIds": ["5"] } ]
}
```

- ⚠ `home_config_json` 里的 `categoryIds` 是**裸数字逻辑引用**（跨表无约束），响应转字符串；后端下发前应校验分类存在且 `status='active'`，不存在的 id **剔除**而不是报错。
- `quickEntries` 四个取值是前端约定的字符串，非 DB 枚举；对应的跳转路由由前端持有。
- **轮播 Banner 无数据源**：v1.5 无 `BANNER` 表，`home_config_json` 也不含它。前端 `banners` 常量继续内置，登记为 §7 第 15 条降级项。

#### 4.2.3 GET `/api/v1/shop/product/{id}`（免）

商品详情聚合接口。`{id}` 是商品主键。响应 = §4.2.1 卡片 VO 的全部字段 **+** 下列块：

```json
{
  "id": "1001", "name": "新会陈皮普洱礼盒", "price": "79.90",
  "description": "…Markdown 原文…",
  "gallery": [ { "fileId": "0", "alt": "正面", "imageType": "main", "width": 1200, "height": 1200, "sortOrder": 1 } ],
  "skuGroups": [ { "name": "规格", "hint": "影响价格", "values": [ { "name": "180g×2罐", "priceDelta": "0.00", "stock": 86 } ] } ],
  "skus": [ { "id": "512", "skuCode": "sku-chenpu", "skuName": "礼盒 250g×2", "specText": "礼盒 250g×2罐 · 足火",
              "specPath": ["烘焙度:足火", "规格:礼盒 250g×2罐"], "price": "128.00", "marketPrice": "168.00",
              "stock": 30, "sales": 210, "weightGram": 520, "status": "on_sale" } ],
  "attributes": [ { "label": "产地", "value": "广东新会" } ],
  "services": [ { "icon": "truck", "title": "发货", "line": "自营仓 24 小时内发出" } ],
  "highlights": [ { "title": "批次可查", "body": "每批附第三方检测报告" } ],
  "detailBlocks": [ { "title": "原料", "paras": ["…", "…"] } ],
  "shop": { "id": "1", "displayName": "海屋严选自营店", "shopType": "self", "positiveRate": "100.00", "shipHours": 24, "followerCount": 0 },
  "reviewTags": [ { "name": "回甘不涩", "count": 42, "sentiment": "pos" } ],
  "matching": [ { "constitution": "气虚质", "line": "理气健脾，适合久坐乏力", "score": 88 } ],
  "lowStockThreshold": 50
}
```

**规格选择契约（本文档定稿，前端必须照做）**：`skuGroups[].values[].name` 与 `skus[].specPath` 里的段严格一一对应（格式 `组名:值名`），`specPath` **按组名升序**。前端把已选组合按同规则拼 `specPath.join('|')` 即可唯一定位 SKU。`spec_combo_key` 是 DB 的索引兜底列，**不外泄**（§1.10）。

- `skuGroups` 源 `PRODUCT.spec_groups_json`，**只供渲染**；`skus[]` 源 `PRODUCT_SKU`，**是价格与库存的唯一权威**（`数据库设计v1.5.md` §1.9 已写明）。两者冲突时以 `skus[]` 为准，接口不做一致性兜底，由商品服务保证。
- `detailBlocks` 源 `PRODUCT.detail_blocks`；正文超 64KB 时改存 file-service → v1.5 不存在该服务，故 **v1.5 要求 `detail_blocks` 必须内联**，为空则前端不渲染详情段落。
- `matching` 源 `PRODUCT.matching_json`，`constitution` 取值受 §1.7 九体质常量约束。`score` 是 int（0–100），**不是 decimal**。
- ⚠ 前端 mock 的 `positiveRate`/`reviewCount`/`reviewTags` 是客户端算出来的（`reviewCount = round(sold×0.12) + 条数` 是假公式）。真接口：`positiveRate`/`reviewCount` 读 `PRODUCT` 统计列，`reviewTags` 读 `PRODUCT.review_tags_json`（运营预置），**评价列表本身未开通**（`8208`，§7 第 3 条）。前端必须删除那段假公式。
- 媒体扩展后优先使用 `mainImageUrl` / 图集 `url`；`mainImageFileId="0"` 的历史数据继续按 `skuCode` 查本地素材映射。

错误：`2001` 商品不存在；`2002` 已下架（`off_sale`）——**不是 404**，详情页需要展示「已下架」文案，响应 `data` 仍带商品概要。

#### 4.2.4 店铺 `/api/v1/shop/shop`（免）

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/shop/shop` | 分页列表（v1.5 种子仅 1 行，`status='open'`） |
| GET | `/api/v1/shop/shop/{id}` | 店铺详情 |
| GET | `/api/v1/shop/shop/{id}/products?page=&pageSize=&sortBy=` | 店内商品，复用 §4.2.1 VO |

```json
{
  "id": "1", "shopNo": "SHOP-HW-SELF-0001", "shopName": "海屋严选", "displayName": "海屋严选自营店",
  "brandName": "海屋严选", "shopType": "self", "tagline": "自建溯源，批次检验报告随单",
  "place": "浙江 杭州", "sinceYear": 2021, "followerCount": 0,
  "positiveRate": "100.00", "shipHours": 24, "mainImageFileId": "0",
  "qualifications": [ { "label": "营业执照", "value": "杭州市场监管 · 长期" } ],
  "notices": [ "自营仓发货，满 199 元包邮", "支持到货 30 天内质量换新" ],
  "status": "open"
}
```

- `shopType` CHECK 四值：`self` 平台自营 / `origin` 产地直供 / `direct` 品牌直营 / `distributor` 严选分销。前端 `tag` 字段即此值的中文映射，**由前端持有**。
- `followerCount` **恒 0**——无 `USER_FOLLOW` 表，`positive_rate` 是 `decimal(5,2)` 无 CHECK，服务端写入需自限 0–100。
- `qualifications`/`notices` 是 JSON 列，整块读写，从不按条件查。
- ⚠ 前端 `shopForProduct()` 用 `product.brand === shop.name` **字符串匹配**店铺。切换后关系由 `PRODUCT.shop_id` 外键（`fk_product_shop`）承载，匹配代码必须删除。
- 关注店铺按钮 → `8202`（§7 第 9 条）。

#### 4.2.5 购物车 `/api/v1/shop/cart-item`（本人）

`CART_ITEM` 只有 `sku_id` + `quantity` + `checked`，展示字段全部实时取商品表，因此 `GET` 是聚合接口。

| 方法 | 路径 | 请求 | 说明 |
| :-- | :-- | :-- | :-- |
| GET | `/api/v1/shop/cart-item` | — | 整车载荷（下附） |
| POST | `/api/v1/shop/cart-item` | `{skuId, quantity}` | 加购，`uk_user_sku` upsert 累加 |
| PUT | `/api/v1/shop/cart-item/{skuId}` | `{quantity}` | 改数量 |
| PUT | `/api/v1/shop/cart-item/{skuId}/checked` | `{checked}` | 勾选（**服务端持久化 `checked` 列**） |
| PUT | `/api/v1/shop/cart-item/check-all` | `{checked}` | 全选/全不选 |
| DELETE | `/api/v1/shop/cart-item/{skuId}` | — | 删一行 |
| POST | `/api/v1/shop/cart-item/batch-remove` | `{skuIds:[]}` | 批量删（清空选中用） |
| POST | `/api/v1/shop/cart-item/merge` | `{items:[{skuId,quantity}]}` | 登录后合并本地车 |

GET 响应：

```json
{
  "groups": [
    { "shopId": "1", "shopName": "海屋严选自营店", "shopType": "self",
      "lines": [
        { "skuId": "512", "productId": "1001", "skuCode": "sku-chenpu",
          "name": "新会陈皮普洱礼盒", "specText": "礼盒 250g×2罐 · 足火",
          "price": "128.00", "addedPrice": "138.00", "priceDropAmount": "10.00",
          "quantity": 2, "stock": 30, "checked": true,
          "productStatus": "on_sale", "skuStatus": "on_sale",
          "mainImageFileId": "0", "imageAlt": "陈皮普洱礼盒", "freeShipping": true }
      ] }
  ],
  "summary": {
    "count": 4, "selectedCount": 2,
    "goodsAmount": "256.00", "discountAmount": "0.00",
    "pointDeductAmount": "0.00", "freightAmount": "0.00", "payAmount": "256.00",
    "freeShipping": true, "thresholdGap": "0.00",
    "cartMaxLines": 50, "lowStockThreshold": 50,
    "applicableCoupons": []
  }
}
```

口径：
- `groups` 按 `SHOP` 分组，**依据 `PRODUCT.shop_id`**，不是品牌名匹配。
- `summary` 中金额一律**服务端按 `checked=1` 的行计算**，公式与 §1.5 一致；`freightAmount` 用 §1.5 运费规则。前端的 `subtotal`（未取整）与 `goodsTotal`（取整）双口径**统一废除**，只认 `goodsAmount`。
- `applicableCoupons` v1.5 **恒为 `[]`**（`8203`），`discountAmount` 恒 `"0.00"`。⚠ 前端 `Coupon.scope` 是中文自由文本且**从未参与过滤**，自动选券逻辑（取 value 最大者）在服务端不存在对应能力，切换后必须删除。
- `priceDropAmount` = `addedPrice − price`（正数表示降价），前端「比加入时降 ¥N」直接用它，不要自己减。
- `productStatus`/`skuStatus` 任一为 `off_sale` 时该行仍在响应里，但 `checked` 强制视为 `false`（不参与 `summary`），前端置灰并提示失效。
- 行数上限 `cart_max_lines(50)` → `2006`；数量范围 1–min(stock, 999) → `2008`；SKU 不存在 `2003`、已下架 `2004`。
- **未登录**：购物车存前端 localStorage，无任何接口可用；登录后 `merge`，冲突按数量相加（`数据库设计v1.5.md:824`），合并结果受同一 50 行上限约束，超限返回 `2006` 且**不写入任何行**（不做部分合并，避免用户误以为已同步）。

#### 4.2.6 POST `/api/v1/shop/order-main/preview`（本人）★ 金额唯一权威

结算预览。`/checkout` 页面进入即调用，`payAmount` 的一切展示都来自这里（R8）。

| 参数 | 类型 | 必填 | 说明 |
| :-- | :-- | :-- | :-- |
| `source` | string | 是 | `cart`（结算所有勾选行）/ `direct`（立即购买） |
| `skuId` | string | `direct` 必填 | — |
| `quantity` | int | `direct` 必填 | 1–min(stock,999) |
| `skuIds` | string[] | — | `direct` 多 SKU 时用（套组场景 v1.5 未开通） |
| `addressId` | string | 否 | 省略则取默认地址；无默认地址 → 响应 `address: null`，前端引导新建 |
| `deliveryType` | string | 否 | `express`（默认）/ `morning` / `pickup` |
| `deliverySlot` | string | 否 | 白名单由服务层常量校验（DB 无 CHECK） |
| `usedPoints` | int | 否 | 本次抵扣积分；省略 = 不抵扣 |

响应：

```json
{
  "address": { "id": "3", "receiver": "张哲", "phone": "13800006620",
               "regionFullName": "浙江省 杭州市 西湖区", "detail": "文三路 101 号", "addressTag": "家" },
  "items": [ { "skuId": "512", "productId": "1001", "name": "新会陈皮普洱礼盒", "specText": "礼盒 250g×2罐 · 足火",
               "price": "128.00", "quantity": 2, "subtotal": "256.00" } ],
  "goodsAmount": "256.00",
  "discountAmount": "0.00",
  "pointDeduct": { "availablePoints": 1280, "minPoints": 200, "maxAmount": "2.00",
                   "usedPoints": 0, "deductAmount": "0.00", "suggestedPoints": 200 },
  "freightAmount": "0.00",
  "payAmount": "256.00",
  "freeShipping": true, "thresholdGap": "0.00",
  "deliveryOptions": [
    { "type": "express", "label": "普通快递", "extraFee": "0.00", "note": "满 199 包邮，否则 8 元" },
    { "type": "morning", "label": "次晨达", "extraFee": "12.00", "note": "今日下单，次日 12 点前送达" },
    { "type": "pickup",  "label": "门店自提", "extraFee": "0.00", "note": "杭州西湖文三路店" }
  ],
  "deliverySlots": ["今日 18-20 时", "明日 9-13 时", "明日 18-21 时"],
  "coupons": [],
  "invoiceEnabled": true,
  "payDeadlineMinutes": 30,
  "priceChanged": [],
  "invalid": []
}
```

- `invalid[]`：下架/库存不足的行 `{skuId, reason: "off_sale"|"out_of_stock"}`，前端逐行标注。存在 `invalid` 时 `payAmount` 只按有效行计算。
- `pointDeduct.suggestedPoints` = 在不超 `maxAmount` 前提下的最优抵扣值，前端滑块默认值用它。
- `deliverySlots`（P2 新增）：可选配送时段，与下单时 `deliverySlot` 的校验白名单**是同一份**
  （`ShopConfigSupport.DELIVERY_SLOTS`）。前端必须用这里下发的值回传，**不得自建一份**——两侧各写一份
  的结果是任一侧调整后另一侧就 400。`deliveryOptions[].note` 里的门槛与运费同样由常量拼出，不写死数字。
- `discountAmount` 恒 `"0.00"`；`coupons` 恒 `[]`。
- 预览**不锁库存、不写库**，纯计算。有效期靠下单时的重算比对（`2009`）。

#### 4.2.7 POST `/api/v1/shop/order-main`（本人）

下单。请求体在 §4.2.6 之上增加：

| 参数 | 类型 | 必填 | 约束 |
| :-- | :-- | :-- | :-- |
| `clientToken` | string(36) | 是 | 前端 UUID，幂等键（§1.11） |
| `expectedPayAmount` | string | 是 | 来自 preview 的 `payAmount`，服务端重算不等即 `2009` |
| `remark` | string | 否 | ≤60 字（`ORDER_MAIN.remark varchar(60)`），超长 `2109` |
| `invoiceTitleType` | string | 否 | `personal` / `company`，CHECK 含 NULL |
| `invoiceTitle` | string | 否 | ≤128；`company` 时必填 → `2107` |
| `invoiceTaxNo` | string | 否 | ≤32；`company` 时必填 → `2107` |

响应 `data`：

```json
{ "id": "8801", "orderNo": "HW202610150912000123", "status": "pending_pay",
  "payAmount": "256.00", "payDeadlineAt": "2026-10-15 09:42:30", "payNo": "PAY202610150912000456" }
```

事务边界（P1 本地事务，P5 换 Seata AT，**契约不变**）：
1. 校验 `clientToken` 幂等 → 命中直接返回首次结果；
2. 重算金额，不等于 `expectedPayAmount` → `2009`，`data` 携带**最新 preview**；
3. 按 SKU 行扣库存（`UPDATE … WHERE stock >= ?`，受影响行数不足 → `2005` 并整体回滚）；
4. 写 `ORDER_MAIN`（`status='pending_pay'`，`pay_deadline_at = now + order_hold_minutes`，收货四项快照，`timeline_json` 初始 `submit` 节点 `isDone=true`）+ `ORDER_ITEM` 快照 + `PAYMENT`（`status='pending'`，`uk_order_id` 一单一记录）；
5. 抵扣积分时 `USER.points` 即时扣减（`used_points`/`point_deduct_amount` 落单）。

⚠ 库存策略定稿：**下单即扣减**，超时关闭或取消时回补（与 `数据库设计v1.5.md:825` 一致），不做「支付成功才扣」。拆单 `parent_order_no` v1.5 恒 NULL（一单一店）。

#### 4.2.8 GET `/api/v1/shop/order-main`（本人）

| 参数 | 说明 |
| :-- | :-- |
| `status` | `ORDER_MAIN.status` CHECK 五值之一；省略 = 全部 |
| `page` `pageSize` | §1.8 |

排序固定 `created_at DESC`。`records` 项（订单卡片 VO）：

```json
{
  "id": "8801", "orderNo": "HW202610150912000123", "status": "pending_pay",
  "shopId": "1", "shopName": "海屋严选自营店",
  "items": [ { "skuId": "512", "name": "新会陈皮普洱礼盒", "specText": "礼盒 250g×2罐 · 足火",
               "unitPrice": "128.00", "quantity": 2, "coverFileId": "0", "imageAlt": "陈皮普洱礼盒" } ],
  "itemKinds": 1, "totalQuantity": 2,
  "goodsAmount": "256.00", "discountAmount": "0.00", "pointDeductAmount": "0.00",
  "freightAmount": "0.00", "payAmount": "256.00",
  "createdAt": "2026-10-15 09:12:30", "payDeadlineAt": "2026-10-15 09:42:30",
  "actions": { "canPay": true, "canCancel": true, "canConfirm": false, "canRemindShip": false, "canRefund": false }
}
```

- `actions` 由服务端按状态机算（`pending_pay` 可支付/取消；`pending_recv` 可确认收货；`pending_ship` 可催发货；`canRefund` **恒 false**，售后未开通 `8201`）。前端不要再自己 `if status===` 猜（§0.5 各页的按钮逻辑统一到这一个字段）。
- `shopName` 是下单时的快照（`SHOP.display_name` 冗余），不随店铺改名变化。
- `items[]` 的 `unitPrice`/`coverFileId`/`imageAlt` 全部来自 `ORDER_ITEM` 快照列。⚠ 前端 `OrderItem.image` 是打包 URL、`specs` 是拼接串 → 切换为 `specText`（快照列）。

#### 4.2.9 GET `/api/v1/shop/order-main/status-count`（本人）

```json
{ "all": 6, "pendingPay": 1, "pendingShip": 1, "pendingRecv": 1, "completed": 2, "closed": 1 }
```

用于订单页 tab 角标，替代前端遍历 mock 数组计数。

#### 4.2.10 GET `/api/v1/shop/order-main/{id}`（本人）

在 §4.2.8 卡片 VO 之上增加：

| 块 | 字段 | 说明 |
| :-- | :-- | :-- |
| 收货 | `receiver: {name, phone(脱敏), regionText, detail}` | `receiver_*` 四列快照，**写入后不可变** |
| 项 | `items[]` 增 `price`（原价）、`subtotal`（原价小计）、`payAmount`（成交小计）、`discountAmount`、`refundedAmount`、`productId`、`skuCode`、`categoryId` | 两个小计口径见 §1.5 |
| 时间轴 | `timeline: [{nodeCode,nodeLabel,happenedAt,isDone,operatorType,sortOrder,remark}]` | 源 `timeline_json`；`nodeCode` **十二值不得改动**：`submit` `pay` `preparing` `outbound` `transport` `delivering` `received` `completed` `timeout_close` `cancelled` `refund` `remind_ship`；`operatorType ∈ {user,system,shop,admin}`；前端 `currentIdx` = `isDone=true` 的最大 `sortOrder`，**不由前端猜** |
| 物流 | `express: {company, no, state, eta, tracks:[{time,label,city}]}` 或 `null` | `state` 无 CHECK（`accepted/transporting/delivering/signed` 等）；`eta` 是**可读文本**不是 datetime；轨迹源 `express_tracks_json`，由运营或第三方回调写入，无独立发货单（§7 第 5 条） |
| 支付 | `payment: {payNo, payType, installmentTerms, status, amount, paidAmount, refundAmount, channelTradeNo, paidAt}` | `payType ∈ {wechat, alipay, huabei, balance}`；`status` CHECK 六值 |
| 发票 | `invoice: {titleType, title, taxNo}` 或 `null` | 只落快照三列，**无开票进度查询**（§7 第 4 条） |
| 取消 | `cancelType`（`user`/`timeout`/`admin`）、`cancelReason` | 仅 `closed` 单有值 |
| 其他 | `deliveryType`、`deliverySlot`、`remark`、`usedPoints`、`parentOrderNo`(恒 null)、`paidAt`/`shippedAt`/`receivedAt`/`completedAt`/`closedAt` | — |

错误：`2101` 不存在、`2103` 非本人、`400` 参数格式。

#### 4.2.11 订单动作（本人）

| 方法 | 路径 | 请求 | 前置状态 | 语义 |
| :-- | :-- | :-- | :-- | :-- |
| POST | `/api/v1/shop/order-main/{id}/cancel` | `{reasonCode?, reasonText?}` | `pending_pay`，或 `pending_ship` 且未发货整单退 | 置 `closed`、`cancel_type='user'`、**回补 SKU 库存**、**回退抵扣积分**、`PAYMENT.status='closed'`、时间轴追加 `cancelled`（超时场景由后台任务写 `timeout_close`） |
| POST | `/api/v1/shop/order-main/{id}/confirm-receipt` | — | `pending_recv` | 时间轴 `received` + `completed`，发放积分与成长值（§4.2.13） |
| POST | `/api/v1/shop/order-main/{id}/remind-ship` | — | `pending_ship` | 时间轴追加/更新 `remind_ship` 节点（`remark="已通知仓库优先处理"`，`operatorType='user'`），幂等：同日重复催单只更新不追加 |
| PUT | `/api/v1/shop/order-main/{id}/remark` | `{remark}` | `pending_pay` / `pending_ship` | ≤60 字，`2109` |

统一错误：`2101` 不存在、`2102` 状态不允许、`2103` 非本人、`2104` 已超时关闭。`data` 一律返回 `null`，前端重新拉详情。

**幂等与并发**：三个动作都要做状态机 CAS 更新（`UPDATE ORDER_MAIN SET status=? WHERE id=? AND status=?`），受影响行数 0 → `2102`。这既是幂等也是并发防线。

#### 4.2.12 支付 `/api/v1/shop/payment`

| 方法 | 路径 | 鉴权 | 说明 |
| :-- | :-- | :-- | :-- |
| POST | `/api/v1/shop/payment/prepay` | 本人 | 发起支付，返回渠道参数 |
| GET | `/api/v1/shop/payment/{orderId}` | 本人 | 支付状态轮询（`/order/success` 页用） |
| POST | `/api/v1/shop/payment/notify` | 免 | 渠道异步回调，幂等 + 验签 |
| POST | `/api/v1/shop/payment/mock-notify` | 本人 | **仅 dev profile 存在**，模拟回调成功 |

`prepay` 请求 `{orderId, payType, installmentTerms?}`（`installmentTerms` 仅 `huabei` 有意义，CHECK 0–24）。响应：

```json
{ "payNo": "PAY202610150912000456", "orderId": "8801", "amount": "256.00",
  "payType": "wechat", "status": "pending", "expireAt": "2026-10-15 09:42:30",
  "channel": { "mock": true, "hint": "调用 mock-notify 模拟支付成功" } }
```

`GET /{orderId}` 响应 `{ "payNo": "...", "status": "success", "paidAt": "...", "paidAmount": "256.00", "orderStatus": "pending_ship" }`。

回调语义（`notify`）：
- 幂等键 `uk_out_trade_no`；已 `success` 且金额一致 → 返回成功不重复记账（`2105` 仅在**金额不一致**时抛出，同时告警）。
- 金额与 `PAYMENT.amount` 不符 → 拒绝，**不改状态**。
- 成功后：`status='success'`、`paid_at`、`channel_trade_no`、`notify_at`、`ORDER_MAIN.status='pending_pay'→'pending_ship'`、时间轴 `pay` 节点。退款**不改写原记录**，只累加 `refund_amount` 并置 `partially_refunded`/`refunded`。
- v1.5 mock 渠道**不做验签**；真实渠道接入时验签是必做项，列为 `8215` 后期能力。

#### 4.2.13 积分与成长值口径

| 事件 | `points` | `growth_value` |
| :-- | :-- | :-- |
| 下单抵扣 | −`usedPoints` | 不变 |
| 取消/超时回退 | +`usedPoints`（回退抵扣） | 不变 |
| 确认收货 | +`floor(payAmount × pointsPerYuan)`（100 分/元） | +`floor(payAmount)` |
| 退款 | v1.5 不回收（无售后） | 不回收 |

⚠ **本条是本文档新增的定稿裁决 R15**（见 §0 表）：成长值按 **1 元 = 1 成长值**，与积分的 1 元 = 100 分**不同基数**。理由：`level_silver_growth=3000` / `level_gold_growth=6000`，若成长值也用 100 基数，30 元即银卡、60 元即金卡，等级门槛失效。该口径此前在任何文档中都未定义，**产品已于 2026-10-23 确认**，P2 起由 shop 的确认收货调用 `UserClient.grantGrowth` 发放（`growth = floor(payAmount)`，`bizId = orderNo`，幂等由 user 侧 Redis 键承担）。

发放链路：`确认收货` 时先本地事务更新 `USER`（P1 由 shop 服务经 `UserClient` 内部接口写，见 §5），P5 后改由 RabbitMQ 异步 + 业务唯一键幂等（积分流水按 `order_id` 唯一，**不新建幂等表**）。重复投递不重复加分是 P5 退出标准。

---

### 4.3 健康域 `haiwu-health`

登记资源：`/api/v1/health/health-profile`、`/api/v1/health/vital-sign-record`、`/api/v1/health/physical-exam-report`、`/api/v1/health/care-plan`。
**不登记**：`/api/v1/health/exam-item-result`（指标项随报告详情返回）。

#### 4.3.1 健康档案

| 方法 | 路径 | 鉴权 | 说明 |
| :-- | :-- | :-- | :-- |
| POST | `/api/v1/health/health-profile` | 本人 | 建档，`uk_user_id` 幂等 upsert（R11） |
| GET | `/api/v1/health/health-profile/me` | 本人 | 档案详情 |
| PUT | `/api/v1/health/health-profile/me` | 本人 | 更新可编辑字段 |

档案响应：

```json
{
  "id": "12", "userId": "128", "status": "active",
  "gender": 1, "heightCm": "175.0", "targetWeightKg": "68.00",
  "currentWeightKg": "71.20", "weightSourceMeasuredAt": "2026-10-14 07:30:00",
  "bloodType": "A", "age": 34,
  "allergyHistory": ["青霉素"], "chronicDisease": ["高血压"], "medicalHistory": [],
  "mainConstitution": "气虚质", "mainSyndrome": "脾肺气虚",
  "constitutionSource": "questionnaire", "constitutionAt": "2026-10-12 20:05:00"
}
```

| 字段 | 来源 | 口径 |
| :-- | :-- | :-- |
| `heightCm` | `height_cm` `decimal(5,1)` | 字符串 `"175.0"`（R4，**保留一位小数**） |
| `currentWeightKg` | 派生：`VITAL_SIGN_RECORD` 中 `type='weight'` 的**最新** `value1` | 无记录则 `null`。⚠ 档案表没有当前体重列，前端 `profile` mock 里也没有，别去 `HEALTH_PROFILE` 找 |
| `age` | 派生：`USER.birth_date` | 服务端算整岁；`birthDate` 为空则 `null` |
| `bloodType` | `blood_type` `varchar(10)` | 无 CHECK，白名单 `{A,B,AB,O}` + null，接口层校验（§1.7） |
| `mainConstitution` 等 | `main_constitution`/`main_syndrome`/`constitution_source`/`constitution_at` | **只读**（写侧见下） |
| `status` | CHECK `active`/`merged`/`archived` | 非 `active` 时其余读接口仍可用，但 `activePlan` 一律 `null` |

`POST` 建档请求（全部可选，缺省取 `USER` 现值）：`gender`、`heightCm`、`targetWeightKg`、`bloodType`、`allergyHistory[]`、`chronicDisease[]`、`medicalHistory[]`。已存在档案时返回现有档案（**幂等，不报错**）。

`PUT` 允许同上字段。**拒绝写入**（收到即忽略，不报错）：`mainConstitution`、`mainSyndrome`、`constitutionSource`、`constitutionAt`——体质判定结果只能由 §4.4 的分析流程经内部接口回写，防止前端伪造体质。
数组校验：过敏史单元素 ≤64 字、每类 ≤50 项（`数据库设计v1.5.md` 服务层约定），血型白名单 `{A,B,AB,O}`+null，违反 → `3002`。
`GET /health-profile/me` 在无档案时返回 `code=0`、`data: null`（**不报错**），前端据此走建档引导；`3001` 只用于按 `profileId` 访问与内部回写（§5.4）。

#### 4.3.2 体征记录

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/health/vital-sign-record/cards` | **仪表盘五卡**（替代前端 `vitalCards` 常量） |
| GET | `/api/v1/health/vital-sign-record/trend?type=blood_pressure&days=14` | 趋势点列 |
| GET | `/api/v1/health/vital-sign-record?type=&startDate=&endDate=&page=&pageSize=` | 明细分页 |
| POST | `/api/v1/health/vital-sign-record` | 单条录入 |
| POST | `/api/v1/health/vital-sign-record/batch` | 批量录入（≤200 条） |
| DELETE | `/api/v1/health/vital-sign-record/{id}` | 删除自己的记录 |

五卡响应 `records` 项：

```json
{
  "type": "blood_pressure", "label": "血压", "unit": "mmHg",
  "value1": "132.00", "value2": "84.00",
  "displayValue": "132/84",
  "measuredAt": "2026-10-15 07:30:00",
  "prevValue1": "128.00", "prevValue2": "83.00",
  "delta1": "4.00", "delta2": "1.00",
  "trend": "up", "abnormalState": "watch",
  "note": "晨起偏高，建议连续三晨复测",
  "recordCount": 14
}
```

| 字段 | 口径 |
| :-- | :-- |
| `type` | CHECK 五值 `blood_pressure` `blood_sugar` `weight` `sleep` `heart_rate`，**固定按此顺序返回 5 项**，无数据也返回（`value1=null`） |
| `value1` / `value2` | `decimal(10,2)` 字符串。**血压 `value1`=收缩压、`value2`=舒张压；其余类型 `value2` 必须为 `null`**（写入违反 → `3102`） |
| `displayValue` | 服务端给的展示串（血压 `"132/84"`，其余去尾零 `"71.2"`）。**这是唯一允许服务端拼展示语义的字段**，因为血压的双值拼接规则不该让前端各自实现 |
| `delta1`/`delta2` | 最新值减上一次值，可为负字符串 `"-0.20"`。前端 mock 的 `delta` 字段混合了 `"+4 / +1"` 与 `"持平"` 两种语义，**切换后废除**，用数值 + `trend` |
| `trend` | `up` / `down` / `flat`（差值绝对值 < 该类型阈值时 `flat`） |
| `abnormalState` | CHECK `normal` `watch` `high` `low`。⚠ **v1.5 无阈值表**，判定规则是服务层常量（血压 ≥140/90 → `high`，130–139/85–89 → `watch`；其余类型同理），常量表随实现进 Nacos 配置，不进 DB。本文档不承诺医学准确性 |
| `note` | 服务端文案，`varchar(255)`；无建议时 `null` |

趋势响应：`{ "type": "blood_pressure", "unit": "mmHg", "days": 14, "points": [ { "measuredAt": "2026-10-02 07:30:00", "day": "10-02", "value1": "130.00", "value2": "83.00" } ] }`。
- ⚠ 前端 `weightSeries: number[]` / `sleepSeries: number[]` 是**无日期的裸数组**，切换后统一走本接口的 `points[]`（含 `measuredAt`）。`day`（`"MM-DD"`，无年份）字段保留给 X 轴标签，但**年份信息只有 `measuredAt`**，跨年图表必须用 `measuredAt`。
- 同类型同时刻允许多条（`VITAL_SIGN_RECORD` 无唯一键），趋势按 `measured_at` 升序返回全部点，前端自行取日内最后一条。

写入请求：

| 参数 | 类型 | 必填 | 约束 |
| :-- | :-- | :-- | :-- |
| `type` | string | 是 | 五值之一，否则 `3101` |
| `value1` | string(decimal) | 是 | 非负，超 `decimal(10,2)` 上限 → `400` |
| `value2` | string | 血压必填 | 非血压类型传入 → `3102` |
| `unit` | string | 是 | 服务层按 `type` 校验：`mmHg` `mmol/L` `kg` `小时` `次/分`（DB 无 CHECK） |
| `measuredAt` | string | 是 | `yyyy-MM-dd HH:mm:ss`，**不得晚于当前时间**（`3103`）、不得早于 5 年前 |
| `source` | string | 否 | CHECK `manual`(默认) `device` `ai` `import`。**v1.5 只接受 `manual`**，其余值 → `8206`（设备与导入未接入） |
| `remark` | string | 否 | ≤255 |

⚠ `deviceName`/`deviceId` **不写入参**：`USER_DEVICE` 表不存在（悬空引用），设备绑定列表恒空数组（`8206`），但 `device_name varchar(64)` 允许由手工记录填写——v1.5 决定**接口不接受**，避免前端出现无法校验的自由文本链路。

#### 4.3.3 体检报告

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/health/physical-exam-report?page=&pageSize=` | 列表，排序 `report_date DESC, id DESC` |
| GET | `/api/v1/health/physical-exam-report/{id}` | 详情（含全部指标项） |
| POST | `/api/v1/health/physical-exam-report` | 手工录入报告头 + 指标项 |
| PUT | `/api/v1/health/physical-exam-report/{id}` | 修改（仅 `source='manual'`） |
| DELETE | `/api/v1/health/physical-exam-report/{id}` | 删除（指标项 `ON DELETE CASCADE`） |

列表项：`{ id, reportNo, hospital, reportDate, itemCount, abnormalCount, summary, source, parseStatus }`。
详情增：`conclusion`、`parsedAt`、`items[]`。指标项：

```json
{ "id": "9001", "itemGroup": "血脂四项", "itemName": "低密度脂蛋白胆固醇", "shortName": "LDL-C",
  "itemValue": "3.62", "unit": "mmol/L", "refText": "< 3.37",
  "numericValue": "3.6200", "refLow": null, "refHigh": "3.3700",
  "abnormalFlag": "high", "sortOrder": 12,
  "westernInterpretation": "…", "tcmInterpretation": "…" }
```

| 字段 | 口径 |
| :-- | :-- |
| `itemValue` / `refText` | **原文字符串**，兼容 `"阴性"`、`"+"`、`"< 3.37"`。前端 mock 的 `value`/`reference` 即此二者 |
| `numericValue` / `refLow` / `refHigh` | `decimal(12,4)` → 字符串，**四位小数**（`"3.6200"`），展示需去尾零。非数值型结果时为 `null` |
| `abnormalFlag` | CHECK `normal` `high` `low` `critical`（⚠ 比前端 `ExamItem.flag` 多一个 `critical`，前端映射表必须补，否则渲染成 `undefined`） |
| `shortName` | `varchar(32)` NOT NULL，**同一报告内唯一仅服务层校验**（无 uk） |
| `itemCount` / `abnormalCount` | 聚合回写列，列表读它不 COUNT；写指标项时服务端负责同步 |

写入：`{ reportNo?, hospital?, reportDate(必填), summary?, conclusion?, items:[{itemName, shortName, itemValue, unit?, refText?, numericValue?, refLow?, refHigh?, abnormalFlag?, itemGroup?, westernInterpretation?, tcmInterpretation?, sortOrder?}] }`
错误：`3201` 报告不存在、`3202` `report_no` 重复（`uk_report_no`）、`3203` 指标项缺 `itemName`/`shortName`/`itemValue`。
`source` 固定 `manual`、`parseStatus` 直接置 `parsed`（OCR/导入 → `8212`）。⚠ `parse_status` CHECK 四值 `pending` `parsing` `parsed` `failed` 保留给真实解析能力，v1.5 只产出 `parsed`。

#### 4.3.4 调理方案

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/health/care-plan/active` | 当前生效方案，无则 `data: null` |
| GET | `/api/v1/health/care-plan?page=&pageSize=` | 历史方案（含 `archived`） |
| GET | `/api/v1/health/care-plan/{id}` | 详情 |

**只读**。方案的创建由 §4.4 分析完成后经内部接口 `POST /internal/v1/health/care-plan` 生成（`source='ai_tongue'`），运营手工方案 v1.5 未开通。

```json
{
  "id": "77", "title": "益气健脾调理方案", "constitutionType": "气虚质", "syndrome": "脾肺气虚",
  "source": "ai_tongue", "sourceAnalysisId": "55", "status": "active",
  "validFrom": "2026-10-12", "validTo": null, "summary": "…",
  "adviceGroups": [
    { "groupCode": "diet", "groupTitle": "饮食", "icon": "bowl-food",
      "content": ["早餐加山药小米粥", "黄芪 10g 代茶饮"], "evidence": "问卷 QX1/QX3 得分 ≥4" }
  ],
  "products": [ { "productId": "1001", "skuId": "512", "reason": "理气健脾", "sortOrder": 1,
                  "name": "新会陈皮普洱礼盒", "price": "79.90", "imageAlt": "陈皮普洱礼盒" } ]
}
```

- `adviceGroups[].groupCode` 白名单 `diet` `exercise` `acupoint` `routine` `other`（DB 无 CHECK，§1.9 已定），违反 `3302`；条目总数 ≤40，违反 `3303`。
- **P3 自动生成方案的 `products` 恒 `[]`**：尚无「体质 → 商品」选品源。以下为已有商品引用的渲染契约，不代表自动推荐已上线。
- `products[]` 源 `CARE_PLAN.products_json`，v1.5 **无 `kitId`**（套组在 v2）；`name`/`price` 由 shop 服务实时补（§5 `ShopClient`），商品已下架时 `name` 保留、`price` 取当前值、增 `offShelf: true`。
- 一档案一份 active：`uk_active_per_profile`（生成列 `active_uk`），冲突 `3304`。
- ⚠ 前端 `CarePlan.updatedAt` 语义是「方案更新日期」，DB 无此业务列 → 切换后用 `validFrom` + `createdAt`，前端类型删字段。
- `constitutionType` 取值受 §1.7 九体质常量约束（无 CHECK，服务层白名单）。

---

### 4.4 AI 域 `haiwu-ai`

> Q5 决策：**v1.5 不做图像识别**，体质判定来自问卷。但表结构要求 `TONGUE_RECORD.image_file_id NOT NULL` 且 `TONGUE_ANALYSIS.tongue_record_id` 1:1 必填，因此流程仍要建记录。定稿见 R12：`imageFileId` 恒 `"0"`，`captureSource` 沿用 `camera`（CHECK 只允许 `camera`/`upload`，不违反约束），语义为「问卷自评记录」。图像采集与分析能力整体登记为 §7 第 17 条未开通。

登记资源：`/api/v1/ai/tongue-record`、`/api/v1/ai/tongue-analysis`。

#### 4.4.1 舌象记录

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| POST | `/api/v1/ai/tongue-record` | 开始一次测评，建记录（`status='pending'`，`progress=0`） |
| GET | `/api/v1/ai/tongue-record/{id}` | 状态轮询 |
| GET | `/api/v1/ai/tongue-record?page=&pageSize=` | 历史列表，排序 `capture_time DESC` |

`POST` 请求：`{ captureTime?, captureSource?, deviceInfo?, environment?: {device, light, distance} }`，**全部可选**（v1.5 无图像，`captureTime` 缺省取服务端当前时间，落 `capture_time` NOT NULL 列）。
响应：`{ "id": "66", "status": "pending", "progress": 0, "captureTime": "2026-10-15 10:00:00" }`。

记录对象：

```json
{ "id": "66", "userId": "128", "healthProfileId": "12",
  "imageFileId": "0", "sublingualFileId": null,
  "captureSource": "camera", "captureTime": "2026-10-15 10:00:00",
  "deviceInfo": "iPhone 15 / 室内自然光", "environment": { "device": "iPhone 15", "light": "自然光", "distance": "20cm" },
  "status": "analyzed", "progress": 100,
  "failReasonCode": null, "failReason": null, "retryCount": 0,
  "analysisDurationMs": 820, "analysisId": "55",
  "createdAt": "2026-10-15 10:00:00" }
```

| 字段 | 口径 |
| :-- | :-- |
| `status` | CHECK `pending` `analyzing` `analyzed` `failed`，**四步进度 25/50/75/100**（DB 注释即前端 4 步），`progress` 为 int 0–100 |
| `failReasonCode` | CHECK 五值 `low_light` `blur` `no_tongue` `timeout` `engine_error`。**v1.5 只可能产出 `timeout` 与 `engine_error`**（前三个是图像质量判定，属未开通能力） |
| `analysisId` | 派生：`TONGUE_ANALYSIS.tongue_record_id` 反查；未产出时 `null` |
| `imageFileId` | **恒 `"0"`**（R12），前端继续用本地素材占位图 |

错误：`5001` 记录不存在（含非本人，统一 `5001` 不泄露他人数据存在性）。

#### 4.4.2 问卷判定（受理态响应，P3 同步执行）

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| POST | `/api/v1/ai/tongue-analysis/execute` | 提交问卷答案，触发分析 |
| GET | `/api/v1/ai/tongue-analysis/latest` | 最新一次分析结果（报告页首屏） |
| GET | `/api/v1/ai/tongue-analysis/{id}` | 指定分析（`/ai/report/:id`） |
| GET | `/api/v1/ai/tongue-analysis?recordId=` | 按记录查 |

`execute` 请求：

```json
{
  "recordId": "66",
  "questionnaireVersion": "1.0",
  "answers": [
    { "code": "QX1", "score": 4 }, { "code": "QY1", "score": 2 },
    { "code": "QYU1", "score": 2 }, { "code": "QS1", "score": 3 },
    { "code": "QR1", "score": 2 }, { "code": "QYIN1", "score": 2 },
    { "code": "QXUE1", "score": 1 }, { "code": "QTE1", "score": 1 },
    { "code": "QP1", "score": 4 }
  ]
}
```

- 响应保持受理态快照：`{ "recordId": "66", "status": "analyzing", "progress": 25, "pollAfterMs": 800 }`。**P3 实际在请求内同步完成计分、结果落库与 health Feign 副作用后才返回，并非异步队列或立即返回**（仍受网关 10s 超时红线约束）。首次轮询通常已为 `analyzed/100`，50/75 中间进度不保证可观测。
- 客户端随后轮询 `GET /api/v1/ai/tongue-record/{recordId}` 直到 `status ∈ {analyzed, failed}`。
- 量表由 §3.1 的 `constitution_questionnaire_json` 下发（`GET /api/v1/user/sys-config/public`），`questionnaireVersion` 必须与后端静态量表版本一致，否则 `5004`。**当前是 1.0 版 9 题演示量表（每体质 1 题），非完整临床量表**；后端使用 `QuestionnaireScale` 静态定义，不实时读 SYS_CONFIG，改配置须同步代码版本。
- `answers[].code` 必须覆盖该版本量表全部题目，缺失 → `400`；`score` 必须在量表 `scale.min..max` 内。
- 状态机：仅 `status='pending'` 或 `failed`（且 `retryCount < 3`）可执行；`analyzing` 中重复提交 → `5005`（不重跑，返回当前进度）；`analyzed` 后重复提交 → `5002`。

`GET /latest` 与 `GET /{id}` 响应（**报告页唯一数据源**）：

```json
{
  "id": "55", "tongueRecordId": "66",
  "primaryConstitution": "气虚质", "secondaryConstitution": "痰湿质",
  "constitutionScores": [
    { "name": "气虚质", "score": 78, "rank": 1 },
    { "name": "痰湿质", "score": 61, "rank": 2 },
    { "name": "阳虚质", "score": 40, "rank": 3 },
    { "name": "平和质", "score": 35, "rank": 4 },
    { "name": "湿热质", "score": 30, "rank": 5 },
    { "name": "气郁质", "score": 28, "rank": 6 },
    { "name": "阴虚质", "score": 22, "rank": 7 },
    { "name": "血瘀质", "score": 18, "rank": 8 },
    { "name": "特禀质", "score": 10, "rank": 9 }
  ],
  "confidence": null,
  "tongueColor": null, "tongueShape": null, "coatingColor": null, "coatingThickness": null,
  "toothMark": null, "sublingualVein": null,
  "features": [], "causes": [ { "cause": "久坐少动", "evidence": "问卷 QX5" } ],
  "syndrome": "脾肺气虚", "summary": "…", "suggestion": "…",
  "engineCode": "questionnaire", "engineVersion": "1.0",
  "analyzedAt": "2026-10-15 10:00:08"
}
```

硬约束：
- **量表版本没有独立列**：`TONGUE_ANALYSIS` 的全部 23 列里不存在 `questionnaire_version`，定稿用 **`engine_code='questionnaire'` + `engine_version=量表 version`** 承载（两列都是 `varchar`，语义天然契合），响应**不再单出 `questionnaireVersion` 字段**。前端提交的 `questionnaireVersion` 是入参，落库即 `engine_version`；**不为版本漂移加第 469 列**。
- `constitutionScores` **必须恰好 9 个元素，顺序按 §1.7 常量**（不是按 `score` 排序！`rank` 才是名次字段，由服务端算）。前端雷达图顶点顺序与之一一对应，两边都不得自行排序（`数据库设计v1.5.md:249`）。`score` 是 int 0–100。
- `confidence` 列保留 `decimal(5,2)`，但 **P3 问卷结果恒 `null`，没有置信度公式，不以得分冒充置信度**；前端不显示置信度区块。未来有生产者时非空值才按 R4 返回 decimal 字符串。
- ⚠ **六个中文特征列（`tongueColor`/`tongueShape`/`coatingColor`/`coatingThickness`/`toothMark`/`sublingualVein`）v1.5 全部返回 `null`**——它们是图像识别产物，`TONGUE_ANALYSIS` 一个 CHECK 都没有，取值白名单（`淡白/淡红/红/绛` 等）只在后期识别能力接入时才有生产者。前端 `TongueAnalysis` 类型里这些字段的必填假设必须改为可空，报告页要处理空值态。
- `features[]` 与 `causes[]` 源 `feature_json` / `cause_analysis`。形状：**`features: string[]`（特征描述短语）、`causes: [{cause, evidence}]`**，已同步进 `数据库设计v1.5.md` §1.9 的 JSON 约定表（v1.5 下 `features` 恒 `[]`、`causes` 由问卷判定函数产出）。
- `suggestion varchar(512)`、`summary` 是 `text`。
- 副作用：AI 本地事务仅写分析结果与记录状态；提交后在事务外依次调用 §5 `HealthClient.writebackConstitution` 回写 `HEALTH_PROFILE.main_constitution` / `main_syndrome` / `constitution_source='questionnaire'` / `constitution_at`，以及 `createCarePlan` 自动生成 `CARE_PLAN`（`source='ai_tongue'`，新 active、旧 active 归档由 health 自己的本地事务完成）。**两次 Feign 调用各自失败只记日志、不抛出、不回滚已落库的分析**；P3 无跨服务原子性或自动补偿保证。
- 体质人群分布 → `8209`（无 `TONGUE_CONSTITUTION_SCORE` 表，报告页只展示本人 9 维）。

---

### 4.5 社区域 `haiwu-community`

登记资源：`/api/v1/community/community-post`、`/api/v1/community/post-comment`、`/api/v1/community/community-topic`、`/api/v1/community/user-like`、`/api/v1/community/user-favorite`、`/api/v1/community/post-media`（只读内联）。
**不登记**：`/api/v1/community/sensitive-word`（§3.5）。
⚠ 命名叠词是现状（R9）：`/community/community-post`、`/community/community-topic`。

**可见帖铁律**：所有读接口只返回 `status='published' AND audit_status='approved'`（`04_community.sql:121` 注释原文）。作者查自己的草稿需要 `GET /community-post/mine`（登记于 §4.5.1）。

#### 4.5.1 feed 与详情

P4 网关增补：公开社区 GET 无 Authorization 时匿名放行；携带 Authorization 时必须验签、校验用户状态后注入用户上下文，供点赞/收藏态补全。非法/过期 token 返回 401，前端按统一续期机制处理。`mine` 不属于公开详情通配白名单。

| 方法 | 路径 | 鉴权 | 说明 |
| :-- | :-- | :-- | :-- |
| GET | `/api/v1/community/community-post?topicId=&type=&sortBy=latest|hot&page=&pageSize=` | 免 | feed 分页 |
| GET | `/api/v1/community/community-post/mine?status=&page=&pageSize=` | 本人 | 我的帖子（含 `pending`/`rejected`/`deleted`），发帖后查看审核态用 |
| GET | `/api/v1/community/community-post/{id}` | 免 | 详情，`viewCount` 自增 |
| POST | `/api/v1/community/community-post` | 本人 | 发布 |
| DELETE | `/api/v1/community/community-post/{id}` | 本人（作者） | 软删：`status='deleted'` + `deleted_at` |

feed 项：

```json
{
  "id": "91", "type": "share", "title": "八段锦两周，晨起血压变化记录",
  "summary": "连续打卡 14 天，把每天的数据贴出来…",
  "author": { "userId": "128", "name": "阿哲", "tag": "气虚质" },
  "createdAt": "2026-10-15 07:41:00",
  "likeCount": 36, "commentCount": 8, "favoriteCount": 5, "viewCount": 412,
  "answeredCount": 0, "topicId": "4", "topicName": "运动调理",
  "media": [], "isTop": false, "relatedProductCount": 1,
  "liked": false, "favorited": false
}
```

| 字段 | 口径 |
| :-- | :-- |
| `type` | CHECK `share` `qa` |
| `createdAt` | **绝对时间**（R6）。前端 mock 的 `"2 小时前"` 由 formatter 生成 |
| `author.tag` | 源 `COMMUNITY_POST.constitution_tag`（发布时快照，九体质常量）。**仅帖子有**；评论作者的 `tag` 恒 `null`（`POST_COMMENT` 无对应列，DB 无处存放） |
| `author.initials` | **不返回**，前端按 `name` 取首字母（纯展示逻辑） |
| `media[]` | v1.5 **恒 `[]`**（`8213`，R12）。`POST_MEDIA` 表保留但无写入路径 |
| `liked` / `favorited` | 免鉴权访问时恒 `false`；已鉴权时批量查 `USER_LIKE`/`USER_FAVORITE` 补 |
| `answeredCount` | 仅 `type='qa'` 有值 = `role='expert' AND status='published'` 的行数；`share` 帖为 `null` |
| `relatedProductCount` | `related_product_ids_json` 的元素个数，详情才返回完整数组 |

详情响应 = feed 项 **+**：

| 块 | 字段 | 说明 |
| :-- | :-- | :-- |
| 正文 | `content`（**Markdown 原文**） | ⚠ 前端 `PostDetail.paras: string[]` 与 `table: {head, rows}` 是 mock 合成的渲染结构。切换后**只返回 `content`**，Markdown 解析/表格渲染归前端（`marked` 或自建渲染器），两个字段删除 |
| 标签 | `tagNames: string[]` | 源 `tag_names_json`，≤5 个、单个 ≤8 字 |
| 关联商品 | `relatedProducts: [{productId, skuId, remark, name, price, imageAlt, offShelf}]` | ≤3 个；`name`/`price` 由 §5 `ShopClient` 实时补，商品下架 `offShelf=true` 且**不隐藏关联块** |
| 审核 | `auditStatus`、`auditReason`、`hitWords[]` | **仅 `mine` 接口返回**，公开详情不含审核痕迹 |
| 专家回答 | `answers: [Comment 结构]` | `role='expert' AND status='published'`，按 `accepted DESC, created_at ASC` |
| 评论 | 不内联，走 §4.5.2 分页接口 | — |
| 状态 | `status`（`draft`/`published`/`hidden`/`deleted`）、`publishedAt`、`lastCommentAt`、`disclosed` | 公开详情恒 `published` |

#### 4.5.2 评论

| 方法 | 路径 | 说明 |
| :-- | :-- | :-- |
| GET | `/api/v1/community/community-post/{id}/comments?page=&pageSize=` | 顶层楼层分页，每层内嵌 `children[]`（第二层，全量返回不分页） |
| POST | `/api/v1/community/community-post/{id}/comments` | 发评论/回复，`{content, parentId?}` |
| DELETE | `/api/v1/community/post-comment/{id}` | 本人或帖作者可删（`status='deleted'`） |
| PUT | `/api/v1/community/post-comment/{id}/accepted` | 帖作者采纳/取消采纳 `{accepted: bool}` |

评论对象：

```json
{ "id": "3301", "postId": "91", "parentId": null, "rootId": null,
  "floorNo": 3, "replyNo": 0, "role": "expert",
  "author": { "userId": "201", "name": "李医师", "tag": null, "initials": "L" },
  "expertTitle": "中医内科 主治", "organization": "杭州市西湖区中医院",
  "content": "…", "likeCount": 12, "liked": false, "replyCount": 2,
  "accepted": true, "status": "published", "createdAt": "2026-10-15 08:02:00",
  "children": [ { "id": "3302", "parentId": "3301", "rootId": "3301", "floorNo": 0, "replyNo": 1,
                  "role": "author", "author": { "userId": "128", "name": "阿哲", "tag": null },
                  "content": "收到，谢谢医生", "likeCount": 1, "liked": false,
                  "accepted": false, "children": [] } ] }
```

规则（全部来自 `POST_COMMENT` 约束）：
- **最多两层**：`parentId` 指向子评论 → `4103`（禁止三级嵌套）。`rootId` 由服务端算，写侧不接受。
- `floorNo` 顶层从 1 递增，子评论为 0；`replyNo` 子评论内序号。前端 mock 的 `floor` 即 `floorNo`。
- `content` ≤300 字（前端 `Comment` 语义），DB 列 `varchar(500)` 留余量，超 300 → `4102`。审核复用敏感词 `scope='comment'` → `4221`。
- `role` CHECK `user` `author` `expert`：`author` = 帖子作者本人的回复（服务端自动判定），`expert` 需 `EXPERT` 角色（`4105`）且**只能出现在 `type='qa'` 帖下**（`4106`），此时 `expertTitle`/`organization` 可填。
- 采纳：`uk_accepted_per_post`（生成列 `accepted_uk`）保证一帖一个。重复采纳他人 → `4104`；**取消采纳用 `accepted=false`，不是软删**（软删后生成列仍占位会导致再采纳失败——这是实现必须避开的坑）。
- `accepted=true` 的回答在 `answers[]` 中排首位，同时保留在 `children` 之外的顶层列表。

#### 4.5.3 发布与审核

`POST /api/v1/community/community-post` 请求：

| 参数 | 类型 | 必填 | 约束 |
| :-- | :-- | :-- | :-- |
| `type` | string | 是 | `share` / `qa` |
| `title` | string | 是 | **6–40 字**（`postLimits`，DB 列 `varchar(128)` 可空但服务层必填）→ `4003` |
| `content` | string | 是 | **20–1000 字** Markdown → `4004` |
| `topicId` | string | 是 | 必须存在且 `status='active'` → `4002` |
| `tagNames` | string[] | 否 | ≤5 个（`community_tag_max`）、单个 ≤8 字 → `4005` |
| `constitution` | string | 否 | 九体质常量之一 → 落 `constitution_tag` |
| `disclosed` | boolean | 是 | **必须为 `true`**，未勾选不允许发布 → `4006` |
| `relatedProducts` | `[{productId, skuId?, remark?}]` | 否 | ≤3 → `4007` |
| `media` | — | — | **v1.5 不接受**，传入即忽略（`8213`）。`community_media_max(3)` 保留给后期 |

审核执行（写库前，词表本地缓存 60 秒）：
1. `title + content` 拼接送检；
2. 命中任一 `action='reject'` → **不落库**，返回 `4221` + `data: {hitWords: ["根治"], suggestions: [...]}`，前端回显命中词；开关 `community_banned_claims_enabled=false` 时跳过本步；
3. 仅命中 `action='review'` → 落库 `status='published'`、`audit_status='pending'`，返回 `data.auditStatus='pending'` 并附 `4222` 提示文案；
4. 无命中 → `audit_status='approved'`，`published_at=now()`，即时可见。

⚠ **必须现在解决的真实矛盾**：v1.5 **没有运营后台**（`OPERATION` 角色无任何接口），因此第 3 步产生的 `pending` 帖**永远不会被人工放行**，用户会看到「发帖成功但看不到」。定稿：**v1.5 把 `action='review'` 降级处理为 `reject` 同路径**（返回 `4221` 并在 `message` 说明「内容需人工复核，本期未开通审核队列」），不产生 `pending` 帖；`replace` 同理。待运营后台开通后再恢复原语义。当前种子 6 词全是 `reject`，所以这条只影响将来加词。同时登记 §7 第 18 条「人工审核队列未开通」。

响应 `data`：`{ "id": "91", "type": "share", "title": "…", "status": "published", "auditStatus": "approved", "publishedAt": "2026-10-15 10:20:00" }`。
其余错误：`4001`、`4002`、`4008`（非作者删他人帖）。

#### 4.5.4 点赞与收藏

P4 落地增补：收藏列表项为 `{id,targetType,targetId,title,url,offShelf,mainImageFileId,priceSnapshot,favoritedPrice,currentPrice,createdAt}`；失效项保留。商品有效性复用 `productBrief`；店铺收藏复用既有 community → shop 第 4 条只读边，增补内部令牌保护的 `GET /internal/v1/shops/brief?shopIds=`（≤50），返回 `{shopId,name,mainImageFileId,offShelf}`。远程失败拒绝新收藏，已有列表保留引用。点赞状态响应为 `[{targetId,liked}]`，互动写成功 `data:null`。

评论入参增补可选 `role='user'|'expert'`（默认普通评论）、`expertTitle` ≤64、`organization` ≤128；专家回答限顶层，`author` 由服务端派生。删除顶层评论同时软删子评论并清除 accepted 占位。

| 方法 | 路径 | 请求 | 说明 |
| :-- | :-- | :-- | :-- |
| POST | `/api/v1/community/user-like` | `{targetType, targetId}` | 点赞，`uk_user_target` 幂等（重复视为成功） |
| DELETE | `/api/v1/community/user-like?targetType=&targetId=` | — | **物理删除**（`USER_LIKE` 无 `deleted_at`） |
| GET | `/api/v1/community/user-like/status?targetType=post&targetIds=91,92,93` | — | 批量已赞态，≤50 个 id |
| POST | `/api/v1/community/user-favorite` | `{targetType, targetId, folderName?}` | 收藏；商品收藏时写 `price_snapshot` |
| DELETE | `/api/v1/community/user-favorite?targetType=&targetId=` | — | 取消收藏 |
| GET | `/api/v1/community/user-favorite?targetType=&page=&pageSize=` | — | 收藏列表（个人中心三 tab） |

- `USER_LIKE.target_type` v1.5 CHECK **只有 `post` `comment`**（`answer` 就是 `comment` 行）；v2 才放宽到 `('post','comment','answer','review')`。⚠ 前端若按 `answer` 传 → `400`，一律改用 `comment`。
- `USER_FAVORITE.target_type` CHECK `post` `product` `shop` 三值齐全，个人中心收藏页三个 tab 即此。
- 收藏响应含 `priceSnapshot`（收藏时价）与 `favoritedPrice`（加入后最低价），均 `decimal(12,2)` 字符串；仅 `targetType='product'` 时有意义，否则 `null`。「降价提醒」文案由前端比对两值生成。
- 点赞/收藏计数写回 `COMMUNITY_POST.like_count` / `favorite_count`，**允许最终一致**（v1.5 直接同事务更新，量小；不引入异步）。

## 5. 跨服务内部接口（Feign，`/internal/v1/**`）

`backend/haiwu-api-client` 的四个接口（`UserClient` / `HealthClient` / `CommunityClient` / `ShopClient`）目前是空壳，类注释写着「方法签名待 API接口文档.md 定稿后补充」——**本节就是那次补充**。

### 5.1 通用规则

| 项 | 规则 |
| :-- | :-- |
| 路径前缀 | `/internal/v1/<resource>`，**不带服务段**（Feign 已按服务名寻址） |
| 网关 | 路由表只匹配 `/api/v1/**`；`/internal/**` 不得出现在任何路由断言里，也不得被 `/api/**` 这类宽断言误命中 |
| 响应包 | 与对外完全一致的 `ApiResponse`，`code`/`message`/`data`/`traceId` 四字段齐全 |
| 序列化 | 沿用 §1.4：wire 上 `Long` 仍是字符串。Java 侧 DTO 用 `Long` 接（Jackson 能把 `"128"` 反序列化为 `Long`），**不为内部接口另配一套序列化** |
| DTO 归属 | 全部落 `com.asher.haiwu.client.dto`，命名 `XxxVO` / `XxxRequest`；**禁止复用任何服务的内部实体或 Mapper**（路线 §2 铁律） |
| 超时 | `connectTimeout=2000ms`、`readTimeout=3000ms`（`spring.cloud.openfeign.client.config.default`）；只读接口调用方本地缓存兜底 |
| 重试 | 保持 Feign 默认 `Retryer.NEVER_RETRY`。**写接口任何情况下不得重试**，重试交给状态机与补偿任务 |
| 错误透传 | 自定义 `ErrorDecoder`：`code != 0` 抛 `BizException(code, message)`，保留 `traceId` 透传，禁止退化成 `FeignException` 后吞码 |
| 鉴权 | 内部接口**不读** `X-User-Id`，操作对象一律显式传 `userId`；调用方须带 `X-Internal-Token`（值取 Nacos 共享配置 `internal.token`），缺失或不匹配 → HTTP 403 + `code 403` |

> ⚠ `X-Internal-Token` 不是可选加固项。开发期 5 个服务在 Docker Desktop 里如果映射了宿主端口，`localhost:8081/internal/v1/...` 就是可直接调用的写接口。定稿要求：**下游服务的端口一律不做宿主机映射**（compose 里用 `expose` 而非 `ports`），令牌作为第二道防线与 §2.2 的 `X-User-Id` 剥离同批落地。

### 5.2 调用矩阵（封闭清单）

跨域数据流就是路线 §3 登记的七条，**本表之外新增任何跨服务调用都需要先改路线文档再改代码**：

| # | 调用方 → 被调方 | 用途 | 阶段 | 读写 | 一致性手段 |
| :-- | :-- | :-- | :-- | :-- | :-- |
| 1 | shop → user | 校验用户可用、取收货地址快照、扣减/回补积分与成长值 | P1、P2 | 读 + **写** | 见 §5.5 |
| 2 | ai → health | 校验档案存在、回写 `main_constitution`、分析后生成调理方案 | P3 | 读 + **写** | 幂等键 `analysisId`；远程写在 AI 本地事务外，失败记日志 |
| 3 | community → user | 帖子/评论作者昵称与署名 | P4 | 只读 | 本地 Caffeine 5 分钟 |
| 4 | community → shop | 帖子关联商品卡片、收藏项的商品有效性与价格 | P4 | 只读（收藏写库前校验） | 下架只打标记不删数据 |
| 5 | health → shop | 调理方案 `products_json` 渲染时校验商品 | P3 | 只读 | 失效项标注而非剔除 |
| 6 | user → shop | 个人中心订单计数与各状态计数 | P2 | 只读 | 允许 60 秒陈旧（**已落地**，见 §5.4） |
| 7 | health → user | `userBasics` 提供建档默认性别与年龄派生所需生日 | P3 | 只读 | 单用户读取；不存在返回 `data:null`，调用失败按无默认值降级 |

**没有 `AiClient`**：AI 域不被任何服务调用（它的产物经 #2 单向回写健康域）。`haiwu-api-client` 保持四个接口，不要为了对称再造一个。

> **入站防线现状（P2）**：`haiwu-user` 与 `haiwu-shop` 各有一个 `InternalTokenFilter`（`/internal/v1/**` 必带令牌，缺失/不匹配 → 真实 HTTP 403 + `code 403`，比对走逐位异或不短路）。shop 的这一层是 P2 补的——在 `user → shop` 边落地前，shop 侧一条入站内部接口都没有，所以 P1 只建了出站注入。出站侧对应 `ShopFeignConfig`（shop）与 `UserFeignConfig`（user）。**新增任何入站 `/internal/v1/**` 的服务必须同时补这两层**，否则要么调用方全 403，要么接口裸奔。

### 5.3 `UserClient`（`haiwu-user`）

```java
@FeignClient(name = "haiwu-user", contextId = "userClient")
public interface UserClient {

    /** #3 批量取作者信息，≤50 个 id；不存在的 id 不出现在返回列表里 */
    @GetMapping("/internal/v1/users/brief")
    ApiResponse<List<UserBriefVO>> briefUsers(@RequestParam("userIds") List<Long> userIds);

    /** #1 下单前置校验 */
    @GetMapping("/internal/v1/users/{userId}/availability")
    ApiResponse<UserAvailabilityVO> checkAvailability(@PathVariable("userId") Long userId);

    /** #1 取地址快照；addressId 不存在或不属于 userId 时返回 code=1307 */
    @GetMapping("/internal/v1/addresses/{addressId}/snapshot")
    ApiResponse<AddressSnapshotVO> addressSnapshot(@PathVariable("addressId") Long addressId,
                                                   @RequestParam("userId") Long userId);

    /** #1 积分变动，points 为正数发放、负数扣减 */
    @PostMapping("/internal/v1/points/change")
    ApiResponse<PointBalanceVO> changePoints(@RequestBody PointsChangeRequest request);

    /** #1 积分余额只读，供结算预览的 availablePoints；changed 恒 false */
    @GetMapping("/internal/v1/points/{userId}/balance")
    ApiResponse<PointBalanceVO> pointBalance(@PathVariable("userId") Long userId);

    /** #1 成长值只增不减；重复调用靠 bizKey 幂等 */
    @PostMapping("/internal/v1/growth/grant")
    ApiResponse<PointBalanceVO> grantGrowth(@RequestBody GrowthGrantRequest request);

    /** #7 健康域建档默认性别与年龄派生；不存在时 data:null */
    @GetMapping("/internal/v1/users/{userId}/basics")
    ApiResponse<UserBasicsVO> userBasics(@PathVariable("userId") Long userId);
}
```

> `pointBalance` 是 P1 落地时对 §5.3 的**补充**，不新增 §5.2 的调用边——它仍属于 #1「shop → user」
> 这条已有的读写链路。理由：§4.2.6 的 `pointDeduct.availablePoints` 需要读余额，而预览是纯计算
> 接口，不能借 `changePoints`（写接口）取数。返回 `PointBalanceVO`，`changed` 恒 `false`。

| DTO | 字段 | 口径 |
| :-- | :-- | :-- |
| `UserBriefVO` | `userId` `nickname` `avatarFileId` `gender` `initials` `levelCode` `levelName` | **无 `avatarUrl`**（R12：文件服务不存在）。`initials` 由服务端按昵称生成（前端删掉自己的 `initials` 计算，§8）；`levelName` 按 §3.1 阈值现算 |
| `UserBasicsVO` | `userId` `gender`(0/1/2) `birthDate`(`yyyy-MM-dd`，可空) | 仅内部 #7；生日为空则 `age=null`，建档未传性别时取该默认值；调用失败记日志并降级 |
| `UserAvailabilityVO` | `userId` `available`(boolean) `status` `deleted`(boolean) | `available = status==1 && deleted_at IS NULL`。下单命中 `false` → shop 侧转 `1102` |
| `AddressSnapshotVO` | `addressId` `receiver` `phone` `regionId` `regionText` `detail` `isDefault` | `regionText` 是**已拼好的展示文本**（`广东省/深圳市/南山区`），订单落 `receiver_region_text` 快照；`phone` 内部接口返回**明文**（对外仍脱敏，§1.10），因为是写快照用 |
| `PointsChangeRequest` | `userId` `points`(int) `bizType` `bizId`(String) `remark` | `bizType` 白名单 `order_deduct` `order_refund` `order_reward` `admin_adjust`；`bizId` = `orderNo`。幂等见 §5.5 |
| `GrowthGrantRequest` | `userId` `growth`(int，必须 ≥0) `bizType` `bizId` | `bizType` 白名单 `order_receive`；`growth` 按 R15（1 元 = 1 点，产品已确认 2026-10-23），唯一调用点是 shop 的确认收货 |
| `PointBalanceVO` | `userId` `points` `growthValue` `changed` | `changed=false` 表示命中幂等键、本次未改动——调用方据此区分「重复投递」与「真实变动」 |

### 5.4 `HealthClient` / `CommunityClient` / `ShopClient`

```java
@FeignClient(name = "haiwu-health", contextId = "healthClient")
public interface HealthClient {

    /** #2 AI 提交前置校验 */
    @GetMapping("/internal/v1/health-profiles/existence")
    ApiResponse<List<ProfileExistenceVO>> profileExistence(@RequestParam("userIds") List<Long> userIds);

    /** #2 体质判定回写；同 analysisId 重复回写结果不变 */
    @PutMapping("/internal/v1/health-profiles/{profileId}/constitution")
    ApiResponse<ConstitutionWritebackVO> writebackConstitution(@PathVariable("profileId") Long profileId,
                                                               @RequestBody ConstitutionWritebackRequest request);

    /** #2 分析完成后生成方案；同 analysisId 返回既有方案 */
    @PostMapping("/internal/v1/health/care-plan")
    ApiResponse<CarePlanCreateRequest.CarePlanBriefVO> createCarePlan(@RequestBody CarePlanCreateRequest request);
}
```

`CarePlanCreateRequest`：`profileId` `analysisId`（ID 字符串）`title` `constitutionType` `syndrome?` `summary?` `adviceGroups`（同 §4.3.4）`products`（`productId`/`skuId`/`reason`/`sortOrder`）。AI 当前无选品数据源，提交 `products:[]`。返回 `CarePlanBriefVO`：`planId` `status` `existing`；同 `analysisId` 命中既有方案时 `existing=true`，不新建、不重复归档。health 在本地事务内归档旧 active 并新建方案，幂等以 Redis 快路径 + `source_analysis_id` 查询兜底。

`ConstitutionWritebackRequest`：`analysisId`(String，幂等键) `primaryConstitution`(九常量之一) `mainSyndrome`(≤64 字，可空) `constitutionSource`(`tongue`/`questionnaire`/`doctor`，v1.5 恒 `questionnaire`) `constitutionAt`(`yyyy-MM-dd HH:mm:ss`)。
校验：同一 `analysisId` 已绑定另一个 `profileId` → `3001`；首次回写 `primaryConstitution` 不在常量表 → `400`。命中 Redis 幂等键且档案一致时，不重校验新结论，返回档案当前值与 `changed=false`，**不覆盖、不因新值不同而报错**；首次写入返回 `changed=true`。回执 `ConstitutionWritebackVO` 含 `profileId` `analysisId` `primaryConstitution` `mainSyndrome` `constitutionSource` `constitutionAt` `changed`。
⚠ v1.5 没有「一个分析属于一个档案」的外键方向保证，`TONGUE_ANALYSIS.tongue_record_id → TONGUE_RECORD.health_profile_id` 必须由 ai 服务在请求前先自查，health 侧无条件信任 `X-Internal-Token`。

```java
@FeignClient(name = "haiwu-community", contextId = "communityClient")
public interface CommunityClient {

    /** #6 个人中心的社区计数（发帖数/获赞数/收藏数） */
    @GetMapping("/internal/v1/counts/by-user")
    ApiResponse<CommunityCountVO> countsByUser(@RequestParam("userId") Long userId);
}
```

`CommunityCountVO`：`postCount` `receivedLikeCount` `favoriteCount`（均为 int，直接 `COMMUNITY_POST`/`USER_LIKE`/`USER_FAVORITE` 计数）。`USER_FAVORITE` 指向商品的失效标记走 §5.2 #4 的事件方向，community 侧只暴露写接口给 shop 的下架事件（P5 前由 shop 直接调 `PATCH /internal/v1/user-favorites/mark-invalid?productId=`）。

```java
@FeignClient(name = "haiwu-shop", contextId = "shopClient")
public interface ShopClient {

    /** #4 帖子关联商品卡片；下架商品仍返回，offShelf=true */
    @GetMapping("/internal/v1/products/brief")
    ApiResponse<List<ProductBriefVO>> productBrief(@RequestParam("productIds") List<Long> productIds,
                                                  @RequestParam(value = "skuIds", required = false) List<Long> skuIds);

    /** #4 收藏写库前的存在性与在售校验 */
    @GetMapping("/internal/v1/products/{productId}/sellable")
    ApiResponse<SellableVO> sellable(@PathVariable("productId") Long productId);

    /** #6 个人中心订单计数 */
    @GetMapping("/internal/v1/orders/count/by-user")
    ApiResponse<OrderCountVO> orderCount(@RequestParam("userId") Long userId);
}
```

> **落地进度（P3）**：`ShopClient` 已声明并实现 `orderCount`（#6，P2）与 `productBrief`（#5，P3；P4 #4 复用）。`sellable` 仍为 P4 预留，尚未声明/实现。`productBrief` 的 `productIds` ≤50；`skuIds` 可省略，省略时取每个商品最低价 SKU；不存在的 ID 不出现在列表，下架商品仍返回并置 `offShelf=true`。health 渲染方案时调用它补实时字段，shop 失败则保留商品引用、缺少实时字段，不使整页失败。

| DTO | 字段 | 口径 |
| :-- | :-- | :-- |
| `ProductBriefVO` | `productId` `skuId` `name` `skuName` `specText` `price` `marketPrice` `mainImageFileId` `offShelf` | **无图片 URL**（R12）。`price`/`marketPrice` 是 `decimal(12,2)` 字符串（R4） |
| `SellableVO` | `productId` `sellable` `status` | `sellable = status=='on_sale'`；收藏已存在的项不因下架而删 |
| `OrderCountVO` | `total` `pendingPay` `pendingShip` `pendingRecv` `completed` | int；「全部」tab 用 `total`，各状态 tab 角标用其余四项。**前端不得自己按状态列表求和**（§8） |

### 5.5 跨服务写的一致性（P1 定稿，P5 换轨）

v1.5 的 29 张表里**没有任何幂等表或积分流水表**，`USER.points` / `USER.growth_value` 是直接列。因此：

1. **幂等键落 Redis，不落库**：`points:change:{bizType}:{bizId}`，`SET key value NX EX 604800`（7 天）。命中已存在的键 → 返回当前余额且 `changed=false`，不重复加减。容器 compose 已配 `--appendonly yes`，Redis 重启不丢键。
2. **扣积分先于建单**：下单流程 `校验可用性 → 校验/取地址快照 → 扣积分(带 orderNo) → 本地事务建单 → 建单异常时同方法内回补`。建单失败但回补也失败的情况**必然留下痕迹在日志**（`traceId` + `bizId`），由 §5.6 的对账任务兜住。
3. **P5 换轨不改契约**：`PointsChangeRequest` 的字段形状即 MQ 消息体形状；届时由 shop 发消息、user 服务消费，Redis 幂等键换成消费端同一把键，路线 §P5「积分流水按 `order_id` 唯一」指的是**这张键唯一**而非表约束（v2 建 `POINT_RECORD` 后才升级为 DB 唯一索引）。
4. `docs/后端技术方案.md` §四 已定稿 publisher confirm + 状态机 + 定时补偿、**不新增幂等表**；Redis 键正是该方案在无表约束下的落地形态。

### 5.6 内部对账任务

| 任务 | 频率 | 扫描依据 | 动作 |
| :-- | :-- | :-- | :-- |
| 订单超时关单 | 1 分钟 | `idx_status_deadline`：`status='pending_pay' AND pay_deadline_at < now()` | CAS 置 `closed`（`cancel_type='timeout'`）→ 回补库存 → 回退积分 |
| 积分变动对账 | 5 分钟 | 已 `closed` 且 `point_deduct_amount > 0` 且 `timeline_json` 无 `nodeCode='refunded'` | 调 `changePoints(order_refund, orderNo)`，幂等键兜重复 |
| 金额恒等式对账 | 每日 03:00 | 全表校验 §1.5 恒等式 | 只告警不改数（违反即数据错误，须人工查因） |

> `timeline_json` 的 `nodeCode` 取值沿用 v2 §1.8 十二值且**不得新增**，因此对账「是否已回补」的判据只能取自既有值域；实现前须核对 `refunded` 确在十二值内，若不在则**改用 Redis 键 `points:refund:{orderNo}` 是否存在**作判据，不得为对账加列。

---

## 6. 错误码表

### 6.1 编码规则

**4 位数字，`[域][模块 2 位][序号]`**：

| 千位 | 域 | 归属服务 | 已分配模块 |
| :-- | :-- | :-- | :-- |
| `1` | 用户与鉴权 | `haiwu-user` | `10` 验证码、`11` 令牌与会话、`12` 资料、`13` 地址 |
| `2` | 商城 | `haiwu-shop` | `20` 商品/SKU/购物车、`21` 订单与支付 |
| `3` | 健康 | `haiwu-health` | `30` 档案、`31` 体征、`32` 体检报告、`33` 调理方案 |
| `4` | 社区 | `haiwu-community` | `40` 发帖、`41` 评论、`42` 内容审核 |
| `5` | AI | `haiwu-ai` | `50` 舌象与体质分析 |
| `8` | **能力门禁** | 跨域 | `82` 本期未开通（`8201`–`8299` 整段保留） |

约束：
1. 千位 `0`/`6`/`7`/`9` **不分配业务码**；`0` 只有成功码。
2. 模块内序号 `1–9`。序号用尽说明该模块错误太细，应合并或新增模块号，**禁止出现 5 位码**。
3. **`4221` / `8201` / `8202` 已被 `数据库设计v1.5.md:621/94/100` 与 `v2:1212` 等外部文档引用，码值与语义永久冻结**，只能改 `message` 文案。
4. 新增码必须同步本文档 §6.2 表格，再改 `ErrorCode` 枚举；枚举名 = 语义英文大写，不追求与中文一一对应。
5. HTTP 层：业务码一律走 HTTP 200（R1）。`401`/`403` 出现在网关与鉴权失败时**同时**返回真实 HTTP 状态；`GlobalExceptionHandler` 现存两处 `@ResponseStatus` 需按 §9 调整。

### 6.2 全量码表

**通用（沿用现有枚举，不改值）**

| code | 枚举名 | message | 说明 |
| :-- | :-- | :-- | :-- |
| `0` | `SUCCESS` | `ok` | 成功 |
| `400` | `BAD_REQUEST` | `请求参数错误` | 校验注解命中；`data` 放 `{field, rule}` |
| `401` | `UNAUTHORIZED` | `未登录或令牌已失效` | 网关缺头/坏头；**`401` 之外一律用 11xx 细分** |
| `403` | `FORBIDDEN` | `无权访问该资源` | 角色不足（下游 `@RequiresPermission` 未通过，HTTP 200 + 本码，§2.7.1）、内部令牌不匹配（真实 HTTP 403） |
| `404` | `NOT_FOUND` | `资源不存在` | 仅路径不存在；资源级不存在用各域码 |
| `409` | `CONFLICT` | `当前状态不允许该操作` | 通用兜底，有更具体码必须用更具体码 |
| `500` | `INTERNAL_ERROR` | `服务器内部错误` | 必须回填 `traceId` |

**`1` 用户与鉴权域**

| code | 枚举名 | message | 触发 |
| :-- | :-- | :-- | :-- |
| `1001` | `CAPTCHA_EXPIRED` | 验证码已过期 | `verify:code:*` 键不存在：从未发送、已过期、已用、已因超次作废 |
| `1002` | `CAPTCHA_MISMATCH` | 验证码错误 | 比对失败，`attempts += 1` |
| `1003` | `CAPTCHA_ATTEMPTS_EXCEEDED` | 验证码尝试次数已达上限，请重新获取 | 本次比对后 `attempts >= 5`，键随即删除 |
| `1004` | `CAPTCHA_TOO_FREQUENT` | 获取验证码过于频繁，请稍后再试 | 同 `(target,scene)` 60 秒内重复、同 IP 每小时 >10、同 target 每日 >10；`data.retryAfterSeconds` |
| `1005` | `CAPTCHA_SCENE_NOT_ENABLED` | 该验证场景本期未开通 | `scene ∈ {register, reset_password, bind_phone, delete_account}` |
| `1102` | `ACCOUNT_DISABLED` | 账号已被禁用 | `USER.status=0` |
| `1103` | `REFRESH_TOKEN_REVOKED` | 登录状态已失效，请重新登录 | refreshToken 已吊销 / 命中重放检测（全量吊销会话） |
| `1104` | `REFRESH_TOKEN_EXPIRED` | 登录已过期，请重新登录 | `USER_TOKEN.expires_at` 已过 |
| `1105` | `TOKEN_TYPE_MISMATCH` | 令牌类型不匹配 | 拿 accessToken 调 `/auth/refresh` |
| `1202` | `NICKNAME_INVALID` | 昵称长度需为 1–20 字 | `PUT /user/me` |
| `1203` | `GENDER_INVALID` | 性别取值非法 | 不在 `{0,1,2}` |
| `1301` | `ADDRESS_LIMIT_EXCEEDED` | 收货地址已达上限（20） | `address_max_count` |
| `1302` | `ADDRESS_DEFAULT_CONFLICT` | 默认地址设置冲突，请重试 | `uk_default_per_user` 生成列冲突 |
| `1303` | `ADDRESS_RECEIVER_INVALID` | 收货人姓名需为 1–20 字 | |
| `1304` | `ADDRESS_PHONE_INVALID` | 手机号格式不正确 | `^1[3-9]\d{9}$` |
| `1305` | `ADDRESS_DETAIL_INVALID` | 详细地址需为 5–255 字 | |
| `1306` | `ADDRESS_REGION_INVALID` | 请选择到区县级行政区 | `REGION.regionLevel < 3` |
| `1307` | `ADDRESS_NOT_OWNER` | 地址不存在或不属于当前用户 | 越权改/删他人地址；§5.3 快照接口 `addressId` 与 `userId` 不匹配 |

**`2` 商城域**

| code | 枚举名 | message | 触发 |
| :-- | :-- | :-- | :-- |
| `2001` | `PRODUCT_NOT_FOUND` | 商品不存在 | |
| `2002` | `PRODUCT_OFF_SALE` | 商品已下架 | **非 404**，详情页要展示文案 |
| `2003` | `SKU_NOT_FOUND` | 规格不存在 | `skuId` 与商品不匹配也算 |
| `2004` | `SKU_OFF_SALE` | 该规格已下架 | |
| `2005` | `STOCK_INSUFFICIENT` | 库存不足，请减少数量 | 扣库存 CAS 受影响行数不足；`data` 带 `available` |
| `2006` | `CART_LINE_LIMIT_EXCEEDED` | 购物车最多 50 件商品 | `cart_max_lines`；登录合并超限也用它且**不写入任何行** |
| `2008` | `QUANTITY_INVALID` | 数量需在 1–999 之间 | 与库存取小 |
| `2009` | `AMOUNT_MISMATCH` | 价格已变动，请确认后重新提交 | `expectedPayAmount` ≠ 服务端重算；`data` 携带最新 preview |
| `2101` | `ORDER_NOT_FOUND` | 订单不存在 | |
| `2102` | `ORDER_STATE_CONFLICT` | 当前订单状态不允许该操作 | 状态机 CAS 返回 0 行 |
| `2103` | `ORDER_NOT_OWNER` | 无权操作该订单 | 越权，与 `2101` 不区分对外文案 |
| `2104` | `ORDER_CLOSED_BY_TIMEOUT` | 订单已超时关闭 | 对已 `closed(timeout)` 的订单发起支付/取消 |
| `2105` | `PAYMENT_REPEAT_CONFLICT` | 支付结果与订单金额不一致 | 回调金额不等；同金额重复回调返回成功不报错 |
| `2107` | `INVOICE_PARAMS_INVALID` | 企业发票需填写抬头与税号 | `invoiceTitleType='company'` 缺字段 |
| `2109` | `ORDER_REMARK_TOO_LONG` | 备注最多 60 字 | |

**`3` 健康域**

| code | 枚举名 | message | 触发 |
| :-- | :-- | :-- | :-- |
| `3001` | `PROFILE_NOT_FOUND` | 健康档案不存在 | 按 id 访问；体质回写目标档案缺失 |
| `3002` | `PROFILE_FIELD_INVALID` | 档案字段校验未通过 | 血型白名单、数组单元素 >64 字、每类 >50 项 |
| `3101` | `VITAL_TYPE_INVALID` | 体征类型非法 | 不在五值 |
| `3102` | `VITAL_VALUE2_INVALID` | 仅血压可填第二值 | 非 `blood_pressure` 传 `value2` |
| `3103` | `VITAL_MEASURED_AT_INVALID` | 测量时间不能晚于当前时间 | 也覆盖早于 5 年前 |
| `3201` | `REPORT_NOT_FOUND` | 体检报告不存在 | |
| `3202` | `REPORT_NO_DUPLICATED` | 报告编号已存在 | `uk_report_no` |
| `3203` | `REPORT_ITEM_INCOMPLETE` | 指标项缺少名称/简称/结果 | |
| `3302` | `CARE_PLAN_GROUP_CODE_INVALID` | 建议分组编码非法 | 不在 `{diet,exercise,acupoint,routine,other}` |
| `3303` | `CARE_PLAN_TOO_LARGE` | 调理方案条目过多（上限 40） | |
| `3304` | `CARE_PLAN_ACTIVE_CONFLICT` | 该档案已有一份进行中的方案 | `uk_active_per_profile` |

**`4` 社区域**

| code | 枚举名 | message | 触发 |
| :-- | :-- | :-- | :-- |
| `4001` | `POST_NOT_FOUND` | 内容不存在或已删除 | 含 `status<>'published'` 的越权读 |
| `4002` | `TOPIC_INVALID` | 话题不存在或已停用 | `COMMUNITY_TOPIC.status<>'active'` |
| `4003` | `POST_TITLE_INVALID` | 标题需为 6–40 字 | |
| `4004` | `POST_CONTENT_INVALID` | 正文需为 20–1000 字 | |
| `4005` | `POST_TAG_INVALID` | 标签最多 5 个、单个不超 8 字 | `community_tag_max` |
| `4006` | `POST_DISCLOSE_REQUIRED` | 请确认内容披露声明后再发布 | `disclosed != true` |
| `4007` | `POST_RELATED_PRODUCT_LIMIT` | 关联商品最多 3 件 | |
| `4008` | `POST_NOT_AUTHOR` | 只能操作自己发布的内容 | |
| `4102` | `COMMENT_TOO_LONG` | 评论最多 300 字 | |
| `4103` | `COMMENT_NESTING_TOO_DEEP` | 评论最多两层 | `parentId` 指向子评论 |
| `4104` | `ANSWER_ALREADY_ACCEPTED` | 该提问已采纳过其他回答 | `uk_accepted_per_post` |
| `4105` | `EXPERT_ROLE_REQUIRED` | 需要认证专家身份 | `role='expert'` 且无 `EXPERT` 角色 |
| `4106` | `EXPERT_ANSWER_TYPE_MISMATCH` | 专家解答只能发布在提问下 | `role='expert'` 且帖 `type='share'` |
| `4221` | `SENSITIVE_WORD_REJECTED` | 内容包含违规表述，请修改后重试 | 命中 `action='reject'`；`data.hitWords`、`data.suggestions`。**码值冻结** |
| `4222` | `CONTENT_PENDING_REVIEW` | 内容已提交，人工复核通过后展示 | 仅命中 `action='review'`；**v1.5 不产生该码**（§4.5.3 降级为 `4221`），保留占位 |

**`5` AI 域**

| code | 枚举名 | message | 触发 |
| :-- | :-- | :-- | :-- |
| `5001` | `ANALYSIS_NOT_FOUND` | 分析记录不存在 | 含非本人，统一码避免探测他人记录 |
| `5002` | `ANALYSIS_ALREADY_DONE` | 该记录已完成分析 | 对 `analyzed` 重复提交 |
| `5004` | `QUESTIONNAIRE_VERSION_STALE` | 自评问卷已更新，请刷新后重填 | `questionnaireVersion` 与配置 `version` 不一致 |
| `5005` | `ANALYSIS_IN_PROGRESS` | 分析进行中，请稍候 | `status='analyzing'` 重复提交；`data` 返回当前进度而非报错重试 |

> `5003`（`retryCount >= 3` 的重跑上限）由 `5002`/`5005` 组合表达，**本轮不分配**，避免无触发路径的死码。

**`82` 能力门禁段（`8201`–`8299`）**

统一语义：**能力本期未开通**。前端遇本段码值一律「入口置灰 / 卡片隐藏 / 展示为演示数据」，**不弹错误 toast**（§1.3 判定顺序）。`message` 必须以「本期未开通」结尾，便于自动化断言。

| code | 枚举名 | 能力 | 关联降级 |
| :-- | :-- | :-- | :-- |
| `8201` | `AFTER_SALE_NOT_ENABLED` | 售后与退款申请 | §0.5 第 4 条 / §7 第 2 条。**码值冻结** |
| `8202` | `FOLLOW_NOT_ENABLED` | 关注作者与店铺 | §0.5 第 10 条 / §7 第 9 条。**码值冻结** |
| `8203` | `COUPON_NOT_ENABLED` | 优惠券可用列表与抵扣 | §0.5 第 1–2 条 / §7 第 1 条 |
| `8204` | `PROMOTION_NOT_ENABLED` | 营销活动、秒杀、满减 | §7 新增 |
| `8205` | `CHECKIN_NOT_ENABLED` | 每日签到 | §0.5 第 7 条 / §7 第 6 条 |
| `8206` | `DATA_SOURCE_NOT_ENABLED` | 智能设备绑定与 `device`/`ai`/`import` 来源写入 | §0.5 第 9 条 / §7 第 8 条 |
| `8207` | `SMS_GATEWAY_NOT_ENABLED` | 真实短信/邮件网关（验证码走日志） | §7 新增 |
| `8208` | `REVIEW_NOT_ENABLED` | 评价列表与印象词分页 | §0.5 第 3 条 / §7 第 3 条 |
| `8209` | `POPULATION_STATS_NOT_ENABLED` | 体质人群分布统计 | §0.5 第 13 条 / §7 第 12 条 |
| `8210` | `IMAGE_RECOGNITION_NOT_ENABLED` | 舌象图像采集与识别 | §7 第 17 条 |
| `8211` | `REVIEW_QUEUE_NOT_ENABLED` | 运营人工审核队列 | §7 第 18 条 |
| `8212` | `REPORT_PARSE_NOT_ENABLED` | 体检报告 OCR 与文件解析 | §7 第 14 条 |
| `8213` | `FILE_SERVICE_NOT_ENABLED` | 尚未接入的媒体能力（AI/社区）；user/shop 已接入范围除外 | §7 第 16 条 / R12 媒体修订 |
| `8214` | `ACCOUNT_SCENE_NOT_ENABLED` | 改绑手机、重置密码、注销申请 | §7 第 13 条 |
| `8215` | `REAL_PAYMENT_NOT_ENABLED` | 真实支付渠道与回调验签 | §7 新增 |
| `8216` | `NOTIFICATION_NOT_ENABLED` | 站内消息与通知中心 | §0.5 第 7 条 / §7 第 7 条 |
| `8217` | `INVOICE_PROGRESS_NOT_ENABLED` | 开票进度查询 | §0.5 第 5 条 / §7 第 4 条 |
| `8218` | `LIVE_TRACKING_NOT_ENABLED` | 物流实时轨迹（第三方回调） | §0.5 第 6 条 / §7 第 5 条 |
| `8219` | `POINT_LEDGER_NOT_ENABLED` | 积分流水明细页 | §7 新增（无 `POINT_RECORD` 表） |
| `8220` | `FOLLOWUP_NOT_ENABLED` | 随访提醒 | §0.5 第 7 条 / §7 第 19 条 |

`8221`–`8299` 保留。新增门禁码必须同时登记 §7 的降级表，两者序号**一一对应**。

## 7. v1.5 未开通能力与降级响应

对齐 `数据库设计v1.5.md` §0.5 的清单并补齐本次定稿新发现的项。**序号即本文档的引用编号，与 §6 的 `82xx` 码一一对应**（无码项标注降级形态）。铁律：**接口不 404、不 500，而是空集、固定值或 `82xx` 门禁码**。

| # | 能力 | 涉及接口 | v1.5 响应 | 前端动作 | 门禁码 |
| :-- | :-- | :-- | :-- | :-- | :-- |
| 1 | 优惠券（可用列表、选券、抵扣） | `GET /api/v1/shop/coupon/available`（**不实现**）、`order-main/preview` | `availableCoupons` 恒 `[]`、`discountAmount` 恒 `"0.00"` | 券区块显示「暂无可用优惠券」，选择器隐藏 | `8203` |
| 2 | 售后与退款申请 | `POST /api/v1/shop/order-main/{id}/after-sale`（**不实现**） | 返回 `8201`，`data: null` | 「申请售后」按钮置灰 + tooltip | `8201` |
| 3 | 评价列表与印象词分页 | `GET /api/v1/shop/product/{id}/reviews` | 空分页 `{total:0, records:[]}`；`reviewTags`/`reviewCount`/`positiveRate` 仍从 `PRODUCT` 列下发 | 评价 tab 显示「暂无评价」，标签照展示 | `8208` |
| 4 | 开票进度查询 | 无接口 | `ORDER_MAIN.invoice_*` 三列快照原样回显，无状态字段 | 发票区块只展示抬头文本，去掉「开票中」类状态 | `8217` |
| 5 | 物流实时轨迹 | 订单详情 `express.tracks` | 读 `express_tracks_json`（运营/第三方回调写入），无独立发货单；种子为空数组 | 轨迹为空时只展示公司+单号+复制按钮 | `8218` |
| 6 | 每日签到 | `GET /api/v1/user/user/checkin-summary`（**不实现**） | `checkinDays` 恒 `0` | 签到卡片隐藏 | `8205` |
| 7 | 站内消息与通知中心 | `GET /api/v1/user/notifications`（**不实现**） | 空分页；未读计数恒 `0` | 待办区去掉「未读消息」项 | `8216` |
| 8 | 智能设备绑定与 `device`/`ai`/`import` 来源写入 | `GET /api/v1/health/devices`（**不实现**）、`POST vital-sign-record` 的 `source` | 设备列表恒 `[]`；非 `manual` 来源 → `8206` | 设备卡片隐藏；来源固定「手动记录」 | `8206` |
| 9 | 关注作者与店铺 | `POST /api/v1/community/follow`（**不实现**） | `8202`；`SHOP.follower_count` 恒 `0` | 按钮显示「暂未开通」，不显示粉丝数 | `8202` |
| 10 | 会员等级权益内容 | 无表（`MEMBER_LEVEL` 不存在） | 等级名由 §3.1 阈值 + `growthValue` 现算；`perk` 字段**不下发** | 权益文案前端内置 | —（空字段） |
| 11 | 首页楼层独立埋点与排序 | `GET /api/v1/shop/product/home-config` | `SYS_CONFIG.home_config_json` 一次性整块下发 | 楼层顺序不可运营级动态调整，前端不排 | —（整体下发） |
| 12 | 体质人群分布 | 报告页统计块 | 无 `TONGUE_CONSTITUTION_SCORE` 表，统计接口不出 | 只展示本人 9 维，删掉「同龄人对比」 | `8209` |
| 13 | 改绑手机 / 重置密码 / 注销申请 | `POST /api/v1/user/auth/verification-code` 的四种 `scene` | `8214`（或 `1005` 在验证码环节） | 入口隐藏；账号安全页只留会话列表 | `8214` |
| 14 | 体检报告 OCR 与文件解析 | `POST /api/v1/health/physical-exam-report` | 手工录入是唯一路径；`parseStatus` 恒 `parsed` | 去掉「拍照识别」按钮，保留逐条录入 | `8212` |
| 15 | 首页轮播 Banner | 无表（`BANNER` 不存在），`home_config_json` 亦不含 | **不下发**，`home-config` 响应无 `banners` 字段 | 前端 `src/api/shop.ts:21` 的 `banners` 常量继续内置 | —（前端内置） |
| 16 | 尚未接入的媒体能力 | AI/社区等未接入文件字段、`POST_MEDIA` 表 | 未接入范围仍按 `8213` / 0 值降级；user 头像与 shop 商品媒体已按文首扩展开通 | 已接入范围优先网关媒体 URL；历史 0 值保留本地素材兼容 | `8213`（仅未接入范围） |
| 17 | 舌象图像采集与识别 | `POST /api/v1/ai/tongue-analysis/execute` | `imageFileId="0"`、`captureSource='camera'` 语义降级为「问卷自评」；识别结果字段恒 `null` | 拍照步骤改为问卷步骤，报告去掉「舌象照片」缩略图 | `8210` |
| 18 | 运营人工审核队列 | `POST /api/v1/community/community-post` | `action='review'`/`replace` 降级为 `reject` 同路径（§4.5.3），不产生 `pending` 帖 | 发帖失败提示走文案，不出现「审核中」状态 | `8211` |
| 19 | 随访提醒 | 无表 | 计数恒 `0` | 待办卡片隐藏 | `8220` |
| 20 | 体质调理套组 | `GET /api/v1/shop/product/constitution-kit` | **恒空数组**（无套组表），不报错 | 轨道折叠或显示「套组整理中」，单选 SKU 加购正常 | —（空数组） |
| 21 | 营销活动、秒杀、满减 | 无接口 | 不下发活动字段 | `promoTiles` 前端内置，去掉倒计时 | `8204` |
| 22 | 真实短信 / 邮件网关 | `POST /api/v1/user/auth/verification-code` | 成功返回但验证码只写日志 `[DEV-CODE]`（§2.5） | 演示时从后端日志取值，页面不提示「已发送」 | `8207` |
| 23 | 真实支付渠道与回调验签 | `POST /api/v1/shop/payment/mock-notify` | 只有 mock 渠道，无验签（§4.2.12） | 支付页保留「模拟支付」按钮文案 | `8215` |
| 24 | 积分流水明细页 | 无表（`POINT_RECORD` 不存在） | `USER.points` 只有余额，无历史 | 个人中心「积分」不做点进去的明细页 | `8219` |

**这一节是前端联调的验收清单**：24 项每一项都要在 UI 上有确定的降级表现，不允许出现「点了报错」或「空白无说明」。

---

## 8. 前端对齐清单

前端目前是纯 mock 演示（`frontend/src/api/*.ts` 五个模块共约 1468 行数据与合成逻辑），**没有 HTTP 层**。切换时 `src/api/` 是唯一改动面：把常量导出换成 `axios` 请求，视图层尽量不动。

### 8.1 路由 × 接口矩阵

| 路由 | 视图 | 进入时调用 | 交互调用 |
| :-- | :-- | :-- | :-- |
| `/login` | `auth/LoginView.vue` | — | `POST /user/auth/verification-code` → `POST /user/auth/login` |
| `/shop` | `shop/ShopHome.vue` | `GET /user/sys-config/public`、`GET /shop/product/home-config`、`GET /shop/product/recommend?limit=8`、`GET /shop/product-category/tree`、`GET /community/community-topic` | `GET /shop/product?categoryId=` |
| `/shop/list` | `shop/ProductList.vue` | `GET /shop/product`（分页 + `sortBy` 白名单） | 翻页、切排序 |
| `/shop/brand/:id` | `shop/BrandStore.vue` | `GET /shop/shop/{id}`、`GET /shop/product?shopId=` | 关注 → `8202` |
| `/shop/product/:id` | `shop/ProductDetail.vue` | `GET /shop/product/{id}` | 加购 `POST /shop/cart-item` |
| `/shop/product/:id/reviews` | `shop/ProductReviews.vue` | `GET /shop/product/{id}/reviews`（空分页） | — |
| `/cart` | `order/CartPage.vue` | `GET /shop/cart-item` | `PUT`、`DELETE`、`POST /shop/cart-item/merge` |
| `/checkout` | `order/Checkout.vue` | `GET /user/address`、`POST /shop/order-main/preview` | 改地址/数量/积分 → **重新 preview**；提交 `POST /shop/order-main` |
| `/order/success` | `order/OrderSuccess.vue` | `GET /shop/order-main/{id}` | — |
| `/user` | `user/UserOverview.vue` | `GET /user/auth/me`、`GET /user/user/member-stats`（含 #6 订单计数）、`GET /community/counts/by-user` | 退出 `POST /user/auth/logout` |
| `/user/orders` | `user/UserOrders.vue` | `GET /shop/order-main?status=&page=` | 取消/支付/确认收货 |
| `/user/orders/:id` | `user/OrderDetail.vue` | `GET /shop/order-main/{id}` | `remark`、`cancel`、`confirm-receipt`、`/user/address/{id}` 只读快照 |
| `/user/favorites` | `user/UserFavorites.vue` | `GET /community/user-favorite?targetType=` | 取消收藏、加购 |
| `/user/addresses` | `user/UserAddresses.vue` | `GET /user/address`、`GET /user/region/children` | `POST`/`PUT`/`DELETE`、设默认 |
| `/health` | `health/HealthProfile.vue` | `GET /health/health-profile/me`、`GET /health/vital-sign-record/cards`、`.../trend`、`GET /health/care-plan` | 建档 `POST`、录入 `POST /health/vital-sign-record` |
| `/health/report/:id` | `health/ExamReport.vue` | `GET /health/physical-exam-report/{id}` | — |
| `/ai/tongue` | `ai/TongueDiagnosis.vue` | `GET /ai/tongue-analysis/latest` | `POST /ai/tongue-record` → `POST /ai/tongue-analysis/execute` |
| `/ai/report/:id` | `ai/TongueReport.vue` | `GET /ai/tongue-analysis/{id}`（`analyzing` 时按 `pollAfterMs` 轮询） | 群体分布 → `8209` |
| `/community` | `community/CommunityFeed.vue` | `GET /community/community-post`、`GET /community/community-topic` | 点赞、收藏 |
| `/community/compose` | `community/PostCompose.vue` | `GET /community/community-topic`、`GET /shop/product?keyword=`（关联商品搜索） | `POST /community/community-post` |
| `/community/post/:id` | `community/PostDetail.vue` | `GET /community/community-post/{id}`、`GET /community/community-post/{id}/comments` | 评论、采纳、点赞、收藏 |
| `/:pathMatch(.*)*` | — | 重定向 `/shop`，不发请求 | — |

> 表中 `/user/`、`/shop/` 等前缀均为 `/api/v1/` 之下的服务段，完整写法见 §4 各节。

### 8.2 必须删除的客户端计算

这些是 mock 阶段在前端算出来的东西，接真接口后**服务端是唯一定义方**，前端保留即为 bug。

| 位置 | 现在的客户端逻辑 | 定稿 |
| :-- | :-- | :-- |
| `stores/cart.ts:24-30` | `count`/`subtotal`/`freeShipping`/`selectedLines`/`selectedCount`/`goodsTotal` | 即时回显可留，**提交前数字必须来自 `order-main/preview`**（R8）；`freeShipping` 的 `199` 硬编码删除，改读 `sys-config/public` 的 `freeShippingThreshold`。P2 已落地：`cart.ensureLoaded()` 同时调 `config.ensureLoaded()`，`DefaultLayout` 进站也拉一次 |
| `stores/cart.ts:34-49` | `applicableCoupons`/`activeCoupon`/`discount`（取 `value` 最大者） | **整块删除**：`Coupon.scope` 是中文自由文本且从未参与过滤，服务端无选券能力（`8203`），`discountAmount` 恒 `"0.00"` |
| `stores/cart.ts:50-54` | `freight`（本地算 199 门槛 + 晨配加价）、`payTotal` | 删除，运费与应付只认 preview 的 `freightAmount`/`payAmount` |
| `stores/cart.ts:56-65` | `groups`（按 `shopForProduct` 字符串匹配分组） | 删除，改由 `preview` 的 `groups[]` 下发（`shopId` 分组） |
| `api/shop.ts:661-663` | `shopForProduct(p) = brandShops.find(s => s.name === p.brand)` | **删除字符串匹配**：商品卡片直接带 `shopId`（§4.2.1），跨表关系由 FK 表达 |
| `api/shop.ts:665-669` | `shopProducts` 同上按 `brand` 名过滤 | 改 `GET /shop/product?shopId=` |
| `api/shop.ts:692` | `reviewCount = round(base.sold * 0.12) + reviews.length` | **假公式删除**，读 `PRODUCT.review_count`（§4.2.3） |
| `api/community.ts:34` 等 | `author.initials` 手工写死单字 | 服务端下发（`UserBriefVO.initials`，§5.3）；前端只渲染，不再切字 |
| `api/community.ts:257`、`api/user.ts:137` | `date: '1 小时前'`、`time: '09-05 20:12'` 预格式化字符串 | 改回 §1.6 的标准时间格式，**相对时间由前端唯一一处 formatter 计算**（当前没有 formatter，是硬编码文本，必须新增一个而不是继续编文案） |
| `types/shop.ts:71` | `sections: {title, paras: string[]}[]` | `detailBlocks[].paras` 源 `PRODUCT.detail_blocks`，服务端原样下发；前端不再从 `description` 切段合成。P2 已把该文件里 8 个 mock 时代类型（含本行所指的 `ProductDetailInfo`）整体删除，只留前端自持的 `Banner` |
| `api/health.ts:85-91` | `weightSeries`/`sleepSeries` 裸数字数组 | 改 `trend` 接口的 `points[{measuredAt, value}]`（§4.3.2），裸数组契约作废 |
| `api/user.ts:191-197` | `coupons[]` 种子与 `favProductIds`（用 `sku-chenpu` 之类语义 ID） | 券整块删除；收藏 ID 改数字主键字符串 |
| `stores/user.ts:10` | `loggedIn = ref(true)` 硬编码 | 改 `accessToken` 是否存在 + `GET /user/auth/me` 的 401 结果 |

### 8.3 类型改动清单（`src/types/`）

| 现状 | 改为 | 影响面 |
| :-- | :-- | :-- |
| `id: string`（语义 ID，如 `'sku-chenpu'`、`'p-me1'`） | `id: string`（数字主键字符串，如 `'512'`） | 类型不变，值全变；`skuCode` 单独保留 |
| `price: number`、`priceDelta?: number`、金额字段 | **`string`**（R4，保留 DB 小数位） | `types/shop.ts:7,43` 及所有金额；参与展示处需 `Number()` 或用 `Intl.NumberFormat` |
| `stock/qty/sales/points/growthValue/progress` | `number`（保持） | 无 |
| `date: string`（`'10-08'` 类） | `yyyy-MM-dd HH:mm:ss` 或 `yyyy-MM-dd`（§1.6） | 展示层新增格式化 |
| 0/1 布尔列（`isDefault`、`disclosed`、`done`） | `boolean`（R5） | `types/user.ts` 地址、订单时间轴 `isDone` |
| `OrderStatus` 等联合类型 | **照抄 §1.7 枚举常量**，不得自造 | 状态机 `actions[]` 由服务端下发后，前端 `if status===` 分支可删 |
| `VitalCard.abnormalState` | 联合类型补 `'critical'`（§4.3.2 警告的第四个值） | 缺失会让 `critical` 记录渲染成默认态 |
| `Coupon`（`types/user.ts`） | **整个接口删除** | 8203，无券能力 |
| 新增 | `ApiResponse<T>`、`PageResult<T>`、`PreviewResult`、`OrderAction[]`、`OrderCount`（`member-stats.orderCount`） | 需要 `src/api/http.ts`（axios 实例 + §2.4 拦截器） |

---

## 9. 落地清单（P1 前置，按依赖顺序）

本节是本文档交付后、写业务代码前的**机械准备工作**。全部完成后才允许实现 §4 的接口。

| # | 任务 | 位置 | 要点 |
| :-- | :-- | :-- | :-- |
| 1 | `JacksonConfig` | `haiwu-common-web` 新增 | R3 `Long`/`long` 包装 → `ToStringSerializer`；R4 `BigDecimal` → 字符串且**保留 scale**（用 `JsonSerializer` 手写 `toPlainString()`，全局 `WRITE_NUMBERS_AS_STRINGS` 会把 `Integer` 也变字符串，禁止）；R6 时间格式 + `Asia/Shanghai`；JavaTimeModule 注册 |
| 2 | `ErrorCode` 扩充 | `haiwu-common/api/ErrorCode.java:12` | 按 §6.2 全量补（现仅 10 值）；类注释「完整码表在 API接口文档.md 定稿后扩充」可以删掉，改为指向本文档 §6 |
| 3 | `GlobalExceptionHandler` 两处 HTTP 状态 | `haiwu-common-web/advice/GlobalExceptionHandler.java:28,35` | `@ResponseStatus(HttpStatus.BAD_REQUEST)` 与 `@ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)` **都删除**（默认 200）。理由：响应体已是 `ApiResponse`，让前端在 `axios` 的 resolve/reject 两条路径里二选一解析 `code` 不可靠。仅网关的 401/403 保留真实状态码（§1.3） |
| 4 | `traceId` 回填 | 新增 `ResponseBodyAdvice`（`haiwu-common-web`） | 现状：`TraceIdFilter` 只写响应头 `X-Trace-Id` 和 MDC，`ApiResponse.traceId` **从未被赋值**（`ok()`/`fail()` 都不填）。R2 要求 body 内也有，`ResponseBodyAdvice` 从 MDC 取值统一填，业务代码不手工塞 |
| 5 | `PageQuery` / `PageResult` 收口 | `haiwu-common/api/PageResult.java` | 确认 `total`/`page`/`pageSize` 是 `long` 原始类型（R3 序列化器不作用于原始类型，§1.4 要点 1 才成立）；新增 `PageQuery`（`page` 默认 1、`pageSize` 默认 20、上限 100，超限钳制而非报错） |
| 6 | `UserContext` | `haiwu-common-web` 新增 | 读网关注入的 `X-User-Id`，`ThreadLocal` + 请求结束清理；**下游必须校验头存在性**（头缺失即 `401`），禁止把 `X-User-Id` 当可选参数 |
| 7 | `AuthGlobalFilter` | `haiwu-gateway` 新增 | JWT 校验 → 注入 `X-User-Id`、**剥离外部传入的同名头**（否则伪造身份）；§2.3 白名单放行；`USER.status=0` 走 Caffeine 60s + Redis 失效广播（§2.4）；`/internal/**` 不得出现在路由断言 |
| 8 | 引入 `jjwt` | `backend/pom.xml` + `haiwu-common` | 0.12.5（技术方案 §二）；现在依赖树里**没有** JWT 库，第 7 项开工前必须先加，否则会在编码中途临时找库 |
| 9 | CORS | `haiwu-gateway` | `application.yml` 目前**完全没有** CORS 配置（只有五条路由）。定稿：网关统一配 `allowedOriginPatterns`（开发 `http://localhost:5173`）、`allowCredentials: true`、暴露 `X-Trace-Id`；下游五个服务一律不配，避免两处生效叠加成重复头 |
| 10 | 内部接口 | `haiwu-api-client` 四个空壳 | 按 §5.3/§5.4 补签名 + `client/dto` 包；Feign 超时与 `ErrorDecoder`（§5.1）；`X-Internal-Token` 校验拦截器 |
| 11 | `AuthController` | `haiwu-user` 新增 | §2.6 七个端点挂 `/api/v1/user/auth`；**这是 30 个空壳之外的新增 controller**，R9 已登记路径白名单，不再有别的对外新增 |
| 12 | 前端 HTTP 层 | `frontend/src/api/http.ts`（新增） | axios 实例 + §2.4 拦截器（单飞刷新）；`src/api/*.ts` 五个模块的常量导出逐个替换（§8.2/§8.3） |

依赖关系：`1 → 2/3/4/5 → 6 → 7 → 8`（8 必须先于 7），`10` 依赖 `2`，`11` 依赖 `6/7`，`12` 可与 `9–11` 并行。

> 完成 §9 全部 12 项后，P1 的验收标准回到 `docs/后端完整路线.md` §4：**下单主链路（登录 → 加购 → preview → 下单 → mock 支付 → 订单详情）在真接口下端到端可跑通，且 §7 的 24 项降级表现全部可在 UI 上确认。**

---

## 附：本文档与其它文档的引用关系

- `数据库设计v1.5.md:172`、`v2:139` → 本文 **§1.4**（ID 序列化）
- `数据库设计v1.5.md:621`、`v2:1212` → 本文 **§6**（错误码表）
- `数据库设计v1.5.md` §0.5 → 本文 **§7**（降级清单，本文序号为准）
- `docs/后端技术方案.md` §二/§四 → 本文 §1.2、§5.5（版本约束与 MQ 一致性）
- `docs/后端完整路线.md` §2/§3 → 本文 §5.2（调用矩阵）、§9（落地顺序）

**本文档不新增表、不新增列。v1.5 的 29 表 / 455 列不变量优先于任何接口便利性。**
