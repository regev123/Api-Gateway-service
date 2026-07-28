#Requires -Version 5.1
$ErrorActionPreference = "Stop"
$GatewayDir = Join-Path (Split-Path -Parent $PSScriptRoot) "generic-api-gateway"
Set-Location $GatewayDir

$env:GATEWAY_JWT_SHARED_SECRET = "01234567890123456789012345678901"
& .\mvnw.cmd -B clean verify
exit $LASTEXITCODE
