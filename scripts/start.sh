#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -n "${CODESPACE_NAME:-}" && -n "${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-}" ]]; then
  export AGRICHAIN_BASE_URL="${AGRICHAIN_BASE_URL:-https://${CODESPACE_NAME}-8080.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN}}"
fi
if [[ ! -f target/AgriChain.jar ]]; then
  bash mvnw -B -ntp verify
fi
exec java -jar target/AgriChain.jar
