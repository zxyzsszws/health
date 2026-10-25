# 停掉由 scripts/start-local.ps1 拉起的本地服务进程
#
# 为什么需要它：start-local.ps1 是后台 java -jar，进程与终端无关，
# 关掉终端不会停服务。P6 要跑 `compose --profile full` 时这六个进程
# 正占着 8080–8085，容器映射不上去。与其让人手工去任务管理器里找
# 六个 javaw.exe，不如按端口精确定位。
#
# 只杀「监听该端口」的那一个 pid，不做按进程名批量杀 —— 宿主机上
# 可能还有别的 Java 程序（IDE、其他项目），按名字杀会误伤。
#
# 用法：
#   powershell -NoProfile -File scripts/stop-local.ps1              # 停六个业务服务
#   powershell -NoProfile -File scripts/stop-local.ps1 -Service shop # 只停一个
#   powershell -NoProfile -File scripts/stop-local.ps1 -WhatIf       # 只看谁在跑

param(
    [ValidateSet('user', 'shop', 'gateway', 'health', 'ai', 'community', 'all')]
    [string]$Service = 'all',
    [switch]$WhatIf
)

$ErrorActionPreference = 'Stop'

$portMap = [ordered]@{
    gateway   = 8080
    user      = 8081
    shop      = 8082
    health    = 8083
    ai        = 8084
    community = 8085
}

$targets = if ($Service -eq 'all') { $portMap.Keys } else { @($Service) }

$stopped = 0
foreach ($name in $targets) {
    $port = $portMap[$name]
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $conn) {
        Write-Host "$name（port $port）未在运行" -ForegroundColor DarkGray
        continue
    }
    $proc = Get-Process -Id $conn.OwningProcess -ErrorAction SilentlyContinue
    $label = "$name（port $port）pid=$($conn.OwningProcess) $($proc.ProcessName)"
    if ($WhatIf) {
        Write-Host "将停止 $label" -ForegroundColor Yellow
        continue
    }
    Stop-Process -Id $conn.OwningProcess -Force -ErrorAction SilentlyContinue
    Write-Host "已停止 $label" -ForegroundColor Green
    $stopped++
}

if (-not $WhatIf) {
    if ($stopped -eq 0) { Write-Host "没有需要停止的进程" -ForegroundColor DarkGray }
    else { Write-Host "共停止 $stopped 个进程（logs/ 下的日志保留）" -ForegroundColor Cyan }
}
