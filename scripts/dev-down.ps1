#Requires -Version 5.1
param(
    [switch]$Volumes
)

$ErrorActionPreference = "Stop"
$GatewayDir = Join-Path (Split-Path -Parent $PSScriptRoot) "generic-api-gateway"
Set-Location $GatewayDir

docker info 1>$null 2>$null
if ($LASTEXITCODE -ne 0) {
    Write-Error "Docker is not running."
    exit 1
}

$args = @("compose", "--profile", "auth", "--profile", "app", "down")
if ($Volumes) { $args += "-v" }

& docker @args
exit $LASTEXITCODE
