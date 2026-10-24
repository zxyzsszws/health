# 海屋筹（haiwu）

中医健康管理平台。前后端分离，后端按业务域拆成 5 个微服务 + 1 个网关，全部经网关统一入口。

- 后端技术方案：[docs/后端技术方案.md](docs/后端技术方案.md)
- 接口契约（前端唯一依据）：[docs/API接口文档.md](docs/API接口文档.md)
- 库表设计：[docs/数据库设计v2.md](docs/数据库设计v2.md)
- 开发路线与阶段进度：[docs/后端完整路线.md](docs/后端完整路线.md)

## 一、端口与模块

**前端只允许访问网关 `8080`，禁止直连 `8081`–`8085`**（契约 §1.1）。下游端口只在本地开发时监听 loopback。

| 模块 | 端口 | Nacos 服务名 | 转发前缀 | 当前状态 |
|---|---|---|---|---|
| haiwu-gateway | 8080 | haiwu-gateway | — | 鉴权 + 路由，可用 |
| haiwu-user | 8081 | haiwu-user | `/api/v1/user/**` | **已实现**（鉴权闭环 + 用户/地址域） |
| haiwu-shop | 8082 | haiwu-shop | `/api/v1/shop/**` | **已实现**（商品/购物车/订单/支付 + 超时关单任务） |
| haiwu-health | 8083 | haiwu-health | `/api/v1/health/**` | P3 已实现（档案、体征、体检、调理方案） |
| haiwu-ai | 8084 | haiwu-ai | `/api/v1/ai/**` | P3 已实现（问卷自评，不含图像识别） |
| haiwu-community | 8085 | haiwu-community | `/api/v1/community/**` | P4 已实现（话题、帖子、评论/采纳、点赞/收藏） |

> 各阶段的已完成范围与降级以接口契约为准。P4 社区验收与启动步骤见 [docs/P4社区实施计划.md](docs/P4社区实施计划.md)；社区媒体、人工审核队列仍未开放，P5 尚未开始。
>
> shop 域的商品/SKU **不在 `mysql/init` 里**（§7.2：演示数据不进生产镜像），需要额外执行一次 [seed/01_shop_products.sql](seed/01_shop_products.sql)，见「五、联调验证」。


## 二、环境要求

本项目**没有 mvnw / package-lock 之类的封装**，依赖本机工具链：

| 工具 | 版本 | 验证命令 |
|---|---|---|
| JDK | 17（`maven.compiler.release=17`） | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Node.js | 20+（实测 24.11） | `node -v` |
| Docker Desktop | 能跑 compose | `docker compose version` |

> `pom.xml` 显式设了 `<maven.compiler.parameters>true</maven.compiler.parameters>`。Spring MVC 靠**参数名**绑定 `@RequestParam`/`@PathVariable`，本项目未继承 `spring-boot-starter-parent`，这个开关缺了会出现「参数名对不上、接口全部 400」，不要删。

## 三、启动步骤

> 已完成模块的 MinIO 接入配置、非破坏性增量 SQL、素材导入及启动环境变量见 [docs/MinIO接入.md](docs/MinIO接入.md)。媒体服务通过网关访问，MinIO 桶保持私有，9000/9001 仅监听 loopback。

### 1. 准备环境变量

```bash
cp .env.example .env
```

`.env` 已被 gitignore，**不要提交**。compose 里每个变量都有同名默认值，本地开发留空即可用默认（密码统一 `Haiwu@Dev2026`）。

### 2. 起基础设施（MySQL + Redis + Nacos）

```bash
docker compose up -d          # 只起 P0–P2 必需的三件
docker compose ps             # 三个容器都要 Up (healthy)
```

其余组件按 profile 分层拉起，**不要一次全开**（Windows 上很吃内存）：

```bash
docker compose --profile media up -d                      # + MinIO（媒体上传）
docker compose --profile tx --profile observe up -d       # + RabbitMQ/Seata/Sentinel/Zipkin
docker compose --profile media --profile tx --profile observe down   # 全停
docker compose down -v                                     # 清数据（会删卷，需重跑 init）
```

首次 `up` 时 MySQL 会执行 `mysql/init/*.sql` 建 5 个库并灌种子数据。**若改了 init 脚本，必须 `down -v` 后重来**——那些脚本只在数据卷为空时执行。

### 3. 起后端

**方式 A：IDEA 里直接 Run**（日常开发推荐）。每个模块的 `Application` 主类直接跑，但**务必在 Run Configuration 里补上环境变量**，见下方「四、必配的环境变量」。

**方式 B：命令行。**

先编译并安装共享模块（`haiwu-common` / `haiwu-common-web` / `haiwu-api-client`）。这一步只在本机 Maven 仓库缺包时需要，做过一次即可：

```bash
cd backend
mvn -pl haiwu-common,haiwu-common-web,haiwu-api-client install -DskipTests
```

然后逐模块起（每个模块一个终端）：

```bash
cd backend
export MYSQL_PASSWORD='Haiwu@Dev2026' REDIS_PASSWORD='Haiwu@Dev2026'

mvn -pl haiwu-gateway spring-boot:run      # 8080，必须最先起
mvn -pl haiwu-user    spring-boot:run      # 8081
mvn -pl haiwu-shop    spring-boot:run      # 8082
mvn -pl haiwu-health  spring-boot:run      # 8083
mvn -pl haiwu-ai      spring-boot:run      # 8084
mvn -pl haiwu-community spring-boot:run    # 8085
```

> **不要加 `-am`**。`mvn -pl haiwu-user -am spring-boot:run` 会把 `spring-boot:run` 也作用到聚合 pom `backend` 上，直接报 `Unable to find a suitable main class`。要么先 `install` 共享模块（如上），要么在 IDEA 里跑。

**方式 C：跑 fat jar。**

```bash
cd backend
mvn -pl haiwu-user -am package -DskipTests
mvn -pl haiwu-user package spring-boot:repackage -DskipTests   # 必须单独再跑一次
java -jar haiwu-user/target/haiwu-user-1.0-SNAPSHOT.jar
```

> 两段式不是笔误。本项目未继承 `spring-boot-starter-parent`，`spring-boot-maven-plugin` **没有绑定 `repackage` 执行**，所以单跑 `mvn package` 得到的是**瘦 jar（约 140 KB，无 `Main-Class`），`java -jar` 会报「no main manifest attribute」**。必须显式补 `spring-boot:repackage`，产物才会从 ~140 KB 变成 ~77 MB 的 fat jar。
>
> `repackage` **不能带 `-am`**：它会在共享模块（如 `haiwu-common`，一个纯工具库、无主类）上执行失败，并在 `target/` 里留下一个**被截断的空 jar**。这个空 jar 比 `.class` 新，maven-jar-plugin 之后会跳过重建，于是空 jar 会被 `install` 进本机仓库，接着所有模块启动时报 `NoClassDefFoundError: com/asher/haiwu/common/exception/BizException`。踩了就 `rm -f haiwu-common/target/*.jar*` 再 `mvn -pl haiwu-common,haiwu-common-web,haiwu-api-client clean install -DskipTests`。

### 4. 起前端

```bash
cd frontend
npm install        # 首次
npm run dev        # http://127.0.0.1:5173
```

Vite 已配好代理：`/api` → `http://127.0.0.1:8080`（网关）。前端**不直连**下游端口。

## 四、必配的环境变量

**网关和下游服务都要设 `REDIS_PASSWORD`。** 这是最容易踩的坑：

compose 里的 Redis 用 `--requirepass` 起了，而模块配置的默认值是 `${REDIS_PASSWORD:}`（空）。**不设密码，网关能启动、接口也能通**——因为 `UserStatusCache` 对 Redis 异常做了 `onErrorResume` 降级放行（「网关不该因为缓存不可用把全站打成登录失败」）。但 **`/actuator/health` 会一直返回 `{"status":"DOWN"}`**，Redis 健康指示器连不上。

正确做法是给每个模块都配上（IDEA Run Configuration 的 Environment variables，或命令行 `export`）：

```bash
export MYSQL_PASSWORD='Haiwu@Dev2026'
export REDIS_PASSWORD='Haiwu@Dev2026'
```

配好后 `curl http://127.0.0.1:8080/actuator/health` 应返回 `{"status":"UP"}`。

其余变量都有可用默认值，只有要改端口/地址时才需要覆盖：

| 变量 | 默认 | 说明 |
|---|---|---|
| `MYSQL_HOST` / `MYSQL_PORT` | `127.0.0.1` / `3306` | |
| `MYSQL_USER` / `MYSQL_PASSWORD` | `root` / 空 | 密码必须设 |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6379` | |
| `REDIS_PASSWORD` | 空 | 必须设，否则 health DOWN |
| `NACOS_ADDR` | `127.0.0.1:8848` | |
| `HAIWU_JWT_SECRET` | 仅本地开发的占位值 | **生产必须由 Nacos 共享配置下发**，禁止硬编码 |
| `HAIWU_INTERNAL_TOKEN` | `haiwu-dev-internal-token` | `/internal/v1/**` 的调用凭证 |
| `HAIWU_MOCK_PAY_ENABLED` | `true` | `POST /api/v1/shop/payment/mock-notify` 的开关。**生产必须设 `false`**，否则任何登录用户都能把自己的待支付订单「付」掉 |

## 五、联调验证

按顺序打，任何一步不对就先修再往下：

```bash
# 1) 基础设施
docker compose ps                                  # 三个 Up (healthy)

# 2) 网关与注册
curl http://127.0.0.1:8080/actuator/health         # {"status":"UP"}
curl "http://127.0.0.1:8848/nacos/v1/ns/catalog/services?pageNo=1&pageSize=20&namespaceId=public"
                                                   # serviceList 里要有 6 个 haiwu-*

# 3) 免鉴权接口（白名单，直接 200）
curl "http://127.0.0.1:8080/api/v1/user/region/children"
# {"code":0,...,"fullName":"浙江省",...}   ← 中文正常，不是乱码
curl "http://127.0.0.1:8080/api/v1/shop/product-category/tree"   # 34 个分类
curl "http://127.0.0.1:8080/api/v1/shop/product?page=1&pageSize=4"   # 需要先灌 seed

# 4) 需鉴权接口（未带令牌应 401，而不是 503）
curl -i "http://127.0.0.1:8080/api/v1/shop/cart-item"
# HTTP 401 + {"code":401,"message":"未登录或令牌已失效",...}
```

- **`503`** = 该服务没注册进 Nacos（没启动或注册失败），网关找不到实例。
- **`500` + `NoResourceFoundException`** = 服务在跑，但该域仍是 P0 骨架、没有 handler。

### 走完一遍登录闭环

v1.5 无密码登录，验证码**只走日志**（不接短信/邮件网关）：

```bash
# 1) 发验证码
curl -X POST http://127.0.0.1:8080/api/v1/user/auth/verification-code \
  -H 'Content-Type: application/json' \
  -d '{"target":"13900001001","scene":"login"}'
# {"code":0,"data":{"expiresIn":300,"intervalSeconds":60}}

# 2) 到 haiwu-user 日志里找验证码
#    [DEV-CODE] target=13900001001 scene=login code=254867

# 3) 登录（首次登录自动注册）
curl -X POST http://127.0.0.1:8080/api/v1/user/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"phone":"13900001001","code":"254867"}'
# data.accessToken / data.refreshToken / data.expiresIn:1800 / data.user

# 4) 带令牌访问
curl http://127.0.0.1:8080/api/v1/user/auth/me -H "Authorization: Bearer <accessToken>"
# {"code":0,"data":{"id":"13","phone":"139****1001","loggedIn":true,...}}
```

浏览器里直接打开 <http://127.0.0.1:5173> 也能走同样的流程。

**频控**：同一 `(target, scene)` 60 秒才能重发；同一 IP 每小时 10 次（`haiwu.captcha.ip-hour-limit`）。超了返回 `code=1004` 并带 `data.retryAfterSeconds`。**联调时反复刷新验证码很容易把自己限流**，需要时把该配置临时调大后重启 user 服务。

### 走完一遍下单闭环（P1 退出标准）

先灌商品演示数据（只需一次，重复执行会先删 id 段 1001–1014 再插）：

```bash
docker exec -i haiwu-mysql mysql -uroot -p'Haiwu@Dev2026' < seed/01_shop_products.sql
```

然后按下单链路打（`$T` 换成上一步的 `accessToken`，`$SKU` 取 `GET /shop/product/1001` 返回的 `skus[0].id`）：

```bash
# 0) 加购物车（也可跳过，直接走 source=direct 立即购买）
curl -X POST http://127.0.0.1:8080/api/v1/shop/cart-item \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d "{\"skuId\":\"$SKU\",\"quantity\":1}"

# 1) 结算预览（金额唯一权威，前端所有展示都以这里为准）
curl -X POST http://127.0.0.1:8080/api/v1/shop/order-main/preview \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d '{"source":"cart","addressId":"<地址 id>","deliveryType":"express"}'
# 记下 data.payAmount

# 2) 下单（clientToken 是前端生成的 UUID，10 分钟内重复提交会回放首次结果）
curl -X POST http://127.0.0.1:8080/api/v1/shop/order-main \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d '{"source":"cart","addressId":"<地址 id>","clientToken":"<uuid>","expectedPayAmount":"<上一步的 payAmount>"}'
# data.orderNo / data.id / data.payNo / data.payDeadlineAt

# 3) 发起支付（v1.5 只有 mock 渠道）
curl -X POST http://127.0.0.1:8080/api/v1/shop/payment/prepay \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d '{"orderId":"<订单 id>","payType":"wechat"}'

# 4) 模拟渠道回调成功
curl -X POST http://127.0.0.1:8080/api/v1/shop/payment/mock-notify \
  -H "Authorization: Bearer $T" -H 'Content-Type: application/json' \
  -d '{"orderId":"<订单 id>"}'
# 订单 pending_pay → pending_ship，PAYMENT pending → success

# 5) 再打一次 4)：重复投递不重复记账（返回 code=0，PAYMENT.paid_at 不变）
# 6) 把回调金额改成 1.00 打 /payment/notify：返回 2105 且订单状态不变
```

超时关单：`ORDER_MAIN.pay_deadline_at` 到点后由 `OrderTimeoutJob` 每分钟扫一次，置 `closed` + `cancel_type='timeout'` + 回补 SKU 库存与抵扣积分。想快速验证可以手动把某单的 `pay_deadline_at` 改到过去：

```bash
docker exec haiwu-mysql mysql -uroot -p'Haiwu@Dev2026' \
  -e "UPDATE haiwu_shop.ORDER_MAIN SET pay_deadline_at = NOW() - INTERVAL 1 MINUTE WHERE id = <订单 id>"
```

### 契约要点（读接口返回值时容易误判）

- **业务结果看 `body.code`，不看 HTTP 状态码。** 下游业务失败也是 **HTTP 200** + 非 0 的 `code`。只有**网关鉴权失败**才是真 HTTP 401，且响应体同样是统一响应包。
- **ID 序列化成字符串**：`"id":"13"`。`JacksonConfig` 对 `Long.class` 注册了全局 `ToStringSerializer`，**所有 `Long` 字段**都变字符串，不只是主键——所以秒数/计数类字段（`expiresIn` 等）在代码里用 `int`，保证是裸 number。
- 验证码明文**不得经任何接口外泄**，任何环境都不行；唯一出口是后端日志 `[DEV-CODE]`。v1.5 起验证码存 Redis（`verify:code:*`），Redis 里只有摘要，`VERIFICATION_CODE` 表已删除。

## 六、常见问题

| 现象 | 原因 | 处理 |
|---|---|---|
| 网关路由返回 `503` | 目标服务没在 Nacos 注册 | 起该服务；查 Nacos 服务列表 |
| `/actuator/health` 恒为 `DOWN` | 没设 `REDIS_PASSWORD` | 见「四、必配的环境变量」 |
| `java -jar` 报 no main manifest attribute | 跑的是瘦 jar | 补 `spring-boot:repackage`，见方式 C |
| 启动报 `NoClassDefFoundError: ...BizException` | 本机仓库里的 `haiwu-common` 是空 jar | 见方式 C 的警告，clean 后重装共享模块 |
| `-am spring-boot:run` 报找不到主类 | 插件作用到聚合 pom 上了 | 去掉 `-am`，先 install 共享模块 |
| 接口全部 400 / 参数绑不上 | 编译丢了参数名 | 确认 `maven.compiler.parameters=true` |
| 中文变 `æµ™æ±Ÿçœ` 这类乱码 | init 脚本没声明字符集 | 每个 `mysql/init/*.sql` 与 `mysql/v2/*.sql` 必须在 `USE` 前各自 `SET NAMES utf8mb4;`（每个 `.sql` 是独立 mysql 会话，`00_database.sql` 里的声明不会带过去）。**改完要 `docker compose down -v` 重灌** |
| 改了 `mysql/init/*.sql` 没生效 | 脚本只在数据卷为空时执行 | `docker compose down -v && docker compose up -d` |
| 启动报 `No Feign Client for loadBalancing defined` | 用到了按服务名寻址的 Feign 接口，但 classpath 上没有 loadbalancer | 已在 `haiwu-api-client` 统一声明 `spring-cloud-starter-loadbalancer`；若新增模块绕开该依赖直接注入 Feign 接口，会复现此错 |
| 端口被占 `Port 8080 was already in use` | 上一个进程没退 | `netstat -ano \| findstr :8080` 找到 PID 再结束 |

## 七、仓库结构

```
backend/            9 个 Maven 模块（聚合 pom，未继承 spring-boot-starter-parent）
  haiwu-common/         通用返回包、错误码、异常（纯工具库，无主类）
  haiwu-common-web/     Web 层公共配置（Jackson、全局异常处理）
  haiwu-api-client/     Feign 客户端契约（含 loadbalancer：所有 Feign 接口按服务名寻址）
  haiwu-gateway/        网关：鉴权过滤 + 路由（8080）
  haiwu-user/           用户域（8081）
  haiwu-shop/           商品域（8082）
  haiwu-health/ ai/ community/          P0 骨架（8083–8085）
frontend/           Vue 3 + TS + Vite（5173），src/api/ 是唯一 HTTP 出口
mysql/
  init/             首次建库 + 种子数据（compose 挂载的是这个）
  v2/               库表 v2 版本，供重建时替换 init
seed/               演示数据（商品/SKU 等），**不挂进 compose**，按需手动执行
docs/               技术方案、接口契约、库表设计、路线图
docker-compose.yaml 本地基础设施（按 profile 分层）
```

## 八、安全须知

- `HAIWU_JWT_SECRET` 的默认值**仅供本地开发**，生产必须由 Nacos 共享配置下发。
- 网关会**先剥掉外部传入的 `X-User-Id` 类请求头**，再注入自己解析出的身份，防止伪造。
- 下游端口 `8081`–`8085` **不得对宿主/局域网暴露**，前端只走 `8080`。
- `/internal/v1/**` 必须带 `X-Internal-Token`，不匹配返回 HTTP 403。
- 脱敏列（`password_hash`、`refresh_token_hash`、Redis `verify:code:*` 的 `hash` 字段、`default_uk`、`channel_payload`、`raw_result`、`updated_by`、`deleted_at`）不得出现在任何响应里。
- compose 里的密码都是本地开发默认值，端口只绑 `127.0.0.1`；`.env` 已 gitignore，不要提交。
