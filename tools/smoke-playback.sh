#!/usr/bin/env bash
# Test only on a disposable emulator with the four in-app demo tracks.
set -euo pipefail
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
source tools/preview-version.sh
adb shell wm size 412x892
adb shell wm density 160
adb shell input keyevent 82
adb logcat -c
adb install downloads/Flow-0.9.7.apk
adb install out/android/Flow.apk
python3 tools/playback-bench.py --baseline studio.flow.music --candidate "$preview_package" \
    --starts "${FLOW_BENCH_STARTS:-30}" --runs 30 --out out/playback/metrics.json
adb logcat -b crash -d >out/playback/crash.txt
if grep -F studio.flow.music out/playback/crash.txt; then exit 1; fi
