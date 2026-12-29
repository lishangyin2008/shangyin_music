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
adb install downloads/Flow-0.8.0.apk
launch
before=$(identity)
test -n "$before"
capture initial
adb shell input tap 282 733
sleep 2
capture baseline
for prev in 0.8.2 0.8.3 0.9.0 0.9.2 0.9.6 0.9.6.1 0.9.7 0.9.8 0.12.0; do
    adb shell am force-stop "$pkg"
    adb install -r "downloads/Flow-$prev.apk"
    test "$before" = "$(identity)"
    launch
    capture "v${prev//./}"
done
adb shell am force-stop "$pkg"
adb install -r "downloads/Flow-$version.apk"
test "$before" = "$(identity)"
adb shell dumpsys package "$pkg" | grep -F "versionName=$version"
launch
sleep 3
capture upgraded
# Compose UI checks (412x892 @ 160dpi, 1dp=1px)
adb shell input tap 206 240
sleep 3
capture player
adb shell dumpsys media_session >out/api28/session.txt
grep -F "$pkg" out/api28/session.txt
awk -v pkg="$pkg" '/package=/{ours = index($0, "package=" pkg) != 0}
    ours && /state=PlaybackState .*state=3,/ {print; playing=1}
    END {exit !playing}' out/api28/session.txt
adb shell input tap 206 53
sleep 2
capture turntable
adb shell input tap 275 53
sleep 2
capture lyrics
adb shell input keyevent 4
sleep 2
adb shell input tap 206 803
sleep 2
capture shelf
adb shell input tap 338 803
sleep 2
capture library
adb shell input tap 327 53
sleep 2
capture search
adb shell input keyevent 4
sleep 1
adb shell input tap 373 53
sleep 2
capture settings
adb shell pidof "$pkg"
adb logcat -b crash -d >out/api28/crash.txt
if grep -F "$pkg" out/api28/crash.txt; then exit 1; fi
echo "PASS API 28 10-step upgrade, stable package identity, playback session and Compose UI smoke"
