#Requires -Version 5.1
<#
.SYNOPSIS
  Starts local Docker dependencies for generic-api-gateway.

.DESCRIPTION
  Profiles:
    (default)  - Redis + example downstream stub (WireMock)
    -Auth       - also start auth-service container (requires AUTH_SERVICE_IMAGE)
    -App        - also build/run the gateway container (implies -Auth)
#>
param(
    [switch]$Auth,
    [switch]$App,
    [switch]$Detach = $true
)

$ErrorActionPreference = "Stop"
$GatewayDir = Join-Path (Split-Path -Parent $PSScriptRoot) "generic-api-gateway"
Set-Location $GatewayDir

function Assert-Docker {
    docker info 1>$null 2>$null
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Docker is not running. Start Docker Desktop (or the Docker daemon), then retry."
        exit 1
    }
}

function Ensure-EnvFile {
    if (Test-Path .env) { return }
    if (-not (Test-Path .env.example)) {
        Write-Error "Missing .env.example in generic-api-gateway."
        exit 1
    }
    Copy-Item .env.example .env
    $devSecret = "01234567890123456789012345678901"
    (Get-Content .env -Raw) -replace 'replace-with-a-32-byte-minimum-secret', $devSecret | Set-Content .env -NoNewline
    Write-Host "Created .env from .env.example (dev JWT secret applied)."
}

Assert-Docker
Ensure-EnvFile

$includeAuth = $Auth -or $App
$profiles = @()
if ($includeAuth) { $profiles += "--profile"; $profiles += "auth" }
if ($App)          { $profiles += "--profile"; $profiles += "app" }

$services = @("redis", "example-service-stub")
if ($includeAuth) { $services += "auth-service" }
if ($App)         { $services += "gateway" }

$args = @("compose") + $profiles + @("up")
if ($Detach) { $args += "-d" }
$args += "--build"
$args += $services

Write-Host "Starting: docker $($args -join ' ')"
& docker @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host ""
Write-Host "Redis ready on localhost:6379"
Write-Host "Example downstream stub ready on http://localhost:8082"
if ($includeAuth) {
    Write-Host "Auth service ready on http://localhost:8081 (image: `$env:AUTH_SERVICE_IMAGE or compose default)"
}
if ($App) {
    Write-Host "API gateway ready on http://localhost:8080"
} else {
    Write-Host ""
    Write-Host "Run the gateway on the host:"
    Write-Host "  cd generic-api-gateway"
    Write-Host "  `$env:GATEWAY_JWT_SHARED_SECRET = '01234567890123456789012345678901'"
    Write-Host "  .\mvnw.cmd spring-boot:run -Dspring-boot.run.arguments=--spring.config.additional-location=optional:file:./examples/application-local.yml"
}
Write-Host ""
Write-Host "Next: .\scripts\test.ps1"
