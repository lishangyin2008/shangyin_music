#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BT="$SDK/build-tools/35.0.0"
PLAT="$SDK/platforms/android-35/android.jar"
KS="${FLOW_DEBUG_KEY:-$HOME/.android/flow-debug.jks}"
OUT="$PWD/out/android"
mkdir -p "$OUT" "$(dirname "$KS")"
T=$(mktemp -d "$OUT/build.XXXXXXXX")
trap 'rm -rf "$T"' EXIT
mkdir -p "$T/classes" "$T/dex"
"$BT/aapt2" compile --dir app/src/main/res -o "$T/resources.zip"
sed 's/<manifest /<manifest package="studio.flow.music" /' app/src/main/AndroidManifest.xml > "$T/AndroidManifest.xml"
"$BT/aapt2" link -o "$T/flow.apk" -I "$PLAT" -A app/src/main/assets --manifest "$T/AndroidManifest.xml" -0 mp3 "$T/resources.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -bootclasspath "$PLAT" -classpath "$BT/core-lambda-stubs.jar" -d "$T/classes" app/src/main/java/studio/flow/*.java
"$BT/d8" --min-api 28 --lib "$PLAT" --output "$T/dex" "$T"/classes/studio/flow/*.class
(cd "$T/dex" && zip -q -0 "$T/flow.apk" classes*.dex)
"$BT/zipalign" -f 4 "$T/flow.apk" "$T/aligned.apk"
if [[ ! -f "$KS" ]]; then
    keytool -genkeypair -keystore "$KS" -storepass android -alias androiddebugkey -keypass android -dname 'CN=Flow Preview' -keyalg RSA -keysize 2048 -validity 3650
fi
"$BT/apksigner" sign --ks "$KS" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out "$OUT/Flow.apk" "$T/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/Flow.apk"
sha256sum "$OUT/Flow.apk"
