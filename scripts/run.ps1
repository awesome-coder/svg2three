param(
    [switch]$NoBrowser
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$jar = Get-ChildItem "$root\backend\target\svg2three-backend-*.jar" -ErrorAction SilentlyContinue |
    Select-Object -First 1

if (-not $jar) {
    Write-Host 'No jar found, building first...' -ForegroundColor Yellow
    & "$PSScriptRoot\build.ps1"
    $jar = Get-ChildItem "$root\backend\target\svg2three-backend-*.jar" | Select-Object -First 1
}

if (-not $NoBrowser) {
    Start-Process 'http://127.0.0.1:8080'
}

Write-Host "Starting SVG Forge: $($jar.Name)" -ForegroundColor Cyan
Write-Host 'Open http://127.0.0.1:8080  (Ctrl+C to stop)' -ForegroundColor DarkGray
java -jar $jar.FullName --server.port=8080
