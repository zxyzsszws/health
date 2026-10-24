param([Parameter(Mandatory=$true)][ValidateSet('user','shop','gateway','health','ai','community')][string]$Service)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Get-Content (Join-Path $root '.env') | ForEach-Object {
    if ($_ -match '^([A-Z_][A-Z_0-9]*)=(.*)$' -and $Matches[2]) {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
if (!$env:MYSQL_PASSWORD) { $env:MYSQL_PASSWORD = $env:MYSQL_ROOT_PASSWORD }
if ($Service -notin @('user','shop')) { $env:HAIWU_MEDIA_ENABLED = 'false' }
Set-Location (Join-Path $root 'backend')
# Development downstream services must never listen on LAN.
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SPRING_CLOUD_NACOS_DISCOVERY_IP = '127.0.0.1'
mvn -pl "haiwu-$Service" spring-boot:run
exit $LASTEXITCODE
