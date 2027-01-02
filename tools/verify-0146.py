"""Gate the signed 0.14.6 -> 0.14.7 -> 0.16.0 -> 0.17.0 -> 0.18.0 -> 0.18.1 -> 0.20.0 -> 0.20.1 emulator test. Verification never installs or signs an APK."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PRIOR = ROOT / "downloads/Flow-0.14.5.apk"
PRIOR_SHA = "1c1d3305e2401cf461bf1af84f23955d9bce414759c2bf5361ae7cfd1e368b0c"
PACKAGE = "studio.flow.music"


def require(condition, failure):
    if not condition:
        raise SystemExit(failure)


def output(*command):
    return subprocess.check_output(command, text=True).strip()


def inspect(apk, name, code):
    bt = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
    require(apk.is_file(), "Missing signed APK")
    badging = output(bt / "aapt2", "dump", "badging", apk)
    require(badging.startswith(f"package: name='{PACKAGE}' versionCode='{code}' versionName='{name}' "),
            f"Expected {PACKAGE} {name} / {code}")
    require("launchable-activity: name='studio.flow.Main'" in badging, "Unexpected launcher")
    report = subprocess.run([bt / "apksigner", "verify", "--print-certs", apk], capture_output=True, text=True)
    require(report.returncode == 0, f"Invalid or unsigned {name} APK")
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]+)$", report.stdout, re.M)
    expected = (ROOT / "tools/release-cert.sha256").read_text().strip().lower()
    require([s.lower() for s in signers] == [expected], "Not the original single release signer")
    subprocess.run([bt / "zipalign", "-c", "4", apk], check=True)
    return hashlib.sha256(apk.read_bytes()).hexdigest()


def payload(path):
    # Signing may add v1 manifest/signature files or a v2/v3 signing block.
    entries = {}
    with zipfile.ZipFile(path) as apk:
        for item in apk.infolist():
            if re.fullmatch(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))", item.filename, re.I):
                continue
            require(item.filename not in entries, "Duplicate payload entry")
            entries[item.filename] = (item.compress_type, hashlib.sha256(apk.read(item)).digest())
    require({"AndroidManifest.xml", "resources.arsc", "classes.dex"} <= entries.keys(), "Incomplete APK")
    return entries


def installed(name, code, digest):
    require(output("adb", "shell", "getprop", "ro.kernel.qemu") == "1", "Emulator required")
    require(output("adb", "shell", "getprop", "ro.build.version.sdk") == "28", "API 28 required")
    path = output("adb", "shell", "pm", "path", PACKAGE)
    require(re.fullmatch(r"package:/data/app/[A-Za-z0-9_+=./~-]+/base\.apk", path), "Expected one installed base APK")
    actual = subprocess.check_output(["adb", "exec-out", "cat", path[len("package:"):]])
    require(hashlib.sha256(actual).hexdigest() == digest, "Installed APK differs from verified input")
    details = output("adb", "shell", "dumpsys", "package", PACKAGE)
    require(re.search(r"^\s*versionName=" + re.escape(name) + r"\s*$", details, re.M)
            and re.search(r"^\s*versionCode=" + str(code) + r"(?:\s|$)", details, re.M),
            "Package manager version mismatch")
    print(f"PASS installed bytes and version {PACKAGE} {name} / {code} sha256={digest}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--candidate", type=Path, help="original-signed 0.14.6 APK")
    parser.add_argument("--successor", type=Path, help="original-signed 0.14.7 APK")
    parser.add_argument("--release-0160", type=Path, help="signed successor to the pinned 0.14.7 release")
    parser.add_argument("--release-0211",type=Path)
    parser.add_argument("--release-0210", type=Path, help="signed successor to pinned 0.20.1")
    parser.add_argument("--release-0201", type=Path, help="signed successor to pinned 0.20.0")
    parser.add_argument("--release-0200", type=Path, help="signed successor to pinned 0.18.1")
    parser.add_argument("--release-0181", type=Path, help="signed successor to pinned 0.18.0")
    parser.add_argument("--release-0180", type=Path, help="signed successor to pinned 0.17.0")
    parser.add_argument("--release-0170", type=Path, help="signed successor to pinned 0.16.0")
    parser.add_argument("--installed", action="store_true", help="also compare the API 28 emulator's base APK")
    comparison = parser.add_mutually_exclusive_group()
    comparison.add_argument("--published-0147", action="store_true", help="require the published signed 0.14.7 file")
    comparison.add_argument("--published-0160", action="store_true", help="pin historical signed 0.16.0 bytes")
    comparison.add_argument("--published-0170", action="store_true", help="pin the historical signed 0.17.0 bytes")
    comparison.add_argument("--published-0180", action="store_true", help="pin the signed 0.18.0 bytes")
    comparison.add_argument("--published-0181", action="store_true", help="pin signed 0.18.1 bytes")
    comparison.add_argument("--published-0210",action="store_true")
    comparison.add_argument("--published-0201", action="store_true", help="pin signed 0.20.1 bytes")
    comparison.add_argument("--published-0200", action="store_true", help="pin signed 0.20.0 bytes")
    comparison.add_argument("--against", type=Path, help="compare signed payload with the freshly built unsigned APK")
    args = parser.parse_args()
    require(not args.published_0160 or args.release_0160, "Published 0.16.0 required")
    require(not args.published_0170 or args.release_0170, "Published 0.17.0 required")
    require(not args.published_0180 or args.release_0180, "Published 0.18.0 required")
    require(not args.published_0181 or args.release_0181, "Published 0.18.1 required")
    require(not args.published_0200 or args.release_0200, "Published 0.20.0 required")
    require(not args.published_0201 or args.release_0201, "Published 0.20.1 required")
    require(not args.published_0210 or args.release_0210,"0.21.0 required")
    require(not args.release_0211 or (args.release_0210 and args.against),"0.21.1 needs 0.21.0 and fresh build")
    require(not args.release_0210 or (args.release_0201 and (args.against or args.published_0210)), "0.21.0 requires predecessor and fresh build")
    if args.release_0201:
        require(args.release_0200 and (args.against or args.published_0201 or args.published_0210), "0.20.1 requires pinned 0.20.0 and fresh unsigned build")
    if args.release_0200:
        require(args.release_0181 and (args.against or args.published_0200 or args.published_0201 or args.published_0210), "0.20.0 requires pinned 0.18.1 and fresh unsigned build")
    if args.release_0181:
        require(args.release_0180 and (args.against or args.published_0181 or args.published_0200 or args.published_0201 or args.published_0210), "0.18.1 requires pinned 0.18.0 and fresh unsigned build")
    if args.release_0180:
        require(args.release_0170 and (args.against or args.published_0180 or args.published_0181 or args.published_0200 or args.published_0201 or args.published_0210), "0.18.0 requires 0.17.0 and a fresh unsigned build")
    if args.release_0170:
        require(args.release_0160 and (args.against or args.published_0170 or args.published_0180 or args.published_0181 or args.published_0200 or args.published_0201 or args.published_0210), "0.17.0 requires 0.16.0 and a fresh unsigned build")
    if args.release_0160:
        require(args.candidate and args.successor and (args.against or args.published_0160 or args.published_0170 or args.published_0180 or args.published_0181 or args.published_0200 or args.published_0201 or args.published_0210),
                "0.16.0 needs both previous releases and a freshly built unsigned APK")
    require(not args.published_0147 or args.successor, "Published 0.14.7 APK required")
    require(args.candidate or not (args.against or args.successor), "0.14.6 baseline required")
    digest = inspect(PRIOR, "0.14.5", 34)
    require(digest == PRIOR_SHA, "Previous release bytes changed")
    name, code = "0.14.5", 34
    if args.candidate is not None:
        name, code = "0.14.6", 35
        digest = inspect(args.candidate.resolve(), name, code)
        require(digest == "a92b65ff47417d2d621c393724aa8909a9578e190fe09372629b7f07bdcf88cd",
                "0.14.6 release bytes changed")
        target = args.candidate
        if args.successor is not None:
            name, code = "0.14.7", 36
            target = args.successor
            digest = inspect(target.resolve(), name, code)
            if args.published_0147 or args.release_0160:
                require(digest == "48dd7496aad3466d755a092424310fbe6457128e189747e9eaccae47fc756ff1",
                        "0.14.7 release bytes changed")
        if args.release_0160:
            name, code = "0.16.0", 37
            target = args.release_0160
            digest = inspect(target.resolve(), name, code)
            if args.published_0160 or args.release_0170:
                require(digest == "d5ae9e7335dc0b614e3a8b98d92060f7172e6f4ae4a2c3db254e063316858623",
                        "0.16.0 release bytes changed")
            if args.release_0170:
                name, code = "0.17.0", 38
                target = args.release_0170
                digest = inspect(target.resolve(), name, code)
                if args.published_0170 or args.release_0180:
                    require(digest == "9ceaaeaed4cff9274248bf6dc222c2dc0bb434ec1c6f2f3903abc5016b2ddec0",
                            "0.17.0 release bytes changed")
                if args.release_0180:
                    name, code = "0.18.0", 39
                    target = args.release_0180
                    digest = inspect(target.resolve(), name, code)
                    if args.published_0180 or args.release_0181:
                        require(digest == "1abb2f460211c5a5ec0028e9c3bab9b41eca0e6d6b3f4827138d606c01729c40",
                                "0.18.0 release bytes changed")
                    if args.release_0181:
                        name, code = "0.18.1", 40
                        target = args.release_0181
                        digest = inspect(target.resolve(), name, code)
                        if args.published_0181 or args.release_0200:
                            require(digest == "79f61185eb819b45f3c27b0ef6c452144d6254788e09b7e0c301de172daebda4",
                                    "0.18.1 release bytes changed")
                        if args.release_0200:
                            name, code = "0.20.0", 41
                            target = args.release_0200
                            digest = inspect(target.resolve(), name, code)
                            if args.published_0200 or args.release_0201:
                                require(digest == "dc7b9c57e79edeabe66cd08b171ba2944920685692e60e2bf67c82f68a0401cd",
                                        "0.20.0 release bytes changed")
                            if args.release_0201:
                                name, code = "0.20.1", 42
                                target = args.release_0201
                                digest = inspect(target.resolve(), name, code)
                                if args.published_0201 or args.release_0210:
                                    require(digest == "699de1a2f8d8fa75caa5d5b6f339f6fcfba523bb621a48e4d0b85d3f20ab5e8b",
                                            "0.20.1 release bytes changed")
                                if args.release_0210:
                                    name, code = "0.21.0", 43
                                    target = args.release_0210
                                    digest = inspect(target.resolve(), name, code)
                                    if args.published_0210 or args.release_0211:
                                        require(digest=="0a938892ad409b5a5be97ce734ff40ec0a6597707e02e40633e709d7baa768ca","0.21.0 bytes changed")
                                    if args.release_0211:
                                        name,code,target="0.21.1",44,args.release_0211
                                        digest=inspect(target.resolve(),name,code)
            if args.against:
                require(not target.samefile(args.against), "Expected an independent unsigned build")
                bt = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
                require(subprocess.run([bt / "apksigner", "verify", args.against],
                                       capture_output=True).returncode != 0, "Comparison APK must be unsigned")
        if args.against:
            require(payload(target) == payload(args.against), "Signed payload differs from current source build")
            print("PASS signed candidate matches all unsigned build entries")
    print(f"PASS original signer and metadata {name} / {code} sha256={digest}")
    if args.installed:
        installed(name, code, digest)


if __name__ == "__main__":
    main()
