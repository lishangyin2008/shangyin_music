#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BT="$SDK/build-tools/35.0.0"
PLAT="$SDK/platforms/android-35/android.jar"
case "$#:${1:-}" in
    0:) KEY_ALIAS="${FLOW_KEY_ALIAS:-androiddebugkey}" ;;
    1:--unsigned) KEY_ALIAS="" ;;
    1:--preview-unsigned) KEY_ALIAS=androiddebugkey ;;
    *) echo "usage: bash tools/build.sh [--unsigned|--preview-unsigned]" >&2; exit 2 ;;
esac
OUT="$PWD/out/android"
mkdir -p "$OUT"
T=$(mktemp -d "$OUT/build.XXXXXXXX")
trap 'rm -rf "$T"' EXIT
mkdir -p "$T/classes" "$T/deps" "$T/dex"
DEPS_CLASSPATH="$T/deps"
CP_SEP=":"
JAVA_PLAT="$PLAT"
JAVA_BT="$BT"
SDK_BAT=""
T_NATIVE="$T"
# Windows Java needs semicolons and native drive paths in a multi-entry classpath.
# MSYS argument conversion only handles fully-POSIX lists, not mixed drive paths.
if command -v cygpath >/dev/null 2>&1; then
    CP_SEP=";"
    DEPS_CLASSPATH="$(cygpath -m "$T/deps")"
    JAVA_PLAT="$(cygpath -m "$PLAT")"
    JAVA_BT="$(cygpath -m "$BT")"
    SDK_BAT=".bat"
    T_NATIVE="$(cygpath -m "$T")"
fi
JAVA_CLASSPATH="$JAVA_PLAT${CP_SEP}$JAVA_BT/core-lambda-stubs.jar${CP_SEP}$DEPS_CLASSPATH"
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
if [[ "${FLOW_ECJ_0200:-}" && "${1:-}" == --unsigned ]]; then
    # The published 0.20.0 DEX was built using ECJ, not javac.
    echo "cde026ff966b48b5e5f148b6f041ceff3cf4f85cf75155f4ec0f40e4ee14b545  $FLOW_ECJ_0200" | sha256sum -c -
    java -jar "$FLOW_ECJ_0200" -1.8 -nowarn -encoding UTF-8 -classpath "$JAVA_CLASSPATH" -d "$T/classes" "${JAVA_FILES[@]}"
else
    java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAVA_PLAT" -classpath "$JAVA_CLASSPATH" -d "$T/classes" "${JAVA_FILES[@]}"
fi
# Batch wrappers on Windows cap the command line at 8191 characters. Passing one
# jar also keeps d8 deterministic and avoids a huge argv on every platform.
jar cf "$T/input.jar" -C "$T/classes" . -C "$T/deps" .
"$BT/d8$SDK_BAT" --min-api 28 --lib "$JAVA_PLAT" --output "$T_NATIVE/dex" "$T_NATIVE/input.jar"
if [[ "${1:-}" == --unsigned || "$KEY_ALIAS" == androiddebugkey ]]; then
    # Match aapt2's fixed ZIP date. Omit host-specific extra fields in the unsigned handoff.
    (cd "$T/dex" && export TZ=UTC && touch -t 198001010000 classes*.dex && jar uf0 "$T/flow.apk" classes*.dex)
else
    (cd "$T/dex" && jar uf0 "$T/flow.apk" classes*.dex)
fi
"$BT/zipalign" -f 4 "$T/flow.apk" "$T/aligned.apk"
if [[ "${1:-}" == --unsigned ]]; then
    mv "$T/aligned.apk" "$OUT/unsigned.apk"
    exit 0
fi
# Compare isolated preview inputs across builders before ephemeral signing.
if [[ "$KEY_ALIAS" == androiddebugkey ]]; then
    cp "$T/aligned.apk" "$OUT/preview-unsigned.apk"
    sha256sum "$OUT/preview-unsigned.apk"
    if [[ "${1:-}" == --preview-unsigned ]]; then exit 0; fi
fi
KS="${FLOW_DEBUG_KEY:-$HOME/.android/flow-debug.jks}"
export STORE_PASS="${FLOW_STORE_PASS:-android}"
export KEY_PASS="${FLOW_KEY_PASS:-android}"
if [[ "$KEY_ALIAS" != androiddebugkey && ( -z "${FLOW_DEBUG_KEY:-}" || ! -f "$KS" ) ]]; then
    echo "Release signing requires an existing configured keystore" >&2
    exit 1
fi
if [[ ! -f "$KS" ]]; then
    mkdir -p "$(dirname "$KS")"
    keytool -genkeypair -keystore "$KS" -storepass "$STORE_PASS" -alias "$KEY_ALIAS" -keypass "$KEY_PASS" -dname 'CN=Flow Preview' -keyalg RSA -keysize 2048 -validity 3650
fi
"$BT/apksigner$SDK_BAT" sign --ks "$KS" --ks-key-alias "$KEY_ALIAS" --ks-pass env:STORE_PASS --key-pass env:KEY_PASS --out "$OUT/Flow.apk" "$T/aligned.apk"
"$BT/apksigner$SDK_BAT" verify --verbose "$OUT/Flow.apk"
sha256sum "$OUT/Flow.apk"
