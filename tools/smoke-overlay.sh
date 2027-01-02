#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
source tools/preview-version.sh
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/tools"
cp -r app "$tmp/"
cp tools/{preview-version,build}.sh "$tmp/tools/"
src="$tmp/app/src/main/java/studio/flow"
cp tools/OverlayProbe.java.in "$src/OverlayProbe.java"
sed -i '/ui=new Studio(lib);ui.sound=media.rack.profile;/a\            main.postDelayed(()->OverlayProbe.run(Main.this),2500);' "$src/Main.java"
python3 - "$tmp/app/src/main/assets" <<'PY'
import wave,math,struct,sys
for i in range(2):
    with wave.open(f"{sys.argv[1]}/probe{i}.wav","wb") as w:
        w.setparams((1,2,16000,0,"NONE",""))
        w.writeframes(b"".join(struct.pack("<h",int(1200*math.sin(t*math.tau*(300+i*100)/16000))) for t in range(480000)))
PY
bash "$tmp/tools/build.sh"
adb install -r "$tmp/out/android/Flow.apk"
adb shell appops set "$preview_package" SYSTEM_ALERT_WINDOW allow
adb logcat -c
log=out/glass/overlay.log
wait_for(){
    for n in {1..40}; do
        adb logcat -d -s FlowProbe:I AndroidRuntime:E >"$log"
        if grep -q "PASS $1" "$log"; then cat "$log"; return; fi
        if grep -q 'FATAL EXCEPTION' "$log"; then break; fi
        sleep 1
    done
    cat "$log";exit 1
}
adb shell am start -W -n "$preview_package/studio.flow.Main"
wait_for committed
adb shell am force-stop "$preview_package"
adb shell am start -W -n "$preview_package/studio.flow.Main"
wait_for changed
adb shell input keyevent HOME
sleep 1
adb exec-out screencap -p >out/glass/overlay.png
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 2
adb exec-out screencap -p >out/glass/overlay-wide.png
adb shell settings put system user_rotation 0
adb shell appops set "$preview_package" SYSTEM_ALERT_WINDOW deny
wait_for revoked
