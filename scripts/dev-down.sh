#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../generic-api-gateway"

args=(compose --profile auth --profile app down)
if [[ "${1:-}" == "--volumes" ]]; then
  args+=(-v)
fi

docker "${args[@]}"
