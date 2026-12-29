#!/usr/bin/env bash
# Run after installing the independent preview on a disposable API 28 emulator.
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
mkdir -p out/api28
tmp=$(mktemp -d "$PWD/out/probe.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
probe="$preview_package.probe"
cat > "$tmp/AndroidManifest.xml" <<MANIFEST
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$probe">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="35" />
  <application android:label="ShangyinMusic Playback Probe" />
  <instrumentation android:name="studio.flow.probe.PlaybackProbe" android:targetPackage="$preview_package" />
</manifest>
MANIFEST
"$bt/aapt2" link -o "$tmp/app.apk" -I "$plat" --manifest "$tmp/AndroidManifest.xml"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath "$plat" -classpath "$bt/core-lambda-stubs.jar" -d "$tmp/classes" tests/android/PlaybackProbe.java
"$bt/d8" --min-api 28 --lib "$plat" --output "$tmp/dex" "$tmp"/classes/studio/flow/probe/*.class
(cd "$tmp/dex" && zip -q -0 "$tmp/app.apk" classes*.dex)
"$bt/zipalign" -f 4 "$tmp/app.apk" "$tmp/aligned.apk"
"$bt/apksigner" sign --ks "$ks" --ks-key-alias androiddebugkey --ks-pass env:STORE_PASS \
  --key-pass env:KEY_PASS --out "$tmp/test.apk" "$tmp/aligned.apk"
"$bt/apksigner" verify "$tmp/test.apk"
if [[ "${1:-}" == --build-only ]]; then echo 'PASS probe APK build and signature'; exit 0; fi
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 28
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
adb shell pm path "$preview_package" | grep -F 'package:'
adb install -r "$tmp/test.apk"
timeout 150s adb shell am instrument -w -r "$probe/studio.flow.probe.PlaybackProbe" | tee out/api28/probe.txt
grep -F 'INSTRUMENTATION_RESULT: probe=FLOW_PROBE_PASS' out/api28/probe.txt
grep -F 'INSTRUMENTATION_CODE: -1' out/api28/probe.txt
