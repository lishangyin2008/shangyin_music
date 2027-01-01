"""Build the unsigned maintenance candidate, or stage the same version in a release worktree."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = "0.14.7"
CODE = 36
PACKAGE = "studio.flow.music"
STAMPS = {
    "app/build.gradle": [("versionCode 35", f"versionCode {CODE}"),
                         ("versionName '0.14.6'", f"versionName '{VERSION}'")],
    "app/src/main/AndroidManifest.xml": [('android:versionCode="35"', f'android:versionCode="{CODE}"'),
                                         ('android:versionName="0.14.6"', f'android:versionName="{VERSION}"')],
    "app/src/main/java/studio/flow/Studio.java": [('versionLabel="0.14.6"', f'versionLabel="{VERSION}"')],
}


def stamp(root):
    # Reject a changed baseline before writing any file. Never downgrade a later release.
    outputs = {}
    states = set()
    for name, edits in STAMPS.items():
        path = root / name
        text = path.read_text(encoding="utf-8")
        for before, after in edits:
            if text.count(before) + text.count(after) != 1:
                raise SystemExit(f"Unexpected version in {name}")
            states.add(before in text)
            text = text.replace(before, after)
        outputs[path] = text
    if len(states) != 1:
        raise SystemExit("Inconsistent release version fields")
    if True in states:
        for path, text in outputs.items():
            path.write_text(text, encoding="utf-8")


def build():
    out = ROOT / "out"
    out.mkdir(exist_ok=True)
    target = out / f"Flow-{VERSION}-unsigned.apk"
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"]).resolve()
    bt = sdk / "build-tools/35.0.0"
    # Compare runners without disclosing paths or build environment variables.
    subprocess.run(["java", "-version"], check=True)
    platform = sdk / "platforms/android-35/android.jar"
    print("SDK android.jar sha256=" + hashlib.sha256(platform.read_bytes()).hexdigest())
    with tempfile.TemporaryDirectory(prefix="rc0147-", dir=out) as folder:
        source = Path(folder)
        for tree in ("app/src/main", "app/libs"):
            shutil.copytree(ROOT / tree, source / tree)
        shutil.copyfile(ROOT / "app/build.gradle", source / "app/build.gradle")
        (source / "tools").mkdir()
        shutil.copyfile(ROOT / "tools/build.sh", source / "tools/build.sh")
        stamp(source)
        subprocess.run(["bash", "tools/build.sh", "--unsigned"], cwd=source, check=True,
                       env=dict(os.environ, ANDROID_SDK_ROOT=str(sdk)))
        apk = source / "out/android/unsigned.apk"
        meta = subprocess.check_output([bt / "aapt2", "dump", "badging", apk], text=True)
        if not meta.startswith(f"package: name='{PACKAGE}' versionCode='{CODE}' versionName='{VERSION}' "):
            raise SystemExit("Unexpected candidate package or version")
        if subprocess.run([bt / "apksigner", "verify", apk], capture_output=True).returncode == 0:
            raise SystemExit("Expected an unsigned candidate")
        subprocess.run([bt / "zipalign", "-c", "4", apk], check=True)
        with zipfile.ZipFile(apk) as package:
            if package.testzip() is not None or "classes.dex" not in package.namelist():
                raise SystemExit("Corrupt candidate")
            for entry in ("AndroidManifest.xml", "classes.dex", "resources.arsc"):
                print(f"RC {entry} sha256=" + hashlib.sha256(package.read(entry)).hexdigest())
            for name in ["covers.png", *(f"s{i}.mp3" for i in range(4))]:
                item = f"assets/{name}"
                if name.endswith(".mp3") and package.getinfo(item).compress_type != zipfile.ZIP_STORED:
                    raise SystemExit("Unexpected asset compression")
                if package.read(item) != (ROOT / "app/src/main" / item).read_bytes():
                    raise SystemExit("Unexpected asset bytes")
        os.replace(apk, target)
    print(f"PASS unsigned candidate {PACKAGE} {VERSION} / {CODE} -> {target.relative_to(ROOT)}")
    subprocess.run(["sha256sum", target], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    release = parser.add_mutually_exclusive_group()
    release.add_argument("--rc-0181", action="store_true", help="prepare 0.18.1 from the 0.18.0 baseline")
    release.add_argument("--rc-0180", action="store_true", help="prepare 0.18.0 from the 0.17.0 baseline")
    release.add_argument("--rc-0170", action="store_true", help="prepare 0.17.0 from the 0.16.0 baseline")
    release.add_argument("--rc-0160", action="store_true", help="prepare 0.16.0 from the 0.14.7 baseline")
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--unsigned", action="store_true", help="build in an isolated temporary tree, no signing")
    modes.add_argument("--stage-release", action="store_true", help="update three source version fields in this checkout")
    args = parser.parse_args()
    if args.rc_0160 or args.rc_0170 or args.rc_0180 or args.rc_0181:
        VERSION, CODE = "0.16.0", 37
        # The existing 0.14.7 stamp is the only acceptable input version.
        STAMPS = {name: [(prior, prior.replace("0.14.7", VERSION).replace("36", str(CODE)))
                         for _, prior in edits] for name, edits in STAMPS.items()}
    if args.rc_0170 or args.rc_0180 or args.rc_0181:
        VERSION, CODE = "0.17.0", 38
        STAMPS = {name: [(prior, prior.replace("0.16.0", VERSION).replace("37", str(CODE)))
                         for _, prior in edits] for name, edits in STAMPS.items()}
    if args.rc_0180 or args.rc_0181:
        VERSION, CODE = "0.18.0", 39
        STAMPS = {name: [(prior, prior.replace("0.17.0", VERSION).replace("38", str(CODE)))
                         for _, prior in edits] for name, edits in STAMPS.items()}
    if args.rc_0181:
        VERSION, CODE = "0.18.1", 40
        STAMPS = {name: [(prior, prior.replace("0.18.0", VERSION).replace("39", str(CODE)))
                         for _, prior in edits] for name, edits in STAMPS.items()}
    if args.stage_release:
        stamp(ROOT)
        print("Staged version fields only. No APK, signature, Git index or download changed.")
    else:
        build()
