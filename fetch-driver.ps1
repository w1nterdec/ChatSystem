# 自动下载 SQLite JDBC 驱动到 lib 目录
$ErrorActionPreference = "Stop"
$libDir = Join-Path $PSScriptRoot "lib"
if (-not (Test-Path $libDir)) {
    New-Item -ItemType Directory -Path $libDir | Out-Null
}

# 查找已有 jar
$existing = Get-ChildItem -Path $libDir -Filter "sqlite-jdbc*.jar" -ErrorAction SilentlyContinue
if ($existing) {
    Write-Host "已存在 SQLite 驱动: $($existing.Name)" -ForegroundColor Green
    exit 0
}

$url = "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.42.0.0/sqlite-jdbc-3.42.0.0.jar"
$dest = Join-Path $libDir "sqlite-jdbc-3.42.0.0.jar"
Write-Host "正在下载 SQLite JDBC 驱动..." -ForegroundColor Cyan
try {
    Invoke-WebRequest -Uri $url -OutFile $dest -UseBasicParsing
    Write-Host "下载完成: $dest" -ForegroundColor Green
} catch {
    Write-Host "自动下载失败，请手动从 https://github.com/xerial/sqlite-jdbc/releases 下载 jar 放入 lib 目录" -ForegroundColor Red
    exit 1
}
