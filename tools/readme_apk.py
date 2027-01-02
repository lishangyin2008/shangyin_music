"""Update or check the Flow download block. No network or Git writes."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

os.chdir(Path(__file__).resolve().parents[1])
parser = argparse.ArgumentParser(description=__doc__)
mode = parser.add_mutually_exclusive_group(required=True)
mode.add_argument("--update", action="store_true", help="verify and copy out/android/Flow.apk")
mode.add_argument("--staged", action="store_true", help="check the Git index before committing")
mode.add_argument("--check", action="store_true", help="check the current working tree")
args = parser.parse_args()


def read(path):
    p = Path(path)
    if args.staged:
        return subprocess.check_output(["git", "show", ":" + p.as_posix()])
    return p.read_bytes()


android = "{http://schemas.android.com/apk/res/android}"
manifest = ET.fromstring(read("app/src/main/AndroidManifest.xml"))
version = manifest.attrib[android + "versionName"]
code = manifest.attrib[android + "versionCode"]
gradle = read("app/build.gradle").decode()
if not re.fullmatch(r"[0-9]+(?:\.[0-9]+)+(?:-[a-zA-Z0-9.-]+)?", version):
    raise SystemExit("无法识别 Android 版本名")
if not (re.search(r"(?m)^\s*versionCode\s+" + re.escape(code) + r"\s*$", gradle)
        and re.search(r"(?m)^\s*versionName\s+'" + re.escape(version) + r"'\s*$", gradle)):
    raise SystemExit("Manifest 与 app/build.gradle 的版本不一致")

start, end = "<!-- flow-apk:start -->", "<!-- flow-apk:end -->"
text = read("README.md").decode().replace("\r\n", "\n")
before, _, rest = text.partition(start)
old, _, after = rest.partition(end)
if text.count(start) != 1 or text.count(end) != 1 or end not in rest or len(before.splitlines()) > 6:
    raise SystemExit("请在 README 标题下保留一组 flow-apk 标记")

apk = Path("downloads") / ("Flow-" + version + ".apk")
if args.update:
    checker = "tools/check_apk.py" if Path("tools/check_apk.py").exists() else "tools/check-apk.sh"
    command = [sys.executable, checker, "out/android/Flow.apk"] if checker.endswith(".py") else ["bash", checker, "out/android/Flow.apk"]
    subprocess.run(command, check=True)
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    signer = sdk / "build-tools/35.0.0/apksigner"
    report = subprocess.check_output([str(signer), "verify", "--print-certs", "out/android/Flow.apk"], text=True)
    fingerprints = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9A-Fa-f]+)", report)
    if [digest.lower() for digest in fingerprints] != [read("tools/release-cert.sha256").decode().strip()]:
        raise SystemExit("正式版签名不匹配，拒绝更新下载链接")
    data = read("out/android/Flow.apk")
    apk.parent.mkdir(exist_ok=True)
    if apk.exists() and read(apk) != data:
        raise SystemExit("同名安装包内容不同，请更新版本号后再构建")
    if not apk.exists():
        apk.write_bytes(data)

data = read(apk)
if not data.startswith(b"PK\x03\x04"):
    raise SystemExit("下载文件缺少 APK 数据")
digest = hashlib.sha256(data).hexdigest()
raw = "https://github.com/lishangyin2008/shangyin_music/raw/refs/heads/main/" + apk.as_posix()
block = (
    f"\n## [下载安卓安装包 · {apk.name}]({raw})\n\n"
    f"Android 9 及以上　·　{len(data)/1048576:.1f} MiB　·　正式签名版　·　[打开文件页]({apk.as_posix()})\n"
    f"<!-- SHA-256 {digest} -->\n"
)
if args.update:
    if version == "0.17.0" and "### 0.17.0 ·" not in after:
        after = after.replace("0.14.6 或 0.14.7 同签名", "0.14.6、0.14.7 或 0.16.0 同签名", 1)
        after = after.replace("`versionCode 37`", "`versionCode 38`", 1)
        after = after.replace("### 0.16.0 ·", """### 0.17.0 · 全局动效与猫耳声波

- 新图标与可轻触跳过的冷启动动画，返回应用时不重复播放。
- 首页、唱片架、导航和播放器跟随显示帧节拍，支持的设备在交互时请求无缝高刷新率。实际刷新率由系统决定。
- 歌词跟随与玻璃形变更柔和，保留封面多色柔焦。触觉反馈仅用于前台操作，遵循系统和应用设置。

### 0.16.0 ·""", 1)
    if version == "0.16.0" and "### 0.16.0 ·" not in after:
        after = after.replace("0.14.5 或 0.14.6 同签名", "0.14.5、0.14.6 或 0.14.7 同签名", 1)
        after = after.replace("`versionCode 36`", "`versionCode 37`", 1)
        after = after.replace("### 0.14.7 ·", """### 0.16.0 · 封面柔焦与播放器动效

- 播放器和歌词背景保留封面的色块分布，切歌时柔和过渡。减少动效开启时直接切换。
- 迷你栏与导航玻璃更通透，默认展开时长由 340 毫秒调至 289 毫秒，收起后轻微回弹。
- 保留银白控件、固定随机队列与本地一起听，包含分段缓存与预读修复。

### 0.14.7 ·""", 1)
    Path("README.md").write_text(before + start + block + end + after, encoding="utf-8")
elif block != old:
    raise SystemExit("README 下载链接、版本或校验值不符，请核对发布包和暂存区")
print("OK", apk.as_posix(), digest)
