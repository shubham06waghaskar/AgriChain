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
case "$(uname -m)" in
  x86_64) arch=amd64; sha=a02488a6c08992f841f0b100c3654fb71f234a9daff67a3bb476fa3b6d59221c ;;
  aarch64) arch=arm64; sha=56d56e1942346b49dd8f84e70bf62dbeb43403e5a5d90e9026069686d366ca4d ;;
  *) echo "Supported CPUs: x86_64 and aarch64"; exit 1 ;;
esac
export AGRI_LAB="${AGRI_LAB:-$PWD/.fabric}"
export FABRIC_DIST="${FABRIC_DIST:-$AGRI_LAB/dist}"
mkdir -p "$AGRI_LAB"
if [[ ! -x "$FABRIC_DIST/bin/peer" ]]; then
  archive="$AGRI_LAB/fabric-2.5.17-$arch.tar.gz"
  curl --fail --location --retry 3 --output "$archive" \
    "https://github.com/hyperledger/fabric/releases/download/v2.5.17/hyperledger-fabric-linux-$arch-2.5.17.tar.gz"
  echo "$sha  $archive" | sha256sum -c -
  mkdir -p "$FABRIC_DIST"
  tar -xzf "$archive" -C "$FABRIC_DIST"
fi
if [[ -n "${CODESPACE_NAME:-}" && -n "${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-}" ]]; then
  export AGRICHAIN_BASE_URL="${AGRICHAIN_BASE_URL:-https://$CODESPACE_NAME-${PORT:-8080}.$GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN}"
fi
# Keep the two builds separate. Only the web service is forwarded to the user.
bash mvnw -B -ntp -f fabric/chaincode/pom.xml clean verify
bash mvnw -B -ntp clean verify
exec python3 -u fabric/network.py "$@"
