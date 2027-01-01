#!/usr/bin/env bash
# Run after installing the independent preview on a disposable API 28 or 35 emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
source tools/preview-version.sh
[[ "$preview_package" =~ ^studio\.flow\.music\.preview[0-9]+$ ]]
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK required}}"
bt="$sdk/build-tools/35.0.0"
plat="$sdk/platforms/android-35/android.jar"
ks="${FLOW_DEBUG_KEY:-$HOME/.android/flow-debug.jks}"
test "${FLOW_KEY_ALIAS:-androiddebugkey}" = androiddebugkey
test -f "$ks"
export STORE_PASS="${FLOW_STORE_PASS:-android}" KEY_PASS="${FLOW_KEY_PASS:-android}"
testClass=PlaybackProbe
sdkLevel=28
output=out/api28
if [[ "${1:-}" == --calendar28 || "${1:-}" == --calendar35 ]]; then
  testClass=CalendarProbe
  if [[ "$1" == --calendar35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --system28 || "${1:-}" == --system35 ]]; then
  if [[ "$1" == --system35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --recordings28 || "${1:-}" == --recordings35 ]]; then
  testClass=RecordingProbe
  if [[ "$1" == --recordings35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --seek28 || "${1:-}" == --seek35 ]]; then
  testClass=CachedSeekProbe
  if [[ "$1" == --seek35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --dock28 || "${1:-}" == --dock35 ]]; then
  testClass=DockProbe
  if [[ "$1" == --dock35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --together28 || "${1:-}" == --together35 ]]; then
  testClass=TogetherProbe
  if [[ "$1" == --together35 ]]; then sdkLevel=35; output=out/glass; fi
elif [[ "${1:-}" == --shuffle35 ]]; then
  sdkLevel=35
  output=out/glass
elif [[ "${1:-}" == --export ]]; then
  testClass=ExportProbe
  sdkLevel=35
  output=out/glass
elif [[ "${1:-}" == --profile ]]; then
  testClass=ProfileProbe
  sdkLevel=35
  output=out/glass
fi
mkdir -p "$output"
tmp=$(mktemp -d "$PWD/out/probe.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
probe="$preview_package.probe"
provider=""
if [[ "$testClass" == TogetherProbe || "$testClass" == RecordingProbe ]]; then
  [[ "$preview_package" == studio.flow.music.preview01811 ]]
  provider='<provider android:name="studio.flow.probe.TogetherProbe$Tones" android:authorities="studio.flow.music.preview01811.probe.tones" android:exported="true" />'
fi
cat > "$tmp/AndroidManifest.xml" <<MANIFEST
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$probe">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="35" />
  <application android:label="ShangyinMusic Playback Probe">$provider</application>
  <instrumentation android:name="studio.flow.probe.$testClass" android:targetPackage="$preview_package" />
</manifest>
MANIFEST
"$bt/aapt2" link -o "$tmp/app.apk" -I "$plat" --manifest "$tmp/AndroidManifest.xml"
extra=()
if [[ "$testClass" == RecordingProbe ]]; then extra=(tests/android/TogetherProbe.java); fi
if [[ "$testClass" == DockProbe ]]; then extra=(tools/CoverFixtures.java); fi
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$plat" -classpath "$bt/core-lambda-stubs.jar" -d "$tmp/classes" "tests/android/$testClass.java" "${extra[@]}"
"$bt/d8" --min-api 28 --lib "$plat" --output "$tmp/dex" "$tmp"/classes/studio/flow/probe/*.class
(cd "$tmp/dex" && zip -q -0 "$tmp/app.apk" classes*.dex)
"$bt/zipalign" -f 4 "$tmp/app.apk" "$tmp/aligned.apk"
"$bt/apksigner" sign --ks "$ks" --ks-key-alias androiddebugkey --ks-pass env:STORE_PASS \
  --key-pass env:KEY_PASS --out "$tmp/test.apk" "$tmp/aligned.apk"
"$bt/apksigner" verify "$tmp/test.apk"
if [[ "${1:-}" == --build-only || "${2:-}" == --build-only ]]; then echo 'PASS probe APK build and signature'; exit 0; fi
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = "$sdkLevel"
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
adb shell pm path "$preview_package" | grep -F 'package:'
adb install -r "$tmp/test.apk"
run_probe(){
    timeout 150s adb shell am instrument -w -r -e phase "$1" "$probe/studio.flow.probe.$testClass" | tee "$output/$2.txt" | sed '/^INSTRUMENTATION_RESULT: png_/d'
    grep -F 'INSTRUMENTATION_RESULT: probe=FLOW_PROBE_PASS' "$output/$2.txt"
    grep -F 'INSTRUMENTATION_CODE: -1' "$output/$2.txt"
}
if [[ "$testClass" == CalendarProbe ]]; then
    [[ "$preview_package" == studio.flow.music.preview01811 ]]
    adb shell input keyevent 82
    adb shell am force-stop "$preview_package"
    (
        trap 'adb shell appwidget revokebind --package "$preview_package" --user 0' EXIT
        adb shell appwidget grantbind --package "$preview_package" --user 0
        run_probe empty calendar-empty
        run_probe restore calendar-restore
    )
    for frame in empty restored night day statistics; do
        adb pull "/data/local/tmp/calendar-$frame.png" "$output/calendar-$frame.png"
        test -s "$output/calendar-$frame.png"
    done
    adb shell am force-stop "$preview_package"
elif [[ "${1:-}" == --system28 || "${1:-}" == --system35 ]]; then
    adb shell input keyevent 82
    adb shell am force-stop "$preview_package"
    run_probe system system-media
    for frame in playing paused wake next; do
        adb pull "/data/local/tmp/system-$frame.png" "$output/system-$frame.png"
        test -s "$output/system-$frame.png"
    done
    adb shell am force-stop "$preview_package"
elif [[ "$testClass" == RecordingProbe ]]; then
    adb shell input keyevent 82
    adb shell am force-stop "$preview_package"
    run_probe seed recordings
    adb shell am force-stop "$preview_package"
    run_probe restore recordings-restart
    adb shell am force-stop "$preview_package"
    run_probe smart smart-mixes
    adb shell am force-stop "$preview_package"
    run_probe check smart-check
    adb shell am force-stop "$preview_package"
    run_probe cleared smart-cleared
    for frame in empty list sources restart folders virtual options blend frequent privacy away; do
        adb pull "/data/local/tmp/recordings-$frame.png" "$output/recordings-$frame.png"
        test -s "$output/recordings-$frame.png"
    done
    adb shell am force-stop "$preview_package"
elif [[ "$testClass" == CachedSeekProbe ]]; then
    adb shell am force-stop "$preview_package"
    run_probe seek cached-seek
    adb shell am force-stop "$preview_package"
elif [[ "$testClass" == DockProbe ]]; then
    adb shell am force-stop "$preview_package"
    # Disposable emulator only, restore the caller's animator scale even on failure.
    (
        old=$(adb shell settings get global animator_duration_scale | tr -d '\r')
        restore(){
            if [[ "$old" == null ]]; then adb shell settings delete global animator_duration_scale
            else adb shell settings put global animator_duration_scale "$old"; fi
        }
        trap restore EXIT
        adb shell settings put global animator_duration_scale 1
        run_probe launch launch
        for frame in icon t60 t150 t230 t288 t345 t460; do
            sed -n "s/^INSTRUMENTATION_RESULT: png_${frame}=//p" "$output/launch.txt" | tr -d '\r' | base64 -d >"$output/$frame.png"
            test -s "$output/$frame.png"
        done
        sed -i '/^INSTRUMENTATION_RESULT: png_/d' "$output/launch.txt"
        adb pull /data/local/tmp/light-landscape.png "$output/light-landscape.png"
        adb shell am force-stop "$preview_package"
        run_probe reduced reduced
        adb shell am force-stop "$preview_package"
    )
    run_probe dock dock
    adb shell am force-stop "$preview_package"
    run_probe light cover-light
    for name in home player lyrics cover1 cover2 cover3 patches missing; do
        adb pull "/data/local/tmp/light-$name.png" "$output/light-$name.png"
        test -s "$output/light-$name.png"
    done
    adb shell am force-stop "$preview_package"
elif [[ "$testClass" == TogetherProbe ]]; then
    adb shell am force-stop "$preview_package"
    run_probe together together
    adb shell input keyevent 82
    adb shell am force-stop "$preview_package"
elif [[ "$testClass" == ExportProbe ]]; then
    adb shell mkdir -p /sdcard/Music/P0Output
    run_probe export local-export
elif [[ "$testClass" == ProfileProbe ]]; then
    run_probe write profile-write
    adb shell am force-stop "$preview_package"
    run_probe read profile-read
    if [[ "$preview_package" == studio.flow.music.preview01811 ]]; then
        adb shell am force-stop "$preview_package"
        run_probe shelf shelf-locator
        adb shell am force-stop "$preview_package"
        run_probe navigation semantic-navigation
        adb shell am force-stop "$preview_package"
        run_probe search global-search
        adb shell am force-stop "$preview_package"
        run_probe motion player-motion
        adb shell am force-stop "$preview_package"
        run_probe mix playlist-merge
    fi
else
    if [[ "${1:-}" == --shuffle35 ]]; then
        adb shell am force-stop "$preview_package"
        run_probe fixed shuffle-playback
    else
        run_probe playback probe
    fi
    adb shell am force-stop "$preview_package"
    run_probe restart shuffle-restart
    adb shell input keyevent 82
fi
