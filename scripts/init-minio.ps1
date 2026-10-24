$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
if (!(Test-Path '.env')) { Copy-Item '.env.example' '.env' }
$config = @{}
Get-Content '.env' | ForEach-Object {
    if ($_ -match '^([A-Z_][A-Z_0-9]*)=(.*)$') { $config[$Matches[1]] = $Matches[2] }
}
if (!$config['S3_ACCESS_KEY']) {
    $config['S3_ACCESS_KEY'] = 'haiwu_media'
    Add-Content '.env' "`nS3_ACCESS_KEY=haiwu_media"
}
if (!$config['S3_SECRET_KEY']) {
    $random = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($random)
    $rng.Dispose()
    $config['S3_SECRET_KEY'] = -join ($random | ForEach-Object { $_.ToString('x2') })
    Add-Content '.env' "S3_SECRET_KEY=$($config['S3_SECRET_KEY'])"
}
if (!$config['HAIWU_MEDIA_ENABLED']) { Add-Content '.env' 'HAIWU_MEDIA_ENABLED=true' }
docker compose --profile media up -d --wait minio
if ($LASTEXITCODE -ne 0) { throw 'MinIO startup failed' }
# Inject via stdin; never print credentials.
$commands = @'
set -eu
mc alias set setup http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null
mc mb --ignore-existing setup/haiwu-media >/dev/null
mc anonymous set none setup/haiwu-media >/dev/null
cat > /tmp/haiwu-media-policy.json <<'POLICY'
{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":["s3:GetObject","s3:PutObject","s3:DeleteObject"],"Resource":["arn:aws:s3:::haiwu-media/media/user/*","arn:aws:s3:::haiwu-media/media/shop/*"]}]}
POLICY
mc admin policy create setup haiwu-media-app /tmp/haiwu-media-policy.json >/dev/null
mc admin user add setup '__ACCESS__' '__SECRET__' >/dev/null
mc admin policy attach setup haiwu-media-app --user '__ACCESS__' >/dev/null
echo 'Private bucket and restricted application identity ready.'
'@
$commands = $commands.Replace('__ACCESS__', $config['S3_ACCESS_KEY']).Replace('__SECRET__', $config['S3_SECRET_KEY'])
$commands.Replace("`r", '') | docker exec -i haiwu-minio sh
if ($LASTEXITCODE -ne 0) { throw 'MinIO initialization failed' }
docker cp mysql/migrations/20261024_media.sql haiwu-mysql:/tmp/haiwu-media.sql
if ($LASTEXITCODE -ne 0) { throw 'Migration copy failed' }
docker exec haiwu-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 < /tmp/haiwu-media.sql'
if ($LASTEXITCODE -ne 0) { throw 'Media migration failed' }
Write-Host 'Media tables ready. Start user/shop with variables from .env.'
