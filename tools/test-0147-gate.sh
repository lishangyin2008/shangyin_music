#!/usr/bin/env bash
# Host-only checks using the real release, unsigned candidate and isolated test package.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 tools/verify-0146.py
expect_rejection() {
    local apk=$1 expected=$2 message
    if message=$(python3 tools/verify-0146.py --candidate downloads/Flow-0.14.6.apk --successor "$apk" 2>&1); then
        echo "Unexpected acceptance of $apk" >&2
        exit 1
    fi
    grep -Fxq "$expected" <<<"$message" || { echo "$message" >&2; exit 1; }
}
wrong="Expected studio.flow.music 0.14.7 / 36"
expect_rejection downloads/Flow-0.14.6.apk "$wrong"
expect_rejection out/android/Flow.apk "$wrong"
expect_rejection out/Flow-0.14.7-unsigned.apk "Invalid or unsigned 0.14.7 APK"
expect_rejection "" "Missing signed APK"
echo "PASS rejected previous release, preview, unsigned and missing APK before installation"
