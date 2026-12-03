param(
    [ValidateSet("h2", "postgres")]
    [string]$DbProfile = "h2",
    [switch]$Clean
)

$ErrorActionPreference = "Stop"

$backendDir = Join-Path $PSScriptRoot "backend"
Push-Location $backendDir

try {
    if ($DbProfile -eq "h2") {
        $env:SPRING_PROFILES_ACTIVE = "h2"
        Write-Host "[raggen] Using H2 file database profile (SPRING_PROFILES_ACTIVE=h2)" -ForegroundColor Cyan
    } else {
        Remove-Item Env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
        Write-Host "[raggen] Using PostgreSQL default profile" -ForegroundColor Cyan
    }

    if (-not $env:GOOGLE_API_KEY) {
        Write-Host "[raggen] Note: GOOGLE_API_KEY is not set. Set it for Gemini API, or use Ollama Local in the UI." -ForegroundColor Yellow
    }

    if ($Clean) {
        Write-Host "[raggen] Cleaning and compiling backend..." -ForegroundColor Green
        & .\mvnw.cmd clean compile
    } else {
        Write-Host "[raggen] Compiling backend..." -ForegroundColor Green
        & .\mvnw.cmd compile
    }

    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    Write-Host "[raggen] Starting Spring Boot backend on http://localhost:8080 ..." -ForegroundColor Green
    & .\mvnw.cmd spring-boot:run
}
finally {
    Pop-Location
}
