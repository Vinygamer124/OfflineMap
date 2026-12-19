#!/usr/bin/env bash
# One-time helper: creates your OWN permanent keystore and prints the 4 values to put into
# GitHub -> Settings -> Secrets and variables -> Actions. Keep the .keystore file safe forever.
set -euo pipefail
OUT="${1:-offlinemap-release.keystore}"
read -rsp "Choose a keystore password (min 6 chars): " PASS; echo
keytool -genkeypair -noprompt -keystore "$OUT" -storepass "$PASS" -keypass "$PASS" \
  -alias offlinemap -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Offline Map, O=OfflineMap, C=VN"
echo
echo "Add these GitHub Actions secrets:"
echo "  OM_KEYSTORE_PASSWORD = (the password you typed)"
echo "  OM_KEY_PASSWORD      = (same password)"
echo "  OM_KEY_ALIAS         = offlinemap"
echo "  OM_KEYSTORE_BASE64   = (content below)"
echo
base64 -w0 "$OUT" 2>/dev/null || base64 "$OUT"
echo
