#!/usr/bin/env python3
"""Cross-platform offline APK inspection (same checks as check-apk.sh)."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

os.chdir(Path(__file__).resolve().parents[1])
apk = Path(sys.argv[1] if len(sys.argv) > 1 else "out/android/Flow.apk")
if not apk.is_file() or apk.stat().st_size == 0:
    raise SystemExit(f"missing APK: {apk}")
sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
if not sdk:
    raise SystemExit("请设置 ANDROID_SDK_ROOT 或 ANDROID_HOME")
bt = Path(sdk) / "build-tools" / "35.0.0"
is_windows = os.name == "nt"


def exe(name):
    for path in (bt / (name + ".exe"), bt / (name + ".bat"), bt / name):
        if path.exists():
            return ["cmd", "/c", str(path)] if path.suffix.lower() == ".bat" and is_windows else [str(path)]
    raise SystemExit(f"missing build-tools binary: {bt / name}")


def run(args, capture=False):
    result = subprocess.run(args, check=True, text=capture, encoding="utf-8" if capture else None,
                            errors="replace" if capture else None,
                            stdout=subprocess.PIPE if capture else None)
    return result.stdout or ""


print(run(exe("apksigner") + ["verify", "--print-certs", str(apk)], capture=True).strip())
run(exe("zipalign") + ["-c", "4", str(apk)])
meta = run(exe("aapt2") + ["dump", "badging", str(apk)], capture=True)
print(meta)

gradle = Path("app/build.gradle").read_text(encoding="utf-8")
code = re.search(r"(?m)^\s*versionCode\s+(\d+)\s*$", gradle).group(1)
version = re.search(r"(?m)^\s*versionName\s+'([^']+)'\s*$", gradle).group(1)
for mark in (
    "name='studio.flow.music'",
    f"versionCode='{code}'",
    f"versionName='{version}'",
    "targetSdkVersion:'35'",
    "launchable-activity: name='studio.flow.Main'",
):
    if mark not in meta:
        raise SystemExit(f"Missing {mark}")

allowed = {
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
    "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.WAKE_LOCK",
    "android.permission.MODIFY_AUDIO_SETTINGS",
    "android.permission.POST_NOTIFICATIONS",
    "studio.flow.music.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
used = set(re.findall(r"uses-permission: name='([^']+)'", meta))
unexpected = used - allowed
if unexpected:
    raise SystemExit(f"Unexpected permission: {sorted(unexpected)}")

with zipfile.ZipFile(apk) as z:
    if z.testzip() is not None:
        raise SystemExit("bad APK CRC")
    names = z.namelist()
    if "classes.dex" not in names:
        raise SystemExit("missing classes.dex")
    for name in ["covers.png", *(f"s{i}.mp3" for i in range(4))]:
        path = f"assets/{name}"
        if name.endswith(".mp3") and z.getinfo(path).compress_type != zipfile.ZIP_STORED:
            raise SystemExit(f"not stored: {path}")
        source = Path("app/src/main") / path
        if z.read(path) != source.read_bytes():
            raise SystemExit(f"asset differs: {path}")

print("PASS package, permissions, signing, alignment, resources and MP3 storage")
print(hashlib.sha256(apk.read_bytes()).hexdigest())
