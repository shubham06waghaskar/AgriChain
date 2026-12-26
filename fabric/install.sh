#!/usr/bin/env bash
# Install the same pinned release in the Linux lab and the container build.
set -euo pipefail
umask 022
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
