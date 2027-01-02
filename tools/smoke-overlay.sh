#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
api=$(adb shell getprop ro.build.version.sdk | tr -d "\r")
[[ "$api" == 35 || "$api" == 28 ]]
mkdir -p out/glass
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
cat > "$src/WideProbe.java" <<'JAVA'
package studio.flow;
public final class WideProbe extends android.app.Activity {
    public void onCreate(android.os.Bundle b){
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff16213a));
    }
}
JAVA
sed -i '/<activity android:name="studio.flow.Main"/i\        <activity android:name="studio.flow.WideProbe" android:exported="true" android:screenOrientation="landscape"/>' "$tmp/app/src/main/AndroidManifest.xml"
if [[ "$api" == 28 ]]; then sed -i '/<uses-sdk/a\    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE"/>' "$tmp/app/src/main/AndroidManifest.xml"; fi
bash "$tmp/tools/build.sh"
adb install -r "$tmp/out/android/Flow.apk"
if [[ "$api" == 28 ]]; then adb shell pm grant "$preview_package" android.permission.WRITE_EXTERNAL_STORAGE; fi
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
adb shell am start -W -n "$preview_package/studio.flow.WideProbe"
wait_for landscape
adb exec-out screencap -p >out/glass/overlay-wide.png
python3 - <<'PYTHON'
import struct
for name,wide in [("overlay",False),("overlay-wide",True)]:
    w,h=struct.unpack(">II",open("out/glass/"+name+".png","rb").read(24)[16:])
    assert (w>h)==wide,(name,w,h)
    print("PASS",name,w,h)
PYTHON
adb shell appops set "$preview_package" SYSTEM_ALERT_WINDOW deny
wait_for revoked
adb shell appops set "$preview_package" SYSTEM_ALERT_WINDOW allow
wait_for exit
