$ErrorActionPreference = 'Stop'

$envFile = Join-Path $PSScriptRoot '.env'
$apiDirectory = Join-Path $PSScriptRoot 'apps\api'
$mavenWrapper = Join-Path $apiDirectory 'mvnw.cmd'

if (-not (Test-Path -LiteralPath $envFile)) {
    Write-Error 'Missing .env in the repository root. Copy .env.example to .env and add the database settings.'
    exit 1
}

$settings = Get-Content -LiteralPath $envFile -Raw | ConvertFrom-StringData
$jwtSecret = $settings['JWT_SECRET']
if ([string]::IsNullOrWhiteSpace($jwtSecret)) {
    $secretBytes = New-Object byte[] 32
    $randomGenerator = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
    $randomGenerator.GetBytes($secretBytes)
    $jwtSecret = [Convert]::ToBase64String($secretBytes)
    $randomGenerator.Dispose()
    $rawContent = Get-Content -LiteralPath $envFile -Raw
    if ($rawContent.Length -gt 0 -and -not $rawContent.EndsWith("`n")) {
        Add-Content -LiteralPath $envFile -Value '' -NoNewline:$false
    }
    Add-Content -LiteralPath $envFile -Value "JWT_SECRET=$jwtSecret"
    $settings['JWT_SECRET'] = $jwtSecret
    Write-Host 'Generated a local JWT signing secret and saved it in .env.'
}
$requiredSettings = @('DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET')
$missingSettings = @($requiredSettings | Where-Object { -not $settings.ContainsKey($_) -or [string]::IsNullOrWhiteSpace($settings[$_]) })
if ($missingSettings.Count -gt 0) {
    Write-Error "Missing required .env setting(s): $($missingSettings -join ', ')"
    exit 1
}

$environmentNames = @(
    'DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'JWT_SECRET', 'WEB_ORIGIN',
    'COOKIE_SECURE', 'RATE_LIMIT_ENABLED', 'RATE_LIMIT_AUTH_PER_MIN',
    'RATE_LIMIT_ASSISTANT_PER_MIN', 'RATE_LIMIT_COPILOT_PER_MIN',
    'RATE_LIMIT_TRUST_PROXY', 'ASSISTANT_STORE', 'RESEARCH_CACHE_STORE',
    'ASSISTANT_ENABLED', 'GEMINI_API_KEY', 'GEMINI_MODEL'
)
$previousEnvironment = @{}
foreach ($name in $environmentNames) {
    $previousEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

$exitCode = 0
try {
    foreach ($name in $environmentNames) {
        if ($settings.ContainsKey($name)) {
            [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
        }
    }
    # Local run-api.ps1 serves plain http://localhost:8080 unless overridden in .env.
    if (-not $settings.ContainsKey('COOKIE_SECURE')) {
        [Environment]::SetEnvironmentVariable('COOKIE_SECURE', 'false', 'Process')
    }

    Push-Location $apiDirectory
    try {
        & $mavenWrapper spring-boot:run
        $exitCode = $LASTEXITCODE
    }
    finally {
        Pop-Location
    }
}
finally {
    foreach ($name in $environmentNames) {
        [Environment]::SetEnvironmentVariable($name, $previousEnvironment[$name], 'Process')
    }
}

exit $exitCode
