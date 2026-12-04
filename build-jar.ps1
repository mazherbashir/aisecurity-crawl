param(
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$rootDir = $PSScriptRoot
$frontendDir = Join-Path $rootDir "frontend"
$backendDir = Join-Path $rootDir "backend"
$staticDir = Join-Path $backendDir "src\main\resources\static"
$distDir = Join-Path $frontendDir "dist"

Write-Host "[build-jar] Step 1/3: Building React frontend..." -ForegroundColor Cyan
Push-Location $frontendDir
try {
    if (-not (Test-Path "node_modules")) {
        Write-Host "[build-jar] Installing frontend dependencies..." -ForegroundColor Yellow
        npm install
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    npm run build
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
finally {
    Pop-Location
}

Write-Host "[build-jar] Step 2/3: Copying frontend/dist -> backend/src/main/resources/static ..." -ForegroundColor Cyan
if (Test-Path $staticDir) {
    Remove-Item -Path $staticDir -Recurse -Force
}
New-Item -ItemType Directory -Path $staticDir -Force | Out-Null
Copy-Item -Path (Join-Path $distDir "*") -Destination $staticDir -Recurse -Force

Write-Host "[build-jar] Step 3/3: Packaging executable Spring Boot JAR..." -ForegroundColor Cyan
Push-Location $backendDir
try {
    if ($SkipTests) {
        & .\mvnw.cmd clean package -DskipTests
    } else {
        & .\mvnw.cmd clean package
    }
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
finally {
    Pop-Location
}

$jarPath = Join-Path $backendDir "target\raggen-backend-0.1.0.jar"
Write-Host ""
Write-Host "[build-jar] Build complete: $jarPath" -ForegroundColor Green
Write-Host ""
Write-Host "Run with H2 (zero-setup file DB):" -ForegroundColor Yellow
Write-Host "  java -jar backend\target\raggen-backend-0.1.0.jar --spring.profiles.active=h2"
Write-Host ""
Write-Host "Run with PostgreSQL (master DB):" -ForegroundColor Yellow
Write-Host "  java -jar backend\target\raggen-backend-0.1.0.jar --spring.datasource.url=jdbc:postgresql://localhost:5432/raggen --spring.datasource.username=raggen --spring.datasource.password=raggen_password"
Write-Host ""
Write-Host "Or use .\run-jar.ps1 -DbProfile h2 | postgres" -ForegroundColor Cyan
