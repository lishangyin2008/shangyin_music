#!/usr/bin/env bash
# Rejection checks only. No installation, signing or real account access.
set -euo pipefail
cd "$(dirname "$0")/.."
verify=(python3 tools/verify-0146.py --candidate downloads/Flow-0.14.6.apk --successor downloads/Flow-0.14.7.apk --release-0160 downloads/Flow-0.16.0.apk --release-0170 downloads/Flow-0.17.0.apk)
unsigned=out/Flow-0.18.0-unsigned.apk
reject(){
    local output
    if output=$("${verify[@]}" --release-0180 "$1" --against "$unsigned" 2>&1); then
        echo "Unexpected acceptance of $1" >&2
        exit 1
    fi
    grep -Fxq "$2" <<<"$output" || { echo "$output" >&2; exit 1; }
}
reject downloads/Flow-0.17.0.apk "Expected studio.flow.music 0.18.0 / 39"
reject out/android/Flow.apk "Expected studio.flow.music 0.18.0 / 39"
reject "$unsigned" "Invalid or unsigned 0.18.0 APK"
reject out/missing-0180.apk "Missing signed APK"
echo "PASS 0.18.0 rejected previous, isolated preview, unsigned and missing candidate before install"
