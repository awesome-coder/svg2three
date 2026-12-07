param(
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$npm = 'npm.cmd'

Write-Host ''
Write-Host '==> [1/3] Building React frontend' -ForegroundColor Cyan
Push-Location "$root\frontend"
try {
    if (-not (Test-Path 'node_modules')) {
        & $npm install --no-audit --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'npm install failed' }
    }
    & $npm run build
    if ($LASTEXITCODE -ne 0) { throw 'Vite build failed' }
} finally {
    Pop-Location
}

Write-Host ''
Write-Host '==> [2/3] Copying frontend into Spring Boot static resources' -ForegroundColor Cyan
$static = "$root\backend\src\main\resources\static"
if (Test-Path $static) {
    Remove-Item -Recurse -Force $static
}
New-Item -ItemType Directory -Force -Path $static | Out-Null
Copy-Item "$root\frontend\dist\*" $static -Recurse -Force

Write-Host ''
Write-Host '==> [3/3] Packaging executable Spring Boot jar' -ForegroundColor Cyan
Push-Location "$root\backend"
try {
    $mvnArgs = @('-q', 'package')
    if ($SkipTests) { $mvnArgs += '-DskipTests' }
    & .\mvnw.cmd @mvnArgs
    if ($LASTEXITCODE -ne 0) { throw 'Maven package failed' }
} finally {
    Pop-Location
}

$jar = Get-ChildItem "$root\backend\target\svg2three-backend-*.jar" | Select-Object -First 1
Write-Host ''
Write-Host "Build complete: $($jar.FullName)" -ForegroundColor Green
Write-Host 'Run with:  .\scripts\run.ps1' -ForegroundColor Green
