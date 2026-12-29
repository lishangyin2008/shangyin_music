#!/usr/bin/env bash
# Offline inspection. Nothing is installed or sent to a device.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
BT="$SDK/build-tools/35.0.0"
APK="${1:-out/android/Flow.apk}"
test -s "$APK"
"$BT/apksigner" verify --print-certs "$APK"
"$BT/zipalign" -c 4 "$APK"
meta=$("$BT/aapt2" dump badging "$APK")
echo "$meta"
code=$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]+([0-9]+).*/\1/p' app/build.gradle)
version=$(sed -nE "s/^[[:space:]]*versionName[[:space:]]+'([^']+)'.*/\1/p" app/build.gradle)
test -n "$code" && test -n "$version" || { echo "Missing app version" >&2; exit 1; }
package=studio.flow.music
if [[ "$APK" == out/android/Flow.apk && "${FLOW_KEY_ALIAS:-androiddebugkey}" == androiddebugkey ]]; then
    source tools/preview-version.sh
    package=$preview_package
    version=$preview_name
    code=$preview_code
fi
for mark in "name='$package'" "versionCode='$code'" "versionName='$version'" "targetSdkVersion:'35'" "launchable-activity: name='studio.flow.Main'"; do
    grep -Fq "$mark" <<<"$meta" || { echo "Missing $mark" >&2; exit 1; }
done
if grep "uses-permission" <<<"$meta" | grep -Ev "name='(android\.permission\.(FOREGROUND_SERVICE|FOREGROUND_SERVICE_MEDIA_PLAYBACK|FOREGROUND_SERVICE_DATA_SYNC|MODIFY_AUDIO_SETTINGS|WAKE_LOCK|INTERNET|ACCESS_NETWORK_STATE|POST_NOTIFICATIONS)|${package}\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION)'"; then
    echo "Unexpected permission" >&2
    exit 1
fi
python3 - "$APK" <<'PY'
import zipfile, sys, pathlib
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.testzip() is None, "bad CRC"
    assert "classes.dex" in z.namelist()
    for name in ["covers.png", *(f"s{i}.mp3" for i in range(4))]:
        path = f"assets/{name}"
        if name.endswith(".mp3"):
            assert z.getinfo(path).compress_type == zipfile.ZIP_STORED, path
        assert z.read(path) == pathlib.Path("app/src/main",path).read_bytes(), path
print("PASS package, permissions, signing, alignment, resources and MP3 storage")
PY
sha256sum "$APK"
