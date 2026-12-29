#!/usr/bin/env bash
# Test a preview or signed release on an empty Android 15 virtual device. No accounts or external tracks.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
pkg=studio.flow.music
version=$(sed -nE "s/^[[:space:]]*versionName '([^']+)'.*/\1/p" app/build.gradle)
apk="downloads/Flow-$version.apk"
if [[ "${GITHUB_REF_NAME:-}" == feat/v131-quiet-ui || "${FLOW_UI_PREVIEW:-}" == 1 ]]; then
    # The emulator image defaults to Java 25. Use the same JDK as the Android build.
    export JAVA_HOME="${JAVA_HOME_21_X64:-${JAVA_HOME_17_X64:-${JAVA_HOME:-}}}"
    export PATH="$JAVA_HOME/bin:$PATH"
    ./gradlew :app:assembleDebug --no-daemon
    apk=app/build/outputs/apk/debug/app-debug.apk
    pkg=studio.flow.music.preview131
else
    bash tools/check-apk.sh "$apk"
fi
mkdir -p out/glass
adb shell wm size 824x1784
adb shell wm density 320
adb shell input keyevent 82
adb shell am force-stop com.google.android.googlesdksetup || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb install "$apk"
adb logcat -c
adb shell am start -W -n "$pkg/studio.flow.Main"
capture(){
    sleep 3
    adb exec-out screencap -p >"out/glass/$1.png"
    test -s "out/glass/$1.png"
    adb shell pidof "$pkg"
}
focused=0
for attempt in {1..25}; do
    focus=$(adb shell dumpsys window | grep -E 'mCurrentFocus=|mFocusedApp=' | tr '\n' ' ' || true)
    echo "attempt=$attempt focus=$focus" | tee -a out/glass/focus.txt
    if [[ "$focus" == *"$pkg"* && "$focus" != *googlesdksetup* && "$focus" != *"Application Not Responding"* ]]; then
        focused=1
        break
    fi
    if [[ "$focus" == *googlesdksetup* ]]; then
        adb shell am force-stop com.google.android.googlesdksetup || true
    fi
    if [[ "$focus" == *"Application Not Responding"* ]]; then
        adb shell am force-stop com.google.android.apps.nexuslauncher || true
        adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
        adb shell input keyevent 66 || true
    fi
    adb shell input keyevent 82 || true
    adb shell am start -W -n "$pkg/studio.flow.Main" >/dev/null || true
    sleep 2
done
adb shell dumpsys window | grep -E 'mCurrentFocus=|mFocusedApp=' | tee -a out/glass/focus.txt
adb shell pidof "$pkg"
test "$focused" = 1
sleep 3
if [[ "$pkg" == studio.flow.music.preview131 ]]; then
    python3 tools/smoke-ui.py
else
capture home
# Compose 3-tab dock @ 824x1784 (320dpi, 1dp=2px): 首页 / 专辑架 / 资料库
adb shell input tap 412 1640
capture shelf
adb shell input tap 676 1640
capture library
adb shell input tap 148 1640
capture homeBack
adb shell input tap 320 1480
capture player
adb shell input tap 412 145
capture turntable
adb shell input tap 550 145
capture lyrics
adb shell input keyevent 4
capture closed
adb shell input tap 654 145
capture search
adb shell input keyevent 4
sleep 1
adb shell input tap 746 145
capture settings
fi
adb shell pidof "$pkg"
adb logcat -b crash -d >out/glass/crash.txt
if grep -F "$pkg" out/glass/crash.txt; then exit 1; fi
echo "PASS Android 15 Compose hardware UI smoke"
