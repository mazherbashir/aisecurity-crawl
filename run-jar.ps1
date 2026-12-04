param(
    [ValidateSet("h2", "postgres")]
    [string]$DbProfile = "h2",
    [int]$Port = 8080,
    [string]$ApiKey,
    [string]$DatabaseUrl,
    [string]$DatabaseUser,
    [string]$DatabasePassword
)

$ErrorActionPreference = "Stop"

$jarPath = Join-Path $PSScriptRoot "backend\target\raggen-backend-0.1.0.jar"
if (-not (Test-Path $jarPath)) {
    Write-Error "JAR not found at $jarPath. Run .\build-jar.ps1 first."
    exit 1
}

$argsList = @("-jar", $jarPath, "--server.port=$Port")

if ($DbProfile -eq "h2") {
    $h2Path = (Join-Path $PSScriptRoot "backend\data\raggen-h2") -replace '\\', '/'
    $argsList += "--spring.profiles.active=h2"
    $argsList += "--spring.datasource.url=jdbc:h2:file:${h2Path};AUTO_SERVER=TRUE;MODE=PostgreSQL"
    Write-Host "[run-jar] Starting standalone JAR with H2 database ($h2Path) on http://localhost:$Port ..." -ForegroundColor Cyan
} else {
    Write-Host "[run-jar] Starting standalone JAR with PostgreSQL (master DB) on http://localhost:$Port ..." -ForegroundColor Cyan
    if ($DatabaseUrl)      { $argsList += "--spring.datasource.url=$DatabaseUrl" }
    if ($DatabaseUser)     { $argsList += "--spring.datasource.username=$DatabaseUser" }
    if ($DatabasePassword) { $argsList += "--spring.datasource.password=$DatabasePassword" }
}

if ($ApiKey) {
    $argsList += "--raggen.llm.gemini-api-key=$ApiKey"
} elseif (-not $env:GOOGLE_API_KEY) {
    Write-Host "[run-jar] Note: GOOGLE_API_KEY is not set. Pass -ApiKey or set GOOGLE_API_KEY for Gemini API, or use Ollama Local in the UI." -ForegroundColor Yellow
}

& java @argsList
