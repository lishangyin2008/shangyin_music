#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BT="$SDK/build-tools/35.0.0"
PLAT="$SDK/platforms/android-35/android.jar"
KS="${FLOW_DEBUG_KEY:-$HOME/.android/flow-debug.jks}"
export STORE_PASS="${FLOW_STORE_PASS:-android}"
export KEY_PASS="${FLOW_KEY_PASS:-android}"
KEY_ALIAS="${FLOW_KEY_ALIAS:-androiddebugkey}"
OUT="$PWD/out/android"
mkdir -p "$OUT" "$(dirname "$KS")"
T=$(mktemp -d "$OUT/build.XXXXXXXX")
trap 'rm -rf "$T"' EXIT
mkdir -p "$T/classes" "$T/deps" "$T/dex"
# 仅解压 jump3r 中纯 Java mp3/mpg 核心类，剔除依赖桌面 javax.sound 的 lowlevel/ 包
unzip -q app/libs/jump3r-1.0.5.jar -d "$T/deps" -x 'de/sciss/jump3r/lowlevel/*' 'META-INF/*'
"$BT/aapt2" compile --dir app/src/main/res -o "$T/resources.zip"
# Only the independent development build gets a separate sandbox and preview version.
if [[ "$KEY_ALIAS" == androiddebugkey ]]; then
    source tools/preview-version.sh
    sed -E -e "s/<manifest /<manifest package=\"$preview_package\" /" \
        -e "s/android:versionCode=\"[0-9]+\"/android:versionCode=\"$preview_code\"/" \
        -e "s/android:versionName=\"[^\"]+\"/android:versionName=\"$preview_name\"/" \
        -e 's/android:label="ShangyinMusic"/android:label="ShangyinMusic 预览"/' \
        app/src/main/AndroidManifest.xml > "$T/AndroidManifest.xml"
else
    sed 's/<manifest /<manifest package="studio.flow.music" /' app/src/main/AndroidManifest.xml > "$T/AndroidManifest.xml"
fi
"$BT/aapt2" link -o "$T/flow.apk" -I "$PLAT" -A app/src/main/assets --manifest "$T/AndroidManifest.xml" -0 mp3 "$T/resources.zip"
mapfile -d '' JAVA_FILES < <(find app/src/main/java -type f -name '*.java' ! -name 'Ncm.java' -print0 | sort -z)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -bootclasspath "$PLAT" -classpath "$BT/core-lambda-stubs.jar:$T/deps" -d "$T/classes" "${JAVA_FILES[@]}"
mapfile -d '' CLASS_FILES < <(find "$T/classes" "$T/deps" -type f -name '*.class' -print0 | sort -z)
"$BT/d8" --min-api 28 --lib "$PLAT" --output "$T/dex" "${CLASS_FILES[@]}"
(cd "$T/dex" && zip -q -0 "$T/flow.apk" classes*.dex)
"$BT/zipalign" -f 4 "$T/flow.apk" "$T/aligned.apk"
if [[ ! -f "$KS" ]]; then
    keytool -genkeypair -keystore "$KS" -storepass "$STORE_PASS" -alias "$KEY_ALIAS" -keypass "$KEY_PASS" -dname 'CN=Flow Preview' -keyalg RSA -keysize 2048 -validity 3650
fi
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$KEY_ALIAS" --ks-pass env:STORE_PASS --key-pass env:KEY_PASS --out "$OUT/Flow.apk" "$T/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/Flow.apk"
sha256sum "$OUT/Flow.apk"
