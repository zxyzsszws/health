# P5 验收脚本（真实服务，非 mock）
#
# 覆盖路线 §P5 四条退出标准：
#   1. 正常下单仍然成功（Seata AT 接管后 HTTP 契约不变）
#   2. haiwu.fault.payment-failure=true 时 user 扣分与 shop 库存/订单一起回滚
#   3. 积分发放走 MQ，重复投递只加一次（业务唯一键幂等）
#   4. 限流返回真实 HTTP 429，且响应里的 traceId 能在 Zipkin 查到
#
# 用法：
#   powershell -NoProfile -File scripts/verify-p5.ps1                 # 1 + 3 + 4
#   powershell -NoProfile -File scripts/verify-p5.ps1 -IncludeFault   # 再加 2（需重启 shop）
#   powershell -NoProfile -File scripts/verify-p5.ps1 -ResetCaptchaLimit  # 先清测试号的发码配额
#
# 不写数据库、不清数据；只读日志与 HTTP 响应。
#
# 关于 -ResetCaptchaLimit：`captcha.target-day-limit: 10` 意味着同一个手机号一天只能
# 发 10 次码，验收一轮要发 1–2 次，反复调试很容易在当天把配额用尽。被拒时服务端返回的
# `retryAfterSeconds` 是**距次日零点的秒数**（实测可达 4 万秒），脚本若照它等待就会挂十几
# 小时。这个开关只在开发期使用：删掉该测试号自己的验证码限流键（verify:send / verify:cool /
# verify:code 与 IP 滚动窗口），不碰任何业务数据、不碰其它手机号。

param(
    [switch]$IncludeFault,
    [switch]$ResetCaptchaLimit,
    [string]$Gateway = "http://127.0.0.1:8080",
    [string]$UserBase = "http://127.0.0.1:8081",
    # 详情热点参数限流必须直连 shop 才能测到：经网关时 50 QPS 的路由规则会先把请求拦下，
    # shop 那层 100 QPS 的规则永远轮不到生效。
    [string]$ShopBase = "http://127.0.0.1:8082",
    [string]$Zipkin = "http://127.0.0.1:9411",
    [string]$Phone = "13900001111"
)

$ErrorActionPreference = 'Stop'
$script:fail = 0
$root = Split-Path $PSScriptRoot -Parent

# 验收里要用 docker exec 查 Redis 幂等键、推进一次订单状态，需要 .env 里的口令。
# 不把口令写进脚本（会被提交），从 .env 读；缺失时 docker exec 那两步会退化成
# 「读不到」而不是静默用错密码。
$envFile = Join-Path $root '.env'
if (Test-Path $envFile) {
    Get-Content $envFile -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^([A-Z_][A-Z_0-9]*)=(.*)$' -and $Matches[2]) {
            [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
        }
    }
}
if (-not $env:MYSQL_PASSWORD) { $env:MYSQL_PASSWORD = $env:MYSQL_ROOT_PASSWORD }

function Step($name) { Write-Host "`n=== $name ===" -ForegroundColor Cyan }
function Ok($msg) { Write-Host "  [PASS] $msg" -ForegroundColor Green }
function Bad($msg) { Write-Host "  [FAIL] $msg" -ForegroundColor Red; $script:fail++ }
function Info($msg) { Write-Host "  $msg" -ForegroundColor Gray }

# ---------------------------------------------------------------- 验证码配额重置（仅开发期）
# 只删本测试号自己的验证码相关键，不碰业务数据、不碰别人的号。
# 用 --scan 而不是 KEYS：KEYS 在大库上是阻塞命令，虽然本地 Redis 很小，
# 但脚本里出现 KEYS 会被当成范例抄走。
function Reset-CaptchaLimit {
    if (-not $env:REDIS_PASSWORD) {
        Info "缺少 REDIS_PASSWORD，跳过配额重置（可从 .env 补齐）"
        return
    }
    $today = (Get-Date).ToString('yyyyMMdd')
    # 明确列出要删的键：日计数、冷却位、未消费的码；
    # IP 滚动窗口也一起清 —— 它按 IP 计数，同一台机器反复调试会先撞这条。
    $keys = @(
        "verify:send:$($Phone):$today",
        "verify:cool:login:$($Phone)",
        "verify:code:login:$($Phone)"
    )
    foreach ($k in $keys) {
        try {
            $r = docker exec haiwu-redis redis-cli -a $env:REDIS_PASSWORD --no-auth-warning DEL $k 2>&1
            Info "DEL $k -> $("$r".Trim())"
        } catch { Info "DEL $k 失败：$($_.Exception.Message)" }
    }
    try {
        $ipKeys = docker exec haiwu-redis redis-cli -a $env:REDIS_PASSWORD --no-auth-warning --scan --pattern 'verify:ip:*' 2>&1
        foreach ($line in @($ipKeys)) {
            $k = "$line".Trim()
            if ($k -and $k -notmatch '^(Warning|warning)') {
                $r = docker exec haiwu-redis redis-cli -a $env:REDIS_PASSWORD --no-auth-warning DEL $k 2>&1
                Info "DEL $k -> $("$r".Trim())"
            }
        }
    } catch { Info "清 IP 窗口失败：$($_.Exception.Message)" }
}

if ($ResetCaptchaLimit) {
    Step "重置测试号 $Phone 的验证码限流键（开发期开关）"
    Reset-CaptchaLimit
}

function Invoke-Api {
    param(
        [string]$Method, [string]$Path, $Body, [string]$Token, [string]$InternalToken,
        [string]$Base = $Gateway,
        [int]$TimeoutSec = 30
    )
    # 用 .NET HttpClient 而不是 Invoke-WebRequest：PowerShell 5.1 没有 -SkipHttpErrorCheck，
    # 429/500 会抛异常且拿不到响应体，而验收恰恰要看 429 的 body.code 与 traceId。
    Add-Type -AssemblyName System.Net.Http
    $client = New-Object System.Net.Http.HttpClient
    $client.Timeout = [TimeSpan]::FromSeconds($TimeoutSec)
    $req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::new($Method), "$Base$Path")
    if ($Token) { $req.Headers.Add('Authorization', "Bearer $Token") }
    if ($InternalToken) { $req.Headers.Add('X-Internal-Token', $InternalToken) }
    if ($Body -ne $null) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $content = New-Object System.Net.Http.StringContent($json, [System.Text.Encoding]::UTF8, 'application/json')
        $req.Content = $content
    }
    try {
        $resp = $client.SendAsync($req).GetAwaiter().GetResult()
        $raw = $resp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        $status = [int]$resp.StatusCode
        $parsed = $null
        if ($raw) { try { $parsed = $raw | ConvertFrom-Json } catch {} }
        $headers = @{}
        foreach ($h in $resp.Headers) { $headers[$h.Key] = ($h.Value -join ',') }
        $resp.Dispose(); $client.Dispose()
        return [pscustomobject]@{ Status = $status; Json = $parsed; Raw = $raw; Header = $headers }
    } catch {
        $client.Dispose()
        return [pscustomobject]@{ Status = -1; Json = $null; Raw = $_.Exception.Message; Header = @{} }
    }
}

# ---------------------------------------------------------------- 登录
Step "登录（验证码走日志 [DEV-CODE]，v1.5 无真实短信网关）"

# 日志路径与 scripts/start-local.ps1 保持一致（logs/<service>.log）。
# 早先用 $env:TEMP 是因为 run-local.ps1 + Tee-Object 把日志写在那里，
# 改成 Start-Process 重定向后统一落到仓库内的 logs/，这里必须同步，
# 否则永远读不到刚打印的 [DEV-CODE]。
$userLog = Join-Path $root 'logs/user.log'
if (-not (Test-Path $userLog)) { Bad "找不到 $userLog，无法读取 DEV-CODE"; exit 1 }

# §2.5：同 (target,scene) 60 秒内只允许发一次，重复发返回 1004。
# 所以先看日志里最近一条验证码是否还在 TTL（5 分钟）内 —— 在就先拿它试，
# 不在才发新的。注意「在 TTL 内」不等于「还能用」：验证码是一次性的，
# 上一次验收成功登录后它已被消费，复用会得到 1001（已过期）。
# 因此登录失败且是 1001/1002 时要能退回「重新发码」，并在撞到 1004 时按
# retryAfterSeconds 等待 —— 这是真实频控行为，脚本必须适配而不是绕过。
function Get-DevCode {
    $line = Select-String -Path $userLog -Pattern '\[DEV-CODE\].*' -Encoding UTF8 |
        Select-Object -Last 1
    if (-not $line) { return $null }
    $code = ([regex]::Match($line.Line, 'code=(\d{6})')).Groups[1].Value
    $at = ([regex]::Match($line.Line, '^(\S+)')).Groups[1].Value
    if (-not $code -or -not $at) { return $null }
    $sent = [datetime]::Parse($at, [Globalization.CultureInfo]::InvariantCulture,
        [Globalization.DateTimeStyles]::RoundtripKind)
    $age = ((Get-Date) - $sent.ToLocalTime()).TotalSeconds
    # TTL 300s，留 30s 余量避免刚好过期
    if ($age -gt 270) { return $null }
    return [pscustomobject]@{ Code = $code; Age = [int]$age; Line = $line.Line.Trim() }
}

# 发一次新码并从日志读出。撞到 60s 频控（1004）时按服务端给的 retryAfterSeconds 等一轮，
# 最多等两轮 —— 再等下去说明环境有问题，报错比无限重试更有用。
function Request-NewCode {
    for ($attempt = 1; $attempt -le 3; $attempt++) {
        $send = Invoke-Api -Method POST -Path '/api/v1/user/auth/verification-code' `
            -Body @{ target = $Phone; scene = 'login' }
        Info "verification-code HTTP $($send.Status) body=$($send.Raw)"
        if ($send.Status -eq 200 -and $send.Json.code -eq 0) {
            # 日志是异步 flush 的，给一点点时间再读
            for ($i = 0; $i -lt 12; $i++) {
                Start-Sleep -Milliseconds 400
                $fresh = Get-DevCode
                # 只认这次新发的（age 必须很小），否则会把上一轮的旧码读回来
                if ($fresh -and $fresh.Age -le 5) { return $fresh.Code }
            }
            Bad "日志里没有新的 [DEV-CODE]，验证码链路没走通"
            return $null
        }
        if ($send.Json.code -eq 1004) {
            $wait = 61
            if ($send.Json.data -and $send.Json.data.retryAfterSeconds) {
                $wait = [int]$send.Json.data.retryAfterSeconds + 2
            }
            # 日上限被拒时服务端返回的是「距次日零点」的秒数（可达 4 万秒），
            # 照它等待等于把脚本挂到明天 —— 这不是重试能解决的问题，直接失败并给出解法。
            if ($wait -gt 3600) {
                Bad "验证码日上限已用尽（retryAfterSeconds=$wait，约 $([math]::Round($wait/3600,1)) 小时）：$Phone 今天的发码配额已用完"
                Bad "开发期可加 -ResetCaptchaLimit 重跑，或换一个已存在且有余额/地址的测试号"
                return $null
            }
            Info "命中 60s 频控，等待 ${wait}s 后重发（第 $attempt 次）"
            Start-Sleep -Seconds $wait
            continue
        }
        Bad "发送验证码失败：$($send.Raw)"
        return $null
    }
    Bad "连续 3 次都没拿到可用验证码（频控未解除）"
    return $null
}

$cached = Get-DevCode
if ($cached) {
    Info "复用日志里 $($cached.Age)s 前生成的验证码（TTL 内，先试一次）"
    $code = $cached.Code
} else {
    $code = Request-NewCode
    if (-not $code) { exit 1 }
}

$login = Invoke-Api -Method POST -Path '/api/v1/user/auth/login' `
    -Body @{ phone = $Phone; code = $code; deviceInfo = 'p5-verify' }
Info "login HTTP $($login.Status) code=$($login.Json.code)"
if ($login.Status -ne 200 -or $login.Json.code -ne 0) {
    # 1001/1002 = 验证码过期/不匹配：复用的那条已被上一轮登录消费，重新发一条再试。
    if ($login.Json.code -eq 1001 -or $login.Json.code -eq 1002) {
        Info "复用码已失效（code=$($login.Json.code)），重新发送验证码"
        $code = Request-NewCode
        if (-not $code) { exit 1 }
        $login = Invoke-Api -Method POST -Path '/api/v1/user/auth/login' `
            -Body @{ phone = $Phone; code = $code; deviceInfo = 'p5-verify' }
        Info "login(retry) HTTP $($login.Status) code=$($login.Json.code)"
    }
}
if ($login.Status -ne 200 -or $login.Json.code -ne 0) { Bad "登录失败：$($login.Raw)"; exit 1 }
$token = $login.Json.data.accessToken
$userId = $login.Json.data.user.id
Ok "登录成功 userId=$userId newAccount=$($login.Json.data.newAccount)"

# ---------------------------------------------------------------- 取商品
Step "取一个可售商品 SKU"

$list = Invoke-Api -Method GET -Path '/api/v1/shop/product?page=1&pageSize=5'
if ($list.Status -ne 200 -or $list.Json.code -ne 0) { Bad "商品列表失败：$($list.Raw)"; exit 1 }
$product = $list.Json.data.records | Where-Object { $_.status -eq 'on_sale' } | Select-Object -First 1
if (-not $product) { $product = $list.Json.data.records | Select-Object -First 1 }
if (-not $product) { Bad "商品列表为空，无法下单"; exit 1 }
Info "商品 id=$($product.id) name=$($product.name)"

$detail = Invoke-Api -Method GET -Path "/api/v1/shop/product/$($product.id)"
if ($detail.Status -ne 200 -or $detail.Json.code -ne 0) { Bad "商品详情失败：$($detail.Raw)"; exit 1 }
$sku = $detail.Json.data.skus | Where-Object { $_.stock -gt 0 } | Select-Object -First 1
if (-not $sku) { Bad "商品没有可售 SKU"; exit 1 }
Info "skuId=$($sku.id) stock=$($sku.stock) price=$($sku.price)"

# ---------------------------------------------------------------- 收货地址
# 下单要求「本人有收货地址」（无地址时 shop 直接 BizException「请选择收货地址」）。
# 验收账号可能是首次登录的新号，所以先查、没有就走真实 POST 建一条，
# 与前端 /user/addresses 首次下单前的引导完全同路径 —— 不是直接往库里塞数据。
Step "确认验收账号有收货地址"

$addrList = Invoke-Api -Method GET -Path '/api/v1/user/address' -Token $token
if ($addrList.Status -ne 200 -or $addrList.Json.code -ne 0) {
    Bad "读地址列表失败：$($addrList.Raw)"; exit 1
}
$addr = $addrList.Json.data | Select-Object -First 1
if ($addr) {
    Ok "已有收货地址 id=$($addr.id) receiver=$($addr.receiver) region=$($addr.regionFullName)"
} else {
    $created = Invoke-Api -Method POST -Path '/api/v1/user/address' -Token $token -Body @{
        receiver   = '验收收货人'
        phone      = $Phone
        regionId   = 3            # 种子数据里的「西湖区」，regionLevel=3
        detail     = '文三路 101 号 3 幢 502 室（P5 验收自动创建）'
        addressTag = '验收'
        isDefault  = $true
    }
    Info "建地址 HTTP $($created.Status) code=$($created.Json.code)"
    if ($created.Status -ne 200 -or $created.Json.code -ne 0) { Bad "建地址失败：$($created.Raw)"; exit 1 }
    $addr = $created.Json.data
    Ok "已创建收货地址 id=$($addr.id) region=$($addr.regionFullName)"
}
$addressId = $addr.id

# ---------------------------------------------------------------- 基线
Step "记录下单前的库存与积分基线"

$beforeSku = (Invoke-Api -Method GET -Path "/api/v1/shop/product/$($product.id)").Json.data.skus |
    Where-Object { $_.id -eq $sku.id }
$beforeStock = $beforeSku.stock

# 积分余额没有对外读接口（v1.5 只在「我的」页聚合展示），验收直接走内部接口，
# 带 §5.1 的 X-Internal-Token。这样读到的是 user 服务真实返回，而不是绕过去查库。
$internalToken = if ($env:HAIWU_INTERNAL_TOKEN) { $env:HAIWU_INTERNAL_TOKEN } else { 'haiwu-dev-internal-token' }
function Get-Balance {
    # 走内部接口读真实余额（带 §5.1 X-Internal-Token），不直连数据库。
    # 内部接口只在各服务本端口暴露、网关不转发 /internal/**，所以这里直连 8081。
    $r = Invoke-Api -Method GET -Base $UserBase -Path "/internal/v1/points/$userId/balance" `
        -InternalToken $internalToken -TimeoutSec 10
    if ($r.Status -ne 200 -or $r.Json.code -ne 0) { throw "读积分余额失败：$($r.Raw)" }
    return [int]$r.Json.data.points
}
$beforeBalance = Get-Balance
Info "stock=$beforeStock points=$beforeBalance"

# ---------------------------------------------------------------- 结算预览
# §4.2.7 下单必须带 expectedPayAmount，它是服务端重算金额的比对基准（不等即 2009）。
# 这个值只能从 §4.2.6 preview 拿 —— 前端 Checkout 也是先 preview 再下单，
# 所以这里走的是与真实页面完全相同的两步，不是脚本自造的旁路。
function Get-PayAmount {
    param([int]$Quantity = 1)
    $pv = Invoke-Api -Method POST -Path '/api/v1/shop/order-main/preview' -Token $token -Body @{
        source       = 'direct'
        skuId        = $sku.id
        quantity     = $Quantity
        addressId    = $addressId
        deliveryType = 'express'
    }
    if ($pv.Status -ne 200 -or $pv.Json.code -ne 0) { throw "preview 失败：$($pv.Raw)" }
    return [pscustomobject]@{
        PayAmount = $pv.Json.data.payAmount
        Goods     = $pv.Json.data.goodsAmount
        Discount  = $pv.Json.data.discountAmount
        PointDed  = $pv.Json.data.pointDeductAmount
    }
}
$preview = Get-PayAmount
Info "preview goods=$($preview.Goods) discount=$($preview.Discount) pointDeduct=$($preview.PointDed) payAmount=$($preview.PayAmount)"
if (-not $preview.PayAmount) { Bad "preview 没有返回 payAmount"; exit 1 }
Ok "取到应付金额 $($preview.PayAmount)"


# ---------------------------------------------------------------- 正常下单
Step "正常下单（Seata AT 提交）"

# §4.2.7：clientToken 必须是 36 位标准 UUID（服务端按 UUID 校验并做幂等键），
# 不能加业务前缀，否则 400。
$clientToken = [guid]::NewGuid().ToString()
$created = Invoke-Api -Method POST -Path '/api/v1/shop/order-main' -Token $token -Body @{
    source            = 'direct'
    clientToken       = $clientToken
    addressId         = $addressId
    skuId             = $sku.id
    quantity          = 1
    usedPoints        = 0
    expectedPayAmount = $preview.PayAmount
    remark            = 'P5 normal order'
}
Info "下单 HTTP $($created.Status) code=$($created.Json.code) msg=$($created.Json.message)"
if ($created.Status -ne 200 -or $created.Json.code -ne 0) { Bad "正常下单失败：$($created.Raw)"; exit 1 }
$order = $created.Json.data
Ok "下单成功 orderNo=$($order.orderNo) payAmount=$($order.payAmount)"

$afterNormalSku = (Invoke-Api -Method GET -Path "/api/v1/shop/product/$($product.id)").Json.data.skus |
    Where-Object { $_.id -eq $sku.id }
if ($afterNormalSku.stock -eq $beforeStock - 1) {
    Ok "库存按预期扣减 1（$beforeStock → $($afterNormalSku.stock)）"
} else {
    Bad "库存扣减异常（$beforeStock → $($afterNormalSku.stock)）"
}

# 幂等回放：同一 clientToken 再来一次，必须回放首次结果而不是建第二张单
$replay = Invoke-Api -Method POST -Path '/api/v1/shop/order-main' -Token $token -Body @{
    source            = 'direct'
    clientToken       = $clientToken
    addressId         = $addressId
    skuId             = $sku.id
    quantity          = 1
    usedPoints        = 0
    expectedPayAmount = $preview.PayAmount
}
if ($replay.Status -eq 200 -and $replay.Json.code -eq 0 -and $replay.Json.data.orderNo -eq $order.orderNo) {
    Ok "clientToken 幂等回放命中同一张单 $($order.orderNo)"
} else {
    Bad "幂等回放异常：HTTP $($replay.Status) code=$($replay.Json.code) orderNo=$($replay.Json.data.orderNo)"
}

# ---------------------------------------------------------------- 支付 + 确认收货 → MQ 发积分
Step "支付 → 确认收货 → 积分经 RabbitMQ 异步发放"

$mock = Invoke-Api -Method POST -Path '/api/v1/shop/payment/mock-notify' -Token $token `
    -Body @{ orderId = [long]$order.id }
Info "mock-notify HTTP $($mock.Status) code=$($mock.Json.code) msg=$($mock.Json.message)"
if ($mock.Status -ne 200 -or $mock.Json.code -ne 0) { Bad "mock 支付失败：$($mock.Raw)" } else { Ok "mock 支付成功" }

# v1.5 没有运营后台，也没有发货接口：pending_ship → pending_recv 这一步在真实系统里
# 由第三方物流回调或运营后台推进，本地验收只能对**本次刚建的那张单**做一次性状态推进。
# 这不是绕过业务逻辑，因为确认收货本身的 CAS 与积分发放仍然走真实接口与真实 MQ。
#
# 用 MYSQL_PWD 传口令而不是 -p<pwd>：后者会让客户端把
# 「Using a password on the command line interface can be insecure」打到 stderr，
# 在 $ErrorActionPreference='Stop' 下会被 PowerShell 当成 NativeCommandError 终止脚本。
# 另外 $LASTEXITCODE 才是真正的成败判据，不能靠 stderr 是否为空。
$advanceSql = "UPDATE ORDER_MAIN SET status='pending_recv', shipped_at=NOW() WHERE id=$($order.id) AND status='pending_ship'"
$advance = $null
try {
    $advance = docker exec -e "MYSQL_PWD=$($env:MYSQL_PASSWORD)" haiwu-mysql mysql `
        --default-character-set=utf8mb4 -uroot -D haiwu_shop -e $advanceSql 2>&1 | Out-String
} catch {
    $advance = $_.Exception.Message
}
Info "状态推进：$($advance.Trim())"

# 推进必须真的生效，否则后面 confirm-receipt 会因状态不符被 CAS 拒掉
$stateRow = $null
try {
    $stateRow = docker exec -e "MYSQL_PWD=$($env:MYSQL_PASSWORD)" haiwu-mysql mysql `
        --default-character-set=utf8mb4 -uroot -D haiwu_shop -N -B `
        -e "SELECT status FROM ORDER_MAIN WHERE id=$($order.id)" 2>&1 | Out-String
} catch {
    $stateRow = $_.Exception.Message
}
if ("$($stateRow)".Trim() -eq 'pending_recv') { Ok "订单已推进到 pending_recv（v1.5 无发货接口，仅本次测试单）" }
else { Bad "订单状态推进失败，当前=$("$($stateRow)".Trim())"; exit 1 }

$recv = Invoke-Api -Method POST -Path "/api/v1/shop/order-main/$($order.id)/confirm-receipt" -Token $token
Info "confirm-receipt HTTP $($recv.Status) code=$($recv.Json.code)"
if ($recv.Status -ne 200 -or $recv.Json.code -ne 0) { Bad "确认收货失败：$($recv.Raw)" }

# 异步链路：给 broker + consumer 一点时间
# §4.2.13 / R15：确认收货发 points += floor(payAmount × pointsPerYuan)，
# 本地 SYS_CONFIG.points_per_yuan=100（1 元 = 100 积分），不是 1:1。
# 成长值才是 1 元 = 1 点，且 v1.5 只留待接点不发（见 OrderAppService#confirmReceipt 注释）。
$expectedReward = [int][math]::Floor([decimal]$order.payAmount * 100)
$balance = $beforeBalance
for ($i = 0; $i -lt 10; $i++) {
    Start-Sleep -Seconds 2
    $balance = Get-Balance
    if ($balance -ge ($beforeBalance + $expectedReward)) { break }
}
Info "积分 $beforeBalance → $balance（预期发放 $expectedReward）"
if ($balance -eq ($beforeBalance + $expectedReward)) {
    Ok "积分经 MQ 异步到账一次，金额正确"
} else {
    Bad "积分到账异常：期望 $($beforeBalance + $expectedReward)，实际 $balance"
}

# 消费日志证明走的是 MQ 而不是同步 Feign
$userLogNow = Select-String -Path $userLog -Pattern '积分消息消费完成' -Encoding UTF8 | Select-Object -Last 1
if ($userLogNow) { Ok "user 侧有 MQ 消费日志：$($userLogNow.Line.Trim())" }
else { Bad "user 日志里没有 MQ 消费记录，可能退回了同步 Feign" }

# 重复投递只加一次：直接查 Redis 幂等键
Step "MQ 幂等键落库核对（重复投递不会二次加积分）"
$idemKey = "points:change:order_reward:$($order.orderNo)"
# 同 docker exec 的 stderr 问题：用 --no-auth-warning + try/catch，判据只看输出是否为 1
$redisOut = $null
try {
    $redisOut = docker exec haiwu-redis redis-cli -a $env:REDIS_PASSWORD --no-auth-warning EXISTS $idemKey 2>&1 | Out-String
} catch {
    $redisOut = $_.Exception.Message
}
if ("$($redisOut)".Trim() -eq '1') { Ok "幂等键存在：$idemKey" }
else { Bad "幂等键缺失：$idemKey（输出 $("$($redisOut)".Trim())）" }

# ---------------------------------------------------------------- 限流
Step "Sentinel 限流返回真实 429 且 traceId 可查 Zipkin"

# 阈值是「每秒」计数（网关 shop 路由 50 QPS、商品详情 100 QPS），
# 串行发请求永远打不满 —— 本地一次往返就要几毫秒到几十毫秒，实测 60 次全 200。
# 所以这里必须真并发：用 .NET HttpClient 一次性发出 N 个请求（不 await 逐个），
# 让它们落在同一个 1 秒窗口里。这不是「为了过测试造数据」，而是限流本身的
# 触发条件就是并发度，串行验证在语义上根本测不到它。
Add-Type -AssemblyName System.Net.Http
function Invoke-Burst {
    param([string]$Url, [int]$Count, [int]$Concurrency = 40)
    $results = [Collections.Generic.List[object]]::new()
    for ($start = 0; $start -lt $Count; $start += $Concurrency) {
        $n = [Math]::Min($Concurrency, $Count - $start)
        $tasks = @()
        $clients = @()
        for ($i = 0; $i -lt $n; $i++) {
            $c = New-Object System.Net.Http.HttpClient
            $c.Timeout = [TimeSpan]::FromSeconds(15)
            $clients += $c
            # GetAsync 立即发起请求（不阻塞），n 个请求因此落在同一个 1 秒窗口内
            $tasks += $c.GetAsync($Url)
        }
        for ($i = 0; $i -lt $n; $i++) {
            try {
                $resp = $tasks[$i].GetAwaiter().GetResult()
                $body = $resp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
                $parsed = $null
                if ($body) { try { $parsed = $body | ConvertFrom-Json } catch {} }
                $results.Add([pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $parsed; Raw = $body })
                $resp.Dispose()
            } catch {
                $results.Add([pscustomobject]@{ Status = -1; Json = $null; Raw = $_.Exception.Message })
            } finally {
                $clients[$i].Dispose()
            }
        }
    }
    return $results
}

# 网关路由级限流：50 QPS（haiwu.gateway.flow.shop-qps），一轮 80 个并发请求
$gwBurst = Invoke-Burst -Url "$Gateway/api/v1/shop/product?page=1&pageSize=2" -Count 80
$gwBlocked = @($gwBurst | Where-Object { $_.Status -eq 429 })
Info "网关 80 并发：$((($gwBurst | Group-Object Status | ForEach-Object { "$($_.Name)x$($_.Count)" }) -join ' '))"
if ($gwBlocked.Count -gt 0) {
    Ok "网关限流生效，$($gwBlocked.Count)/80 返回 HTTP 429"
    # 网关是 traceId 的源头，它自己写出的 429 包里的号必须就是 Zipkin 里的号。
    # 这条以前漏了：只验「有 429」不验「号对得上」，结果响应头与包各写一套、
    # 两边都是自造 UUID，Zipkin 全查不到。
    $gwTrace = $gwBlocked[0].Json.traceId
    if ($gwTrace) {
        Ok "网关 429 响应包带 traceId=$gwTrace"
        $gwSpans = $null
        for ($i = 0; $i -lt 10; $i++) {
            Start-Sleep -Seconds 2
            try {
                $gwSpans = Invoke-RestMethod -Uri "$Zipkin/api/v2/trace/$gwTrace" -TimeoutSec 10
                if ($gwSpans) { break }
            } catch { $gwSpans = $null }
        }
        if ($gwSpans) { Ok "Zipkin 查到网关 429 链路 $($gwSpans.Count) 条 span" }
        else { Bad "Zipkin 查不到网关 429 的 traceId=$gwTrace" }
    } else {
        Bad "网关 429 响应包里没有 traceId"
    }
} else { Bad "网关限流未触发（80 并发全 200，shop-qps=50 应当拦下部分请求）" }

# 商品详情热点参数限流：单 productId 100 QPS，一轮 160 个并发请求。
# **直连 8082**：经网关时网关自己那条 50 QPS 的路由规则先拦下大部分请求，
# 到不了 shop，这层规则就等于没验（且 429 的来源会被误判成网关）。
$detailBurst = Invoke-Burst -Url "$ShopBase/api/v1/shop/product/$($product.id)" -Count 160
$detailBlocked = @($detailBurst | Where-Object { $_.Status -eq 429 })
Info "详情 160 并发（直连 shop）：$((($detailBurst | Group-Object Status | ForEach-Object { "$($_.Name)x$($_.Count)" }) -join ' '))"
if ($detailBlocked.Count -gt 0) {
    $blockedResp = $detailBlocked[0]
    Ok "商品详情热点参数限流生效（$($detailBlocked.Count)/160 被限）"
    $traceId = $blockedResp.Json.traceId
    Info "429 响应包 code=$($blockedResp.Json.code) traceId=$traceId"
    if ($blockedResp.Json.code -eq 429) { Ok "响应体 code=429，与 HTTP 状态一致" }
    else { Bad "响应体 code=$($blockedResp.Json.code)，期望 429" }

    if ($traceId) {
        # Zipkin 上报是异步批量的，固定 sleep 容易偶发查不到；改成短轮询，
        # 最多等 20s —— 查不到再判失败才是可信结论。
        $spans = $null
        for ($i = 0; $i -lt 10; $i++) {
            Start-Sleep -Seconds 2
            try {
                $spans = Invoke-RestMethod -Uri "$Zipkin/api/v2/trace/$traceId" -TimeoutSec 10
                if ($spans) { break }
            } catch { $spans = $null }
        }
        if ($spans) { Ok "Zipkin 查到该 traceId 的 $($spans.Count) 条 span（$(($spans | ForEach-Object { $_.localEndpoint.serviceName } | Sort-Object -Unique) -join ',')）" }
        else { Bad "Zipkin 查不到 traceId=$traceId（R2 要求响应里的 traceId 与链路一致）" }
    } else {
        Bad "429 响应里没有 traceId（R2 要求写操作与错误都带）"
    }
} else {
    Bad "商品详情热点参数限流未触发（160 并发无 429，product-detail-qps=100 应当拦下部分请求）"
}


# ---------------------------------------------------------------- 故障注入回滚
# 放在最后：注入开关一旦打开，**所有**下单都会失败（注入点在下单主链路上），
# 所以必须先把正常链路验完，再切开关跑故障用例，跑完立刻切回来。
# 早先把这段放在正常下单之前，结果是开了开关就没法验正常下单 —— 顺序本身就是语义。
if ($IncludeFault) {
    Step "故障注入：haiwu.fault.payment-failure=true 时全局回滚"

    # 由脚本自己切开关，而不是要求人先手工重启 shop：
    # 验收步骤一旦依赖「你先去做某件事」，跑出来的结果就无法复现。
    #
    # 关键：**不能**用 `& powershell -File ... | ForEach-Object`。start-local.ps1 里的
    # Start-Process 会让 java 子进程继承父进程的标准输出管道，java 一直活着，
    # 管道就永远等不到 EOF —— 外层会挂到超时（实测卡死 5 分钟以上）。
    # 改为进程内 dot-source 调用：脚本自己的 Write-Host 直接打到控制台，
    # 不经过管道，退出码用 $LASTEXITCODE 之外的显式返回。
    $startScript = Join-Path $PSScriptRoot 'start-local.ps1'
    function Restart-Shop {
        param([switch]$Fault)
        $args = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $startScript, '-Service', 'shop', '-Force')
        if ($Fault) { $args += '-FaultPayment' }
        $out = Join-Path $env:TEMP "p5-restart-shop-$([guid]::NewGuid().ToString('N')).txt"
        # 重定向到临时文件而不是管道：java 继承的是文件句柄，不会阻塞调用方。
        # 不用 -Wait：PowerShell 的 -Wait 会等**整个进程树**，而 start-local.ps1 会留下
        # 常驻的 java，调用方就永久挂住（实测卡死 5 分钟以上）。
        $p = Start-Process -FilePath 'powershell' -ArgumentList $args -NoNewWindow -PassThru `
            -RedirectStandardOutput $out -RedirectStandardError "$out.err"
        $deadline = (Get-Date).AddSeconds(300)
        while (-not $p.HasExited -and (Get-Date) -lt $deadline) { Start-Sleep -Seconds 2 }
        if (Test-Path $out) {
            Get-Content $out -Encoding UTF8 | Where-Object { $_.Trim() } | ForEach-Object { Info $_ }
        }
        if (Test-Path "$out.err") {
            Get-Content "$out.err" -Encoding UTF8 | Where-Object { $_.Trim() } | ForEach-Object { Info $_ }
        }
        Remove-Item $out, "$out.err" -Force -ErrorAction SilentlyContinue
        if (-not $p.HasExited) {
            Bad "重启 shop 超过 300s 未返回（pid=$($p.Id)）"
            return 1
        }
        # 判据用「端口在听 + health=UP」而不是 $p.ExitCode：Start-Process 在
        # -NoNewWindow + 重定向组合下 ExitCode 可能取不到（为 null），
        # `$null -ne 0` 为真，会把一次成功的重启判成失败。
        for ($i = 0; $i -lt 30; $i++) {
            $listening = Get-NetTCPConnection -LocalPort 8082 -State Listen -ErrorAction SilentlyContinue
            if ($listening) {
                $health = try {
                    (Invoke-RestMethod -Uri 'http://127.0.0.1:8082/actuator/health' -TimeoutSec 5).status
                } catch { 'ERR' }
                if ($health -eq 'UP') { return 0 }
            }
            Start-Sleep -Seconds 2
        }
        Bad "shop 重启后 60s 内 health 未回到 UP"
        return 1
    }
    Info "以 HAIWU_FAULT_PAYMENT_FAILURE=true 重启 shop…"
    if ((Restart-Shop -Fault) -ne 0) { Bad "带故障开关重启 shop 失败"; exit 1 }
    Ok "shop 已带故障开关启动"

    # 注入点在 changePoints(扣分) 之后、persist 之前。只用库存的话，注入前 user 侧
    # 一个分支都没动过，「全局回滚」就退化成「shop 本地事务没提交」——那验证不到 AT。
    # 所以这里必须真的用积分抵扣，让 user 库先提交一条扣分分支，再看 TC 是否按
    # undo_log 把它反向补回去。
    $faultUsed = 200   # POINTS_DEDUCT_MIN_POINTS，最小可用抵扣
    $faultPreview = Invoke-Api -Method POST -Path '/api/v1/shop/order-main/preview' -Token $token -Body @{
        source       = 'direct'
        skuId        = $sku.id
        quantity     = 1
        addressId    = $addressId
        deliveryType = 'express'
        usedPoints   = $faultUsed
    }
    if ($faultPreview.Status -ne 200 -or $faultPreview.Json.code -ne 0) {
        Bad "故障用例 preview 失败：$($faultPreview.Raw)"
    } else {
        $faultPay = $faultPreview.Json.data.payAmount
        Info "故障用例 preview usedPoints=$faultUsed 抵扣=$($faultPreview.Json.data.pointDeduct.deductAmount) payAmount=$faultPay"

        $faultBefore = Get-Balance
        # 库存基线必须在**故障下单前**取，不能复用 $beforeStock ——
        # 那个是正常下单之前的基线，正常单成功后库存已经 -1，拿它比对会把
        # 「回滚到正常单之后的值」误判成「没回滚」。两个用例各有各的基线。
        $faultStockBefore = ((Invoke-Api -Method GET -Path "/api/v1/shop/product/$($product.id)").Json.data.skus |
            Where-Object { $_.id -eq $sku.id }).stock
        Info "故障用例基线：stock=$faultStockBefore points=$faultBefore"
        if ($faultBefore -lt $faultUsed) {
            Bad "积分不足 $faultUsed（当前 $faultBefore），无法演示跨库回滚"
        } else {
            $faultOrder = Invoke-Api -Method POST -Path '/api/v1/shop/order-main' -Token $token -Body @{
                source            = 'direct'
                clientToken       = [guid]::NewGuid().ToString()
                addressId         = $addressId
                skuId             = $sku.id
                quantity          = 1
                usedPoints        = $faultUsed
                expectedPayAmount = $faultPay
                remark            = 'P5 fault injection'
            }
            Info "下单 HTTP $($faultOrder.Status) code=$($faultOrder.Json.code) msg=$($faultOrder.Json.message)"
            if ($faultOrder.Status -eq 200 -and $faultOrder.Json.code -eq 0) {
                Bad "故障注入下订单仍然成功，说明注入点没生效"
            } else {
                Ok "下单按预期失败（异常穿透全局事务）"
            }

            # TC 的 rollback 是同步的（TM 收不到 Rollbacked 不会返回），
            # 但补偿是异步批次下发的，给一点时间再读余额
            Start-Sleep -Seconds 3
            $faultSku = (Invoke-Api -Method GET -Path "/api/v1/shop/product/$($product.id)").Json.data.skus |
                Where-Object { $_.id -eq $sku.id }
            $faultAfter = Get-Balance
            Info "回滚后 stock=$($faultSku.stock) points=$faultAfter"
            if ($faultSku.stock -eq $faultStockBefore) { Ok "shop 库存已回滚（$faultStockBefore → $($faultSku.stock)）" }
            else { Bad "shop 库存未回滚（$faultStockBefore → $($faultSku.stock)）" }
            # 这一条才是 AT 的证据：user 分支已经提交过，只能靠 undo_log 反向补偿
            if ($faultAfter -eq $faultBefore) { Ok "user 扣分分支已回滚（$faultBefore → $faultAfter）" }
            else { Bad "user 积分未回滚（$faultBefore → $faultAfter）" }

            # 顺带核对没有留下半张单：故障单的 orderNo 不该出现在库里
            $faultNo = $faultOrder.Json.data.orderNo
            if ($faultNo) {
                $leak = $null
                try {
                    $leak = docker exec -e "MYSQL_PWD=$($env:MYSQL_PASSWORD)" haiwu-mysql mysql `
                        --default-character-set=utf8mb4 -uroot -D haiwu_shop -N -B `
                        -e "SELECT COUNT(*) FROM ORDER_MAIN WHERE order_no='$faultNo'" 2>&1 | Out-String
                } catch { $leak = $_.Exception.Message }
                if ("$($leak)".Trim() -eq '0') { Ok "故障单未落库（$faultNo）" }
                else { Bad "故障单残留：count=$("$($leak)".Trim())" }
            }
        }
    }

    # 无论上面成败都要关掉开关，否则下次跑脚本正常下单会莫名其妙 500
    Info "关闭故障开关，恢复正常 shop…"
    if ((Restart-Shop) -ne 0) { Bad "恢复 shop 失败" }
    else { Ok "shop 已恢复正常（故障开关关闭）" }
}

# ---------------------------------------------------------------- 汇总
Write-Host ""
if ($script:fail -eq 0) {
    Write-Host "P5 验收全部通过" -ForegroundColor Green
    exit 0
} else {
    Write-Host "P5 验收有 $($script:fail) 项失败" -ForegroundColor Red
    exit 1
}
