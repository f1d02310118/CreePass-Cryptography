#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/creepass-crypto-self-check"
rm -rf "$WORK"
mkdir -p "$WORK"
kotlinc \
  "$ROOT/app/src/main/java/com/razyntha/creepass/core/crypto/CryptoEngine.kt" \
  "$ROOT/app/src/main/java/com/razyntha/creepass/core/crypto/PasswordGenerator.kt" \
  "$ROOT/tools/CryptoSelfCheck.kt" \
  -include-runtime -d "$WORK/selfcheck.jar"
java -jar "$WORK/selfcheck.jar"
