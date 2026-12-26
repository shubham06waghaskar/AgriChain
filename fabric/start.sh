#!/usr/bin/env bash
# Local, one-host Fabric lab for Linux x86_64/aarch64 (Codespaces or WSL2).
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [[ $(uname -s) != Linux ]]; then
  echo "Open the project in GitHub Codespaces or Linux (WSL2). No Docker daemon needed." >&2
  exit 1
fi
for tool in java javac python3 curl sha256sum tar; do
  command -v "$tool" >/dev/null || { echo "Install $tool (Java 17 JDK for java and javac)"; exit 1; }
done
export AGRI_LAB="${AGRI_LAB:-$PWD/.fabric}"
export FABRIC_DIST="${FABRIC_DIST:-$AGRI_LAB/dist}"
bash fabric/install.sh
if [[ -n "${CODESPACE_NAME:-}" && -n "${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-}" ]]; then
  export AGRICHAIN_BASE_URL="${AGRICHAIN_BASE_URL:-https://$CODESPACE_NAME-${PORT:-8080}.$GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN}"
fi
# Keep the two builds separate. Only the web service is forwarded to the user.
bash mvnw -B -ntp -f fabric/chaincode/pom.xml clean verify
bash mvnw -B -ntp clean verify
exec python3 -u fabric/network.py "$@"
