$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location "$root\backend"
try {
    Write-Host 'Starting Spring Boot on http://127.0.0.1:8081 ...' -ForegroundColor Cyan
    .\mvnw.cmd spring-boot:run
} finally {
    Pop-Location
}
