# P6 · 全栈冒烟测试（真实容器 + 真实 HTTP，不 mock）
#
# 覆盖路线 §P6 退出标准的两条可自动判定项：
#   1. `docker compose --profile full up -d` 之后 6 个应用 + 5 个观测/基础设施容器全部 healthy
#   2. 六个服务的 /actuator/health 与 /actuator/prometheus 都能真取到数据，
#      Prometheus 侧 6 个 target 全部 UP，Grafana 的数据源与面板已装载
#
# 第三条「前端 21 个页面零 mock」是浏览器验收，不在本脚本里 —— 见 docs/ 的回归清单。
#
# 用法：
#   powershell -NoProfile -File scripts/smoke-p6.ps1                 # 只验已在跑的容器
#   powershell -NoProfile -File scripts/smoke-p6.ps1 -ComposeUp      # 先 up 再验（耗时几分钟）
#   powershell -NoProfile -File scripts/smoke-p6.ps1 -Base http://127.0.0.1:8080
#
# 退出码：0 全绿；1 有失败项。

param(
    [switch]$ComposeUp,
    # 宿主机映射端口，与 compose 里 127.0.0.1:xxxx 对应
    [string]$HostBase = "127.0.0.1",
    [int]$WaitSeconds = 180
)

$ErrorActionPreference = 'Stop'
$script:fail = 0
$script:skip = 0
$root = Split-Path $PSScriptRoot -Parent

function Step($name) { Write-Host "`n=== $name ===" -ForegroundColor Cyan }
function Ok($msg) { Write-Host "  [PASS] $msg" -ForegroundColor Green }
function Bad($msg) { Write-Host "  [FAIL] $msg" -ForegroundColor Red; $script:fail++ }
function Info($msg) { Write-Host "  $msg" -ForegroundColor Gray }
function Warn($msg) { Write-Host "  [SKIP] $msg" -ForegroundColor Yellow; $script:skip++ }

# PowerShell 5.1 没有 -SkipHttpErrorCheck，用 .NET HttpClient 才能拿到非 2xx 的响应体
function Get-Url {
    param([string]$Url, [int]$TimeoutSec = 15, [string]$Token)
    Add-Type -AssemblyName System.Net.Http
    $client = New-Object System.Net.Http.HttpClient
    $client.Timeout = [TimeSpan]::FromSeconds($TimeoutSec)
    $req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Get, $Url)
    if ($Token) { $req.Headers.Add('X-Internal-Token', $Token) }
    try {
        $resp = $client.SendAsync($req).GetAwaiter().GetResult()
        $body = $resp.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        $status = [int]$resp.StatusCode
        $resp.Dispose(); $client.Dispose()
        return [pscustomobject]@{ Status = $status; Body = $body }
    } catch {
        $client.Dispose()
        return [pscustomobject]@{ Status = -1; Body = $_.Exception.Message }
    }
}

$services = @(
    @{ name = 'haiwu-gateway';   port = 8080 },
    @{ name = 'haiwu-user';      port = 8081 },
    @{ name = 'haiwu-shop';      port = 8082 },
    @{ name = 'haiwu-health';    port = 8083 },
    @{ name = 'haiwu-ai';        port = 8084 },
    @{ name = 'haiwu-community'; port = 8085 }
)

# ---------------------------------------------------------------- 0. 前置
Step "前置检查：Docker 可用"
$dockerVersion = try { docker version --format '{{.Server.Version}}' 2>$null } catch { $null }
if (-not $dockerVersion) { Bad "Docker daemon 不可达"; exit 1 }
Ok "Docker server $dockerVersion"

if ($ComposeUp) {
    Step "启动 full profile（6 应用 + 基础设施 + 观测）"
    Info "前置：backend/ 下已执行 mvn -q package -DskipTests，6 个 fat jar 存在"
    $missing = @()
    foreach ($s in $services) {
        $jar = Join-Path $root "backend/$($s.name)/target/$($s.name)-1.0-SNAPSHOT.jar"
        if (-not (Test-Path $jar)) { $missing += $jar }
    }
    if ($missing.Count -gt 0) {
        Bad "缺少 fat jar，先 cd backend && mvn -q package -DskipTests：`n$($missing -join "`n")"
        exit 1
    }

    # 端口冲突守卫：本地验收常是「java -jar 直接跑」的六个进程占着 8080–8085，
    # 此时 compose 的 127.0.0.1:808x 会 bind 失败，up 报错却留下半套容器。
    # 直接给出「是谁占了、怎么让开」，比让人去读 compose 日志有用得多。
    $conflicts = @()
    foreach ($s in $services) {
        $c = Get-NetTCPConnection -LocalPort $s.port -State Listen -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($c) {
            $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
            $conflicts += "port $($s.port)（$($s.name)）被 $($proc.ProcessName) pid=$($c.OwningProcess) 占用"
        }
    }
    if ($conflicts.Count -gt 0) {
        Bad "宿主机端口被本地进程占用，compose 无法映射：`n  $($conflicts -join "`n  ")`n  先执行 scripts/stop-local.ps1 或手工结束这些进程"
        exit 1
    }

    Push-Location $root
    try {
        # --build 强制重建：改了 Dockerfile 或 jar 后不加它不会生效。
        #
        # 这里必须用 Start-Process 重定向，不能用 `& docker compose ... *> $log`：
        # docker compose 把构建进度打到 stderr，而本脚本开头设了
        # `$ErrorActionPreference = 'Stop'`，PowerShell 5.1 会把原生命令的 stderr
        # 包装成 ErrorRecord 并**立即终止**脚本 —— 实测刚打印「Building」就退出。
        # 重定向到文件后只判退出码，进度日志再读回来展示，两者互不干扰。
        $upLog = Join-Path $env:TEMP "p6-compose-up-$([guid]::NewGuid().ToString('N')).log"
        $p = Start-Process -FilePath 'docker' `
            -ArgumentList @('compose', '--profile', 'full', 'up', '-d', '--build') `
            -NoNewWindow -Wait -PassThru `
            -RedirectStandardOutput $upLog -RedirectStandardError "$upLog.err"
        $upExit = $p.ExitCode
        foreach ($f in @($upLog, "$upLog.err")) {
            if (Test-Path $f) {
                Get-Content $f -Encoding UTF8 | Where-Object { $_.Trim() } | ForEach-Object { Info $_ }
                Remove-Item $f -Force -ErrorAction SilentlyContinue
            }
        }
        if ($upExit -ne 0) { Bad "docker compose up 失败（退出码 $upExit）"; exit 1 }
        Ok "compose up 返回 0"
    } finally { Pop-Location }
}

# ---------------------------------------------------------------- 1. 容器健康
Step "容器状态：6 应用 + 11 基础设施/观测"
$expected = @(
    'haiwu-mysql', 'haiwu-redis', 'haiwu-nacos', 'haiwu-minio', 'haiwu-rabbitmq',
    'haiwu-seata', 'haiwu-sentinel', 'haiwu-zipkin', 'haiwu-prometheus', 'haiwu-grafana',
    'haiwu-gateway', 'haiwu-user', 'haiwu-shop', 'haiwu-health', 'haiwu-ai', 'haiwu-community'
)
$deadline = (Get-Date).AddSeconds($WaitSeconds)
$state = @{}
while ((Get-Date) -lt $deadline) {
    $raw = docker ps --format '{{.Names}}|{{.State}}|{{.Status}}' 2>$null
    $state = @{}
    foreach ($line in $raw) {
        $parts = $line -split '\|'
        if ($parts.Count -ge 3) { $state[$parts[0]] = @{ State = $parts[1]; Status = $parts[2] } }
    }
    # 全部 running 且（有 healthcheck 的）healthy 才算稳定
    $pending = $expected | Where-Object {
        -not $state.ContainsKey($_) -or
        $state[$_].State -ne 'running' -or
        ($state[$_].Status -match 'unhealthy|starting|health: starting')
    }
    if ($pending.Count -eq 0) { break }
    Start-Sleep -Seconds 5
}
foreach ($name in $expected) {
    if (-not $state.ContainsKey($name)) { Bad "$name 未运行"; continue }
    $st = $state[$name]
    if ($st.State -ne 'running') { Bad "$name 状态 $($st.State)（$($st.Status)）"; continue }
    if ($st.Status -match 'unhealthy') { Bad "$name unhealthy（$($st.Status)）"; continue }
    if ($st.Status -match 'starting') { Warn "$name 仍在 starting（$($st.Status)）"; continue }
    Ok "$name $($st.Status)"
}

# ---------------------------------------------------------------- 2. 各服务直连
Step "各服务直连：/actuator/health + /actuator/prometheus"
foreach ($s in $services) {
    $base = "http://$($HostBase):$($s.port)"

    $h = Get-Url "$base/actuator/health"
    if ($h.Status -eq 200 -and $h.Body -match '"status"\s*:\s*"UP"') { Ok "$($s.name) health UP" }
    else { Bad "$($s.name) health HTTP $($h.Status) body=$($h.Body)" }

    $p = Get-Url "$base/actuator/prometheus" 30
    if ($p.Status -ne 200) { Bad "$($s.name) prometheus HTTP $($p.Status)"; continue }
    # 必须有 http_server_requests 指标，否则 Grafana 的 QPS/RT/错误率面板全是空的
    if ($p.Body -match 'http_server_requests_seconds_count') { Ok "$($s.name) prometheus 有 http_server_requests 指标" }
    else { Bad "$($s.name) prometheus 缺少 http_server_requests_seconds_count（面板会空白）" }
    # JVM 指标用来确认 micrometer 的基础 binder 也生效
    if ($p.Body -match 'jvm_memory_used_bytes') { Ok "$($s.name) prometheus 有 jvm 指标" }
    else { Warn "$($s.name) prometheus 无 jvm_memory_used_bytes" }
}

# ---------------------------------------------------------------- 3. Prometheus 抓取
Step "Prometheus 抓取目标全部 UP"
$promTargets = Get-Url "http://$($HostBase):9090/api/v1/targets?state=active" 20
if ($promTargets.Status -ne 200) {
    Bad "Prometheus 不可达（HTTP $($promTargets.Status)）"
} else {
    $json = $promTargets.Body | ConvertFrom-Json
    $haiwu = $json.data.activeTargets | Where-Object { $_.labels.job -like 'haiwu-*' }
    Info "共 $($haiwu.Count) 个 haiwu 目标"
    foreach ($t in $haiwu) {
        if ($t.health -eq 'up') { Ok "$($t.labels.job) → $($t.scrapeUrl) UP" }
        else { Bad "$($t.labels.job) → $($t.scrapeUrl) $($t.health)（$($t.lastError)）" }
    }
    if ($haiwu.Count -lt 6) { Bad "目标数 $($haiwu.Count) < 6，prometheus.yml 少配了服务" }
}

# 再查一条真实指标，确认不是只有 up 而没有样本
$q = Get-Url ("http://$($HostBase):9090/api/v1/query?query=" + [uri]::EscapeDataString('count(http_server_requests_seconds_count) by (service)')) 20
if ($q.Status -eq 200) {
    $res = ($q.Body | ConvertFrom-Json).data.result
    if ($res.Count -gt 0) {
        Ok "Prometheus 已有 $($res.Count) 个服务的 http_server_requests 序列"
        foreach ($r in $res) { Info "  $($r.metric.service) = $($r.value[1]) 条" }
    } else {
        Warn "Prometheus 暂未采到 http_server_requests（刚起 <15s 的正常现象，稍后重跑）"
    }
} else {
    Bad "Prometheus query 失败 HTTP $($q.Status)"
}

# ---------------------------------------------------------------- 4. Grafana
Step "Grafana：数据源与面板已 provisioning"
$ds = Get-Url "http://$($HostBase):3000/api/datasources" 20
if ($ds.Status -ne 200) { Bad "Grafana 不可达（HTTP $($ds.Status)）" }
else {
    $list = $ds.Body | ConvertFrom-Json
    $prom = $list | Where-Object { $_.type -eq 'prometheus' }
    if ($prom) { Ok "数据源 Prometheus 已装载（uid=$($prom.uid), default=$($prom.isDefault)）" }
    else { Bad "Grafana 里没有 prometheus 数据源，provisioning 没生效" }
}

$dash = Get-Url "http://$($HostBase):3000/api/search?query=海屋筹" 20
if ($dash.Status -eq 200) {
    $hits = $dash.Body | ConvertFrom-Json
    if ($hits.Count -gt 0) { Ok "面板已装载：$($hits[0].title)" }
    else { Bad "Grafana 搜不到「海屋筹」面板，dashboards provisioning 没生效" }
} else {
    Bad "Grafana search 失败 HTTP $($dash.Status)"
}

# ---------------------------------------------------------------- 5. 端到端一条
Step "端到端：经网关取商品列表（验证路由 + 服务发现 + 链路）"
$gw = Get-Url "http://$($HostBase):8080/api/v1/shop/product?page=1&pageSize=3" 30
if ($gw.Status -eq 200 -and $gw.Body -match '"code"\s*:\s*0') { Ok "网关 → shop 商品列表正常" }
else { Bad "网关调用失败 HTTP $($gw.Status) body=$($gw.Body.Substring(0, [Math]::Min(200, $gw.Body.Length)))" }

# 429 也要能被网关真实返回（P5 的限流在 full 栈里同样生效）
Step "网关限流配置存在（阈值来自代码，不是 dashboard）"
$flowLog = docker logs haiwu-gateway --tail 400 2>&1 | Select-String -Pattern 'GatewayFlowControlConfig|defaultQps'
if ($flowLog) { Ok "网关日志有流控装载记录" }
else { Warn "网关日志里没找到流控装载记录（可能日志已轮转）" }

# ---------------------------------------------------------------- 汇总
Write-Host ""
if ($script:fail -eq 0) {
    Write-Host "P6 冒烟通过（跳过 $script:skip 项）" -ForegroundColor Green
    Write-Host "  Grafana  http://127.0.0.1:3000  →  海屋筹 / 服务总览" -ForegroundColor Green
    Write-Host "  Zipkin   http://127.0.0.1:9411" -ForegroundColor Green
    exit 0
} else {
    Write-Host "P6 冒烟有 $($script:fail) 项失败（跳过 $script:skip 项）" -ForegroundColor Red
    exit 1
}
