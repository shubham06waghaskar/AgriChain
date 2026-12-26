#!/usr/bin/env bash
set -euo pipefail
cd /app
if [[ "${RENDER:-}" == true || -n "${RENDER_EXTERNAL_URL:-}" || "${AGRICHAIN_COMPACT_FABRIC:-}" == true ]]; then
    # Only the Spring web port is public. All Fabric and admin ports stay on loopback.
    export PORT="${PORT:-8080}" AGRI_LAB=/app/data/fabric FABRIC_DIST=/opt/fabric
    export AGRICHAIN_BASE_URL="${AGRICHAIN_BASE_URL:-${RENDER_EXTERNAL_URL:-http://localhost:$PORT}}"
    if [[ "${RENDER:-}" == true || -n "${RENDER_EXTERNAL_URL:-}" ]]; then
        export AGRICHAIN_TEMPORARY_DEMO=true
    fi
    exec python3 -u fabric/network.py --compact --public-web
fi
exec java -jar target/AgriChain.jar
