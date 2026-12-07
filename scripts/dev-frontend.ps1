$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location "$root\frontend"
try {
    if (-not (Test-Path 'node_modules')) {
        npm.cmd install --no-audit --no-fund
    }
    Write-Host 'Starting Vite on http://127.0.0.1:5173 ...' -ForegroundColor Cyan
    Write-Host 'API requests are proxied to http://127.0.0.1:8081' -ForegroundColor DarkGray
    npm.cmd run dev
} finally {
    Pop-Location
}
