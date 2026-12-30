#!/usr/bin/env bash
# Only run against a disposable API 28 CI emulator.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 28
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
pkg=studio.flow.music
version=$(sed -nE "s/^[[:space:]]*versionName '([^']+)'.*/\1/p" app/build.gradle)
mkdir -p out/api28
adb shell wm size 412x892
adb shell wm density 160
adb shell input keyevent 82
adb logcat -c
launch(){
    adb shell am start -W -n "$pkg/studio.flow.Main"
    sleep 3
    adb shell pidof "$pkg"
}
capture(){
    adb exec-out screencap -p >"out/api28/$1.png"
    test -s "out/api28/$1.png"
}
identity(){
    adb shell dumpsys package "$pkg" | grep -E 'firstInstallTime=|userId=' | tr -d '\r'
}
# An unsigned artifact proves the build only. It is never installed or used for an upgrade.
if [[ "${GITHUB_REF_NAME:-}" == "feat/android-0146-rc" ]]; then
    python3 tools/prepare-0146.py --unsigned
fi
# Exercise this branch in its own sandbox before the historical release checks.
if [[ "${GITHUB_REF_NAME:-}" == "feat/android-0146-rc" || "${GITHUB_REF_NAME:-}" == "feat/android-0145-architecture" || "${GITHUB_REF_NAME:-}" == "feat/android-p0-1229-history-export" ]]; then
    source tools/preview-version.sh
    bash tools/build.sh
    bash tools/check-apk.sh
    adb install out/android/Flow.apk
    bash tools/probe-playback.sh
    if [[ "$preview_package" == studio.flow.music.preview0146 ]]; then bash tools/probe-playback.sh --dock28; fi
    adb shell am force-stop "$preview_package"
fi
adb install downloads/Flow-0.8.0.apk
launch
before=$(identity)
test -n "$before"
# Toggle the first demo's favorite on the old build, then restart after update.
capture initial
adb shell input tap 282 733
sleep 3
capture baseline
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.8.2.apk
test "$before" = "$(identity)"
launch
capture prior
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.8.3.apk
test "$before" = "$(identity)"
launch
capture previous
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.0.apk
test "$before" = "$(identity)"
launch
capture v090
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.2.apk
test "$before" = "$(identity)"
launch
capture v092
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.6.apk
test "$before" = "$(identity)"
launch
capture v096
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.6.1.apk
test "$before" = "$(identity)"
launch
capture v0961
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.7.apk
test "$before" = "$(identity)"
launch
capture v097
adb shell am force-stop "$pkg"
adb install -r downloads/Flow-0.9.8.apk
test "$before" = "$(identity)"
launch
capture v098
adb shell am force-stop "$pkg"
for prior in 0.12.0 0.13.0 0.13.1 0.14.3; do
  adb install -r "downloads/Flow-$prior.apk"
  test "$before" = "$(identity)"
  launch
  adb shell am force-stop "$pkg"
done
adb install -r "downloads/Flow-$version.apk"
test "$before" = "$(identity)"
adb shell dumpsys package "$pkg" | grep -F "versionName=$version"
launch
capture upgraded
java -Djava.awt.headless=true tools/CheckFavorite.java out/api28
adb shell input tap 180 245
sleep 3
capture player
adb shell dumpsys media_session >out/api28/session.txt
grep -F "$pkg" out/api28/session.txt
awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
    ours && /state=PlaybackState .*state=3,/ {print; playing=1}
    END {exit !playing}' out/api28/session.txt
adb shell input tap 373 52
sleep 3
capture menu
# Save the demo album, pull out its sleeve, then play its second track.
adb shell input tap 202 737
sleep 3
capture records
adb shell input tap 194 270
sleep 3
capture sleeve
adb shell input tap 122 647
sleep 3
capture second
adb shell dumpsys media_session >out/api28/second.txt
grep -F '红色时差' out/api28/second.txt
awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
    ours && /state=PlaybackState .*state=3,/ {playing=1}
    END {exit !playing}' out/api28/second.txt
echo "PASS album second track playing"
adb shell input keyevent 4
sleep 3
adb shell input tap 374 54
sleep 3
capture settings
adb shell input tap 155 241
sleep 2
capture motionEditor
adb shell input keyevent 4
sleep 1
adb shell input keyevent 4
sleep 1
adb shell input tap 252 805
sleep 2
adb shell input tap 206 112
sleep 2
adb shell input tap 301 175
sleep 3
capture calendar
adb shell pidof "$pkg"
adb logcat -b crash -d >out/api28/crash.txt
if grep -F "$pkg" out/api28/crash.txt; then exit 1; fi
echo "PASS API 28 upgrade, stable package identity, playback session and UI smoke"
# A preview is isolated from the release. Exercise its decoder and new rack too.
if [[ "${FLOW_TEST_PREVIEW:-0}" == "1" ]]; then
    adb shell am force-stop "$pkg"
    source tools/preview-version.sh
    pkg=$preview_package
    bash tools/build.sh
    bash tools/check-apk.sh
    adb install out/android/Flow.apk
    launch
    adb shell input tap 180 245
    sleep 3
    capture previewPlaying
    adb shell input tap 373 52
    sleep 3
    capture previewMenu
    adb shell input tap 202 737
    sleep 3
    capture previewRack
    adb shell input tap 194 270
    sleep 3
    capture previewDisc
    adb shell input tap 122 647
    sleep 3
    capture previewSecond
    adb shell dumpsys media_session >out/api28/previewSession.txt
    awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
        ours && /state=PlaybackState .*state=3,/ {playing=1}
        ours && /红色时差/ {second=1}
        END {exit !(playing && second)}' out/api28/previewSession.txt
    adb shell pidof "$pkg"
    echo "PASS preview playback, record sleeve and second track"
fi
