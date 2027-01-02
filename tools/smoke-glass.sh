#!/usr/bin/env bash
# Signed release on an empty Android 15 virtual device. No accounts or external tracks.
set -euo pipefail
cd "$(dirname "$0")/.."
source tools/emulator-jdk.sh
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
pkg=studio.flow.music
version=$(sed -nE "s/^[[:space:]]*versionName '([^']+)'.*/\1/p" app/build.gradle)
apk="downloads/Flow-$version.apk"
if [[ "${GITHUB_REF_NAME:-}" == feat/android-0181-system-media || "${GITHUB_REF_NAME:-}" == "feat/android-017-motion" || "${GITHUB_REF_NAME:-}" == feat/android-018-recordings || "${GITHUB_REF_NAME:-}" == "feat/android-0147-fixed-shuffle" || "${GITHUB_REF_NAME:-}" == "feat/android-0145-architecture" || "${GITHUB_REF_NAME:-}" == "feat/android-p0-1229-history-export" || "${GITHUB_REF_NAME:-}" == "feat/v0143-profile-preview" || "${FLOW_TEST_PREVIEW:-0}" == "1" ]]; then
    source tools/preview-version.sh
    pkg=$preview_package
    bash tools/build.sh
    apk=out/android/Flow.apk
fi
bash tools/check-apk.sh "$apk"
mkdir -p out/glass
if [[ "${GITHUB_REF_NAME:-}" == feat/android-0181-system-media ]]; then
    bash tools/rebuild-0160.sh --rc-0181
    bash tools/test-0181-gate.sh
    sha256sum out/Flow-0.18.1-unsigned.apk >out/glass/rc0181.sha256
elif [[ "${GITHUB_REF_NAME:-}" == feat/android-018-recordings ]]; then
    bash tools/rebuild-0160.sh --rc-0180
    bash tools/test-0180-gate.sh
    sha256sum out/Flow-0.18.0-unsigned.apk >out/glass/rc0180.sha256
elif [[ "${GITHUB_REF_NAME:-}" == feat/android-017-motion ]]; then
    bash tools/rebuild-0160.sh --rc-0170
    sha256sum out/Flow-0.17.0-unsigned.apk >out/glass/rc0170.sha256
elif [[ "${GITHUB_REF_NAME:-}" == feat/android-016-cover-light ]]; then
    bash tools/rebuild-0160.sh
    sha256sum out/Flow-0.16.0-unsigned.apk >out/glass/rc0160.sha256
fi
adb shell wm size 824x1784
adb shell wm density 320
adb shell input keyevent 82
# On cold boot the Google SDK setup task or launcher ANR can hold a dialog above the app.
adb shell am force-stop com.google.android.googlesdksetup || true
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb install "$apk"
mkdir -p out/verify
javac -d out/verify tools/CheckGlass.java
adb logcat -c
adb shell am start -W -n "$pkg/studio.flow.Main"
capture(){
    sleep 3
    adb exec-out screencap -p >"out/glass/$1.png"
    test -s "out/glass/$1.png"
    adb shell pidof "$pkg"
}
for attempt in {1..16}; do
    focus=$(adb shell dumpsys window | grep -E 'mCurrentFocus=|mFocusedApp=' | tr '\n' ' ' || true)
    if [[ "$focus" == *googlesdksetup* ]]; then
        adb shell am force-stop com.google.android.googlesdksetup || true
        adb shell am start -W -n "$pkg/studio.flow.Main" || true
    fi
    if [[ "$focus" == *"Application Not Responding"* ]]; then
        adb shell am force-stop com.google.android.apps.nexuslauncher || true
        adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
        adb shell input keyevent 66 || true
        adb shell am start -W -n "$pkg/studio.flow.Main" || true
    fi
    capture home
    if java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass ready; then break; fi
done
java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass ready
adb logcat -d -s FlowGlass:I >out/glass/lens.txt
grep -F "AGSL ready" out/glass/lens.txt
# Hit the overlapping safe areas for both gesture and button navigation.
# Wait until the app owns the input window as well as having rendered its artwork.
sleep 4
adb shell dumpsys window | grep 'mCurrentFocus=' | grep -F "$pkg"
drag_tab(){
    adb shell input touchscreen swipe "$1" 1640 "$2" 1640 1800 &
    local gesture=$!
    sleep 1
    adb exec-out screencap -p >"out/glass/$3.png"
    wait "$gesture"
}
drag_tab 184 504 dragging
capture library
adb shell input swipe 156 1480 156 746 520
capture player
adb shell input swipe 370 450 370 1344 520
capture closed
drag_tab 504 184 returning
capture returned
adb shell input tap 148 1480
capture tappedPlayer
adb shell input keyevent 4
capture tappedHome
adb logcat -b crash -d >out/glass/crash.txt
if grep -F "$pkg" out/glass/crash.txt; then exit 1; fi
# Exercise the same tab with a tap for a reference independent of the drag handler.
adb shell input tap 504 1640
capture tapped
# Cross-check with distinct down, move and up events and hold a frame in the middle.
adb shell 'input motionevent DOWN 504 1640; input motionevent MOVE 418 1640; input motionevent MOVE 314 1640'
capture held
adb shell 'input motionevent MOVE 188 1640; input motionevent UP 142 1640'
capture released
java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass
if [[ "${GITHUB_REF_NAME:-}" == feat/android-0181-system-media || "${GITHUB_REF_NAME:-}" == "feat/android-017-motion" || "${GITHUB_REF_NAME:-}" == feat/android-018-recordings || "${GITHUB_REF_NAME:-}" == "feat/android-0147-fixed-shuffle" || "${GITHUB_REF_NAME:-}" == "feat/android-0145-architecture" ]]; then
    adb shell dumpsys activity service "$pkg/studio.flow.Playback" | grep -F 'FlowDiagnostics v1'
fi

if [[ "$pkg" == studio.flow.music.preview0143 ]]; then
    adb shell input tap 412 1640
    capture shelf
    adb shell input tap 330 224
    capture playlists
    adb shell input tap 604 224
    capture tape
    adb shell input tap 652 113
    capture search
    adb shell input keyevent 4
    sleep 1
    adb shell input tap 746 113
    capture searchReturn
    adb shell input tap 654 1640
    capture mine
    adb shell input tap 78 107
    capture identity
    adb shell input keyevent 4
    sleep 2
    adb shell input tap 687 236
    capture tools
    adb shell input keyevent 4
    sleep 2
    adb shell input tap 556 106
    capture add
    adb shell input tap 588 1382
    capture importList
    adb shell input keyevent 4
    capture addReturn
    adb shell input keyevent 4
    sleep 2
    adb shell input tap 412 356
    capture libraryGroups
    adb shell pidof "$pkg"
    bash tools/probe-playback.sh --profile
    adb shell am start -W -n "$pkg/studio.flow.Main"
    sleep 3
    adb shell input tap 654 1640
    capture afterRestart
    adb shell input tap 78 107
    capture profileRestart
    adb logcat -b crash -d >out/glass/crash.txt
    if grep -F "$pkg" out/glass/crash.txt; then exit 1; fi
fi

if [[ "$pkg" == studio.flow.music.preview01430 || "$pkg" == studio.flow.music.preview01811 ]]; then
    if [[ "$pkg" == studio.flow.music.preview01811 ]]; then bash tools/probe-playback.sh --calendar35; bash tools/probe-playback.sh --system35; bash tools/probe-playback.sh --dock35; fi
    bash tools/probe-playback.sh --export
fi
if [[ "$pkg" == studio.flow.music.preview01811 ]]; then
    adb shell am force-stop "$pkg"
    bash tools/probe-playback.sh --profile
    bash tools/probe-playback.sh --shuffle35
    bash tools/probe-playback.sh --seek35
    bash tools/probe-playback.sh --recordings35
    bash tools/probe-playback.sh --together35
fi
bash tools/smoke-overlay.sh
