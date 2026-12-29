"""Check the actual Compose debug APK using only demo tracks on a disposable emulator."""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

out = Path("out/glass")
out.mkdir(parents=True, exist_ok=True)


def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=35)


def capture(name):
    (out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def find(label, *, tap=False):
    for _ in range(4):
        time.sleep(1)
        adb("shell", "uiautomator", "dump", "/sdcard/music-ui.xml")
        tree = adb("exec-out", "cat", "/sdcard/music-ui.xml")
        (out / "last.xml").write_bytes(tree)
        nodes = list(ET.fromstring(tree).iter("node"))
        for node in nodes:
            if label not in (node.get("text"), node.get("content-desc")):
                continue
            a, b, c, d = map(int, re.findall(r"-?\d+", node.get("bounds")))
            if tap:
                adb("shell", "input", "tap", (a + c) // 2, (b + d) // 2)
            print("PASS", label, flush=True)
            return
    capture("failure")
    raise AssertionError("missing " + label)


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(1)


capture("home")
find("唱片架", tap=True)
find("收藏当前专辑", tap=True)
find("抽出黑胶")
capture("shelf")
find("抽出黑胶", tap=True)
find("收起黑胶")
capture("sleeve")
find("资料库", tap=True)
find("设置头像和昵称")
capture("library")
find("工具", tap=True)
find("音乐工具")
capture("tools")
back()
find("搜索", tap=True)
find("从曲库找灵感")
capture("search")
back()
adb("shell", "input", "tap", 310, 1480)
find("播放选项")
capture("player")
find("显示歌词", tap=True)
find("返回封面")
capture("lyrics")
# The preview opens paused on a fresh install. Start playback, then wait for the idle transition.
find("播放", tap=True)
time.sleep(4)
find("显示播放控制")
capture("immersive")
adb("shell", "input", "tap", 412, 800)
back()
find("播放选项")
back()
find("工具")
capture("closed")
