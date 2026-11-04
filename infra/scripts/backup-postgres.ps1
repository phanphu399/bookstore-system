# Backup PostgreSQL (dev/demo) bằng docker exec.
# Dùng: powershell -File infra/scripts/backup-postgres.ps1 [-OutDir path]
param(
    [string]$OutDir = "infra/data/backups"
)

$ErrorActionPreference = "Stop"
$container = "bookstore-postgres"
$db = if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "bookstore" }
$user = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "bookstore" }
$stamp  = Get-Date -Format "yyyyMMdd_HHmmss"
$dest   = Join-Path (Resolve-Path ".") $OutDir
New-Item -ItemType Directory -Force -Path $dest | Out-Null
$file = Join-Path $dest "bookstore_$stamp.dump"

Write-Host "Backup $db -> $file"
docker exec $container pg_dump -U $user -Fc -d $db -f "/tmp/backup.dump"
if ($LASTEXITCODE -ne 0) { throw "pg_dump failed" }
docker cp "$container:/tmp/backup.dump" $file
if ($LASTEXITCODE -ne 0) { throw "docker cp failed" }
docker exec $container rm -f /tmp/backup.dump
Write-Host "OK: $file"