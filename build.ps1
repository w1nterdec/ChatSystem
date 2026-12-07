# 编译脚本
$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$src = Join-Path $root "src"
$out = Join-Path $root "out"
$lib = Join-Path $root "lib"

if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Path $out | Out-Null

$cp = "$lib\*"
Write-Host "正在编译..." -ForegroundColor Cyan
javac -encoding UTF-8 -cp $cp -d $out (Get-ChildItem -Path $src -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -eq 0) {
    Write-Host "编译成功，输出目录: $out" -ForegroundColor Green
} else {
    Write-Host "编译失败" -ForegroundColor Red
    exit 1
}
