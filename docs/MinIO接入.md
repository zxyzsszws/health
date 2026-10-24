# 已完成模块的 MinIO 接入（R12 修订）

本次为 P4 之前的媒体能力补齐，不启动社区，不改变问卷判定、不启用 OCR 或图像识别。

## 契约与数据边界

- 修订 API 文档 R12：已接入的 user/shop 媒体允许真实 fileId 和网关相对 URL；旧数据的 0 仍表示未关联文件。社区与 AI 的文件字段仍按原降级执行。
- 不新增微服务、schema 或 Feign 调用。user、shop 各自在自己的 schema 中维护 `MEDIA_FILE`，共享 S3 客户端代码但不共享数据库查询。
- 私有桶 `haiwu-media`；对象 key 为 `media/{domain}/{yyyyMM}/{uuid}.{ext}`。数据库存 bucket/key，不存临时签名 URL。
- 商品媒体为公开展示内容；头像只公开已绑定头像。上传只允许 JPEG/PNG，校验文件头与图片解码，最大 5 MiB / 1600 万像素。禁止 SVG/HTML，原始文件名不参与对象路径。
- 应用使用受限 S3 凭据，不使用 root 凭据；端口 9000/9001 仅绑定 127.0.0.1。浏览器只使用网关媒体 URL，不获取 S3 凭据。
- 新增表属于本次显式媒体扩展，不追改 v1.5 历史快照；增量 SQL 不删除原数据。

## 封闭路径清单增补

| 方法 | 路径 | 语义 / 权限 |
|---|---|---|
| POST | `/api/v1/user/media/avatar` | multipart `file`；`user:profile:edit`，上传后绑定本人头像；返回 fileId/url |
| GET | `/api/v1/user/media/{id}` | 仅已绑定头像公开读取，其余 404 |
| GET | `/api/v1/shop/media/{id}` | 仅公开商品素材读取 |

商品卡片新增 `mainImageUrl`、图集新增 `url`；用户资料新增 `avatarUrl`。旧字段兼容保留。商品演示素材由初始化脚本上传，业务接口不新增运营商品编辑能力。

体检报告当前只有手工指标录入，没有附件上传入口；本次不新增报告导入或附件业务。AI 的 `imageFileId=0` 仍为问卷占位。

## 部署与验证

```powershell
# 首次 / 重复初始化：不删除原表、卷或非零文件引用
powershell -ExecutionPolicy Bypass -File scripts/init-minio.ps1
node scripts/seed-media.mjs

# 先安装共享依赖，再分别在三个终端运行
cd backend
mvn -pl haiwu-user,haiwu-shop,haiwu-gateway -am install -DskipTests
cd ..
powershell -ExecutionPolicy Bypass -File scripts/run-local.ps1 gateway
powershell -ExecutionPolicy Bypass -File scripts/run-local.ps1 user
powershell -ExecutionPolicy Bypass -File scripts/run-local.ps1 shop
```

`.env` 由初始化脚本追加应用凭据（不打印、不提交）；compose 不会自动把 `.env` 注入 IDEA/Maven，IDEA 需显式配置同名环境变量。`HAIWU_MEDIA_ENABLED=true`、`S3_ENDPOINT`、`S3_BUCKET`、`S3_ACCESS_KEY`、`S3_SECRET_KEY` 仅对 user/shop 启用。

- S3: `http://127.0.0.1:9000`；控制台: `http://127.0.0.1:9001`，root 凭据见本地 `.env`/compose 开发默认值，不提供给前端。
- 演示素材脚本使用受限应用凭据，上传 10 张现有素材；只回填商品主图/图集中 fileId=0 的映射，不改历史订单快照、不覆盖用户文件。
- 首次部署执行 `20261024_media.sql`；若使用了接入开发中的早期表且缺少 `source_name`，仅此时执行 `20261024_media_source.sql`，不可重复执行 ALTER。
- 旧订单 fileId=0 继续本地素材兼容，后续订单自动快照真实商品 fileId。AI/社区保持原样。

## 实测结果（2026-10-24）

- 后端 user/shop/gateway 及共享依赖 Maven install 通过；前端 Vite build、`vue-tsc --noEmit` 通过。构建使用 `-DskipTests`，以下为真实运行验收，不声称单元测试覆盖。
- 初始化及素材导入重复执行通过；10 张素材已写入私有桶，商品非零引用不覆盖。
- `node scripts/check-media.mjs`：商品真实网关图片 HTTP 200，Content-Type 为图片且内容非空；缺失媒体 404；未登录上传 401；私有桶匿名访问 403。
- 测试账号登录后设置 `MEDIA_TEST_TOKEN` 再运行同脚本：JPEG 头像上传、本人绑定、匿名展示通过；替换后旧头像 URL 为 404；伪造 PNG、超过 5 MiB、缺少 file 均返回业务码 400。
- 下游本机权限负例：无授权角色请求头像上传返回业务码 403。下游用户上下文头仅为网关信任边界内部协议，不可把下游端口暴露给外部。
- Playwright：个人中心文件选择上传后，刷新页面仍有两处真实头像成功解码（个人中心及顶部导航）。商城页面实际商品图片通过 `/api/v1/shop/media/*` 成功加载；屏外 lazy 图片不以未加载状态判失败。
- 本轮仅启动 user/shop/gateway，个人中心/商城调用未启动的 AI、health 时出现 503；这不是媒体请求失败，本次不声称重验 P3 或全站无控制台错误。
- 开发服务注册 IP 已固定为 `127.0.0.1`。初次联调在服务尚未就绪时出现网关 500/503，服务注册完成后媒体脚本通过。

本次边界：商品/图集、购物车/结算/订单图片及用户头像；首页静态横幅、店铺素材、AI/社区仍保留既有方式。体检附件与 OCR 不新增。旧头像对象/元数据保留但解绑后不可公开读取；生命周期清理任务不在本次范围内。

运行环境重启会停止后台前后端进程；按上述启动命令恢复即可，无需重复执行补列 ALTER。凭据仅留在忽略的本地 `.env`，不要提交测试会话或浏览器存储文件。
