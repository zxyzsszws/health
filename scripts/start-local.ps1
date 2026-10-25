# 后台启动单个服务并把 stdout/stderr 落到 logs/<service>.log
#
# 为什么不用 run-local.ps1 + Tee-Object：那个脚本是前台阻塞的，一旦宿主 shell 被取消，
# 进程的 stdout 管道就断了，之后所有运行时日志（含 [DEV-CODE] 验证码）都无处可查。
# 这里用 Start-Process 显式重定向到文件，进程与日志生命周期都独立于调用它的终端。
#
# 用法：
#   powershell -NoProfile -File scripts/start-local.ps1 -Service user
#   powershell -NoProfile -File scripts/start-local.ps1 -Service shop -Force
#   powershell -NoProfile -File scripts/start-local.ps1 -Service shop -FaultPayment -Force
#
# 为什么故障注入用 switch 而不是 -EnvVars @{...}：`powershell -File` 传不了 hashtable
# （命令行只能传字符串，会报 Cannot convert "System.Collections.Hashtable"），
# 而从别的 .ps1 里用 & 调用时又能传 —— 两种调用方式行为不一致最容易被误用。
# 验收需要的覆盖项就这一条，做成具名开关，两条路径都能用。

param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('user', 'shop', 'gateway', 'health', 'ai', 'community')]
    [string]$Service,
    # 额外环境变量，覆盖 .env 里的同名项（仅在进程内 & 调用时可用）
    [hashtable]$EnvVars = @{},
    # P5 验收专用：打开 shop 的支付故障注入（haiwu.fault.payment-failure=true）
    [switch]$FaultPayment,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$logDir = Join-Path $root 'logs'
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Force -Path $logDir | Out-Null }

$logFile = Join-Path $logDir "$Service.log"
$errFile = Join-Path $logDir "$Service.err.log"

# 端口映射：服务名 → 端口，用来判断是否已在运行
$portMap = @{ user = 8081; shop = 8082; health = 8083; ai = 8084; community = 8085; gateway = 8080 }
$port = $portMap[$Service]

$existing = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
    Select-Object -First 1
if ($existing) {
    if (-not $Force) {
        Write-Host "$Service 已在运行（port $port pid $($existing.OwningProcess)），跳过。要重启加 -Force" -ForegroundColor Yellow
        exit 0
    }
    Write-Host "停止旧进程 pid $($existing.OwningProcess)" -ForegroundColor Yellow
    Stop-Process -Id $existing.OwningProcess -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 3
}

# 读取 .env（与 run-local.ps1 同一口径），再叠加调用方传入的覆盖项
$vars = @{}
if (Test-Path (Join-Path $root '.env')) {
    Get-Content (Join-Path $root '.env') | ForEach-Object {
        if ($_ -match '^([A-Z_][A-Z_0-9]*)=(.*)$' -and $Matches[2]) { $vars[$Matches[1]] = $Matches[2] }
    }
}
if (-not $vars['MYSQL_PASSWORD'] -and $vars['MYSQL_ROOT_PASSWORD']) {
    $vars['MYSQL_PASSWORD'] = $vars['MYSQL_ROOT_PASSWORD']
}
foreach ($k in $EnvVars.Keys) { $vars[$k] = $EnvVars[$k] }
if ($FaultPayment) { $vars['HAIWU_FAULT_PAYMENT_FAILURE'] = 'true' }

# 媒体存储只给 user/shop 开（health/ai/community/gateway 不需要对象存储）
if ($Service -notin @('user', 'shop')) { $vars['HAIWU_MEDIA_ENABLED'] = 'false' }
# 开发期下游服务一律只听 127.0.0.1，不暴露局域网
$vars['SERVER_ADDRESS'] = '127.0.0.1'
$vars['SPRING_CLOUD_NACOS_DISCOVERY_IP'] = '127.0.0.1'

# 逐项注入到当前进程环境，子进程（mvn → java）会继承
foreach ($k in $vars.Keys) { [Environment]::SetEnvironmentVariable($k, $vars[$k], 'Process') }

if (Test-Path $logFile) { Remove-Item $logFile -Force }
if (Test-Path $errFile) { Remove-Item $errFile -Force }

# 直接跑 package 产出的可执行 fat jar，而不是 mvn spring-boot:run：
#  1) 重定向到文件时 mvn 的输出是块缓冲的，日志会长时间为 0 字节，验证码根本读不到；
#  2) java -jar 顺带验证了 P6 镜像要用的那个产物。
#
# 注意：这里**不能**让 java 继承本进程的 stdout。Start-Process 默认会把子进程挂到
# 当前控制台；当调用方是 `& powershell -File start-local.ps1 | ForEach-Object {...}` 时，
# 那个管道会一直等 java 退出才 EOF —— java 是常驻服务，调用方就永久挂住。
# RedirectStandardOutput/Error 已把 java 的输出接到文件，这里再显式 -NoNewWindow:$false
# 让它不共享控制台，保证任何调用方式都不会因为「子进程还活着」而卡住。
$jar = Join-Path $root "backend/haiwu-$Service/target/haiwu-$Service-1.0-SNAPSHOT.jar"
if (-not (Test-Path $jar)) {
    Write-Host "缺少 $jar，先在 backend 下执行 mvn -q package -DskipTests" -ForegroundColor Red
    exit 1
}

$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
$argList = @(
    '-Dfile.encoding=UTF-8',
    '-Duser.timezone=Asia/Shanghai',
    '-jar', "`"$jar`""
)

$p = Start-Process -FilePath $java -ArgumentList $argList `
    -WorkingDirectory (Join-Path $root 'backend') `
    -RedirectStandardOutput $logFile -RedirectStandardError $errFile `
    -WindowStyle Hidden -PassThru

Write-Host "$Service 启动中 pid=$($p.Id) log=$logFile" -ForegroundColor Cyan

# 最多等 150s 直到端口监听
$deadline = (Get-Date).AddSeconds(150)
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 3
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        $health = try {
            (Invoke-RestMethod -Uri "http://127.0.0.1:$port/actuator/health" -TimeoutSec 5).status
        } catch { 'ERR' }
        Write-Host "$Service 已监听 port $port，health=$health" -ForegroundColor Green
        exit 0
    }
    if ($p.HasExited) {
        Write-Host "$Service 启动失败（退出码 $($p.ExitCode)），见 $errFile" -ForegroundColor Red
        Get-Content $logFile -Tail 30 -Encoding UTF8 -ErrorAction SilentlyContinue
        exit 1
    }
}

Write-Host "$Service 150s 内未监听 port $port，见 $logFile" -ForegroundColor Red
exit 1
