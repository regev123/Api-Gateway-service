#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../generic-api-gateway"

export GATEWAY_JWT_SHARED_SECRET=01234567890123456789012345678901
./mvnw -B clean verify
