#!/usr/bin/env bash
# Signed build on an empty Android 15 virtual device. No accounts or external tracks.
set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
pkg=studio.flow.music
version=$(sed -nE "s/^[[:space:]]*versionName '([^']+)'.*/\1/p" app/build.gradle)
mkdir -p out/glass
adb shell wm size 412x892
adb shell wm density 160
adb shell input keyevent 82
# On cold boot the Google SDK setup task can still hold an ANR dialog above the launcher.
adb shell am force-stop com.google.android.googlesdksetup
adb install "downloads/Flow-$version.apk"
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
for attempt in {1..12}; do
    focus=$(adb shell dumpsys window windows | grep -m1 'mCurrentFocus=' || true)
    if [[ "$focus" == *googlesdksetup* ]]; then
        adb shell am force-stop com.google.android.googlesdksetup
        adb shell am start -W -n "$pkg/studio.flow.Main"
    fi
    capture home
    if java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass ready; then break; fi
done
java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass ready
adb logcat -d -s FlowGlass:I >out/glass/lens.txt
grep -F "AGSL ready" out/glass/lens.txt
# Hit the overlapping safe areas for both gesture and button navigation.
adb shell input swipe 66 809 252 809 650
capture library
adb shell input swipe 90 747 105 322 670
capture player
adb shell input swipe 185 225 178 672 530
capture closed
adb shell input swipe 252 809 68 809 630
capture returned
adb logcat -b crash -d >out/glass/crash.txt
if grep -F "$pkg" out/glass/crash.txt; then exit 1; fi
java -Djava.awt.headless=true -cp out/verify CheckGlass out/glass
