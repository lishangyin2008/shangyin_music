#!/usr/bin/env bash
# Local production builds never generate or substitute a debug signing key.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${FLOW_KEYSTORE:?Set FLOW_KEYSTORE to the private .p12 path}"
: "${FLOW_PASSWORD_FILE:?Set FLOW_PASSWORD_FILE to a private file with password on first line}"
test -f "$FLOW_KEYSTORE" && test -s "$FLOW_PASSWORD_FILE"
export FLOW_DEBUG_KEY="$FLOW_KEYSTORE" FLOW_KEY_ALIAS=shangyin
export FLOW_STORE_PASS="$(head -n1 "$FLOW_PASSWORD_FILE" | tr -d '\r')"
export FLOW_KEY_PASS="$FLOW_STORE_PASS"
fingerprint=$(keytool -exportcert -keystore "$FLOW_KEYSTORE" -storepass:env FLOW_STORE_PASS -alias shangyin | sha256sum | cut -d' ' -f1)
[[ "$fingerprint" == "$(cat tools/release-cert.sha256)" ]] || { echo 'Wrong certificate' >&2; exit 1; }
bash tools/build.sh
bash tools/check-apk.sh
python3 tools/readme_apk.py --update
