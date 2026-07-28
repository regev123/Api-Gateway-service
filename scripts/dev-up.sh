#!/usr/bin/env bash
# Starts local Docker dependencies for generic-api-gateway.
# Usage:
#   ./scripts/dev-up.sh              # Redis + WireMock stub
#   ./scripts/dev-up.sh --auth       # also auth-service
#   ./scripts/dev-up.sh --app        # full stack (gateway + auth + deps)
set -euo pipefail
cd "$(dirname "$0")/../generic-api-gateway"

if ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Start Docker Desktop (or the Docker daemon), then retry." >&2
  exit 1
fi

if [[ ! -f .env ]]; then
  if [[ ! -f .env.example ]]; then
    echo "Missing .env.example in generic-api-gateway." >&2
    exit 1
  fi
  cp .env.example .env
  sed -i.bak 's/replace-with-a-32-byte-minimum-secret/01234567890123456789012345678901/' .env
  rm -f .env.bak
  echo "Created .env from .env.example (dev JWT secret applied)."
fi

INCLUDE_AUTH=false
INCLUDE_APP=false
for arg in "$@"; do
  case "$arg" in
    --auth) INCLUDE_AUTH=true ;;
    --app)  INCLUDE_AUTH=true; INCLUDE_APP=true ;;
    *) echo "Unknown option: $arg" >&2; exit 1 ;;
  esac
done

PROFILES=()
SERVICES=(redis example-service-stub)
if [[ "$INCLUDE_AUTH" == true ]]; then
  PROFILES+=(--profile auth)
  SERVICES+=(auth-service)
fi
if [[ "$INCLUDE_APP" == true ]]; then
  PROFILES+=(--profile app)
  SERVICES+=(gateway)
fi

echo "Starting: docker compose ${PROFILES[*]} up -d --build ${SERVICES[*]}"
docker compose "${PROFILES[@]}" up -d --build "${SERVICES[@]}"

echo
echo "Redis ready on localhost:6379"
echo "Example downstream stub ready on http://localhost:8082"
if [[ "$INCLUDE_AUTH" == true ]]; then
  echo "Auth service ready on http://localhost:8081"
fi
if [[ "$INCLUDE_APP" == true ]]; then
  echo "API gateway ready on http://localhost:8080"
else
  echo
  echo "Run the gateway on the host:"
  echo "  cd generic-api-gateway"
  echo "  export GATEWAY_JWT_SHARED_SECRET=01234567890123456789012345678901"
  echo "  ./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.config.additional-location=optional:file:./examples/application-local.yml"
fi
echo
echo "Next: ./scripts/test.sh"
