"""ADB playback comparison, for an isolated test profile with the four demo cards.

Install both packages without clearing application data. Run with an unlocked
portrait display and the normal sequential queue. Example from repository root:

  source tools/preview-version.sh
  python3 tools/playback-bench.py --baseline studio.flow.music \
    --candidate "$preview_package" --runs 30 --out out/api28/playback.json

Use --physical --tap X Y on a dedicated test phone, with the centre of the
first card in device pixels. This force-stops only the named packages, sends
media keys and changes playback history. It never installs, clears or uninstalls.
Dumpsys text and device identifiers are never written. Timings include ADB,
input delivery and polling. They measure session state visibility, not first PCM,
audible latency or the gap between two waveforms. Only the instrumented app can
report decoder timings and buffering events. Unavailable values stay null.
"""
import argparse
import json
import math
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time

DEMOS = ("海风来信", "红色时差", "去山野", "月落之前")


def shell(*command):
    result = subprocess.run(["adb", "shell", *map(str, command)], timeout=35,
                            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    return result.stdout.decode("utf-8", "replace").replace("\r", "")


def summary(values):
    known = sorted(value for value in values if value is not None)
    return {"n": len(known), "p50": statistics.median(known) if known else None,
            "p95": known[math.ceil(.95 * len(known)) - 1] if known else None}


def session(text, package):
    # Scope both title and state to *one* session. No title leaves this parser.
    blocks = re.split(r"(?m)^\s*package=", text)
    for block in blocks[1:]:
        if not block.strip() or block.split(maxsplit=1)[0] != package:
            continue
        state = re.search(r"state=PlaybackState\s*\{\s*state=(?:[A-Z_]+\s*\()?([0-9]+)", block)
        meta = re.search(r"(?mi)^\s*metadata[^\n]*?description=(.*)$", block)
        if state and meta:
            for i, title in enumerate(DEMOS):
                if meta.group(1).strip().split(",")[0] == title:
                    return i, int(state[1])
    return None, None


def read_metrics(raw):
    result = []
    for line in raw.splitlines():
        if "FlowPlayback id=" not in line:
            continue
        fields = dict(re.findall(r"(\w+)=(-?\d+|[A-Z_]+)", line.split("FlowPlayback ", 1)[1]))
        row = {}
        for key in ("id", "requested", "actual", "attempts", "resolvedMs", "dataMs",
                    "preparedMs", "startedMs", "renderedMs", "stalls", "stalledMs",
                    "endMs", "cacheBytes", "networkBytes", "retries"):
            value = int(fields.get(key, "-1"))
            row[key] = value if value >= 0 else None
        if fields.get("source") in ("UNKNOWN", "LOCAL", "OFFLINE", "ONLINE", "SEGMENT", "PRELOAD"):
            row["source"] = fields["source"]
        if fields.get("state") in ("ENDED", "PLAYING_OR_PAUSED", "PENDING", "CANCELLED",
                                   "FOCUS", "SOURCE", "TIMEOUT", "DECODER", "START"):
            row["state"] = fields["state"]
        if row["id"] is not None:
            result.append(row)
    return result


def metrics(pkg):
    return read_metrics(shell("dumpsys", "activity", "service", pkg + "/studio.flow.Playback"))


def pss(text):
    m = re.search(r"\bTOTAL PSS:\s+(\d+)|(?m:^\s*TOTAL\s+(\d+)\s+)", text)
    return int(m[1] or m[2]) if m else None


def cpu(text, pid):
    # Android toybox top: take the second, interval-based sample only.
    samples = []
    index = None
    for line in text.splitlines():
        line = re.sub(r"\x1b\[[0-9;?]*[a-zA-Z]", "", line)
        # Some toybox versions highlight the sort key, e.g. S[%CPU].
        parts = line.replace("[", " ").replace("]", " ").split()
        if "PID" in parts:
            index = next((i for i, name in enumerate(parts) if name in ("%CPU", "CPU%")), None)
        if index is not None and len(parts) > index and parts[0] == pid:
            value = parts[index].rstrip("%")
            if re.fullmatch(r"[0-9]+(?:\.[0-9]+)?", value):
                samples.append(float(value))
    return samples[-1] if len(samples) >= 2 else None


def observe(pkg, command, target=None, timeout=7):
    before = time.monotonic()
    shell(*command)
    while time.monotonic() - before <= timeout:
        track, state = session(shell("dumpsys", "media_session"), pkg)
        if state == 3 and (target is None or track == target):
            return track, round(1000 * (time.monotonic() - before), 1)
        time.sleep(.035)
    return None, None


def sample(pkg, args, tap):
    info = shell("dumpsys", "package", pkg)
    version = re.search(r"versionName=([0-9.]+(?:-preview)?)\s", info)
    if not version:
        raise RuntimeError("Missing ShangyinMusic test package " + pkg)
    first, skips, starts = [], [], []
    track = None
    for _ in range(args.starts):
        shell("am", "force-stop", pkg)
        shell("am", "start", "-W", "-n", pkg + "/studio.flow.Main")
        time.sleep(args.settle)
        focus = shell("dumpsys", "window")
        if not any("mCurrentFocus=" in line and pkg + "/" in line for line in focus.splitlines()):
            raise RuntimeError("Home is not focused. Check display, unlock and permissions.")
        track, ms = observe(pkg, ["input", "tap", *tap])
        first.append(ms)
        rows = metrics(pkg)
        if rows:
            starts.append(rows[-1])
        if ms is None and all(t is None for t in first) and len(first) >= 2:
            raise RuntimeError("No playing demo session. Check tap and original four-card test profile.")
    if track is None:
        raise RuntimeError("Final first-play sample failed. Cannot determine initial queue item.")
    # Derive the expected identity from the active demo. Do not count a still
    # PLAYING old session as a successful switch.
    for _ in range(args.runs):
        target = (track + 1) % 4
        current, ms = observe(pkg, ["input", "keyevent", 87], target)
        skips.append(ms)
        if current is None:
            current, _ = session(shell("dumpsys", "media_session"), pkg)
            if current is None:
                break
        track = current
        time.sleep(.12)
    pre = metrics(pkg)
    pss_kib = [pss(shell("dumpsys", "meminfo", pkg))]
    # 19 forward then 1 backward: 20 events, net +18. Four-card wrap must
    # not allow zero processed events to pass as a successful final selection.
    target = (track + 18) % 4
    _, burst = observe(pkg, ["input", "keyevent"] + [87] * 19 + [88], target)
    time.sleep(.6)
    stable = session(shell("dumpsys", "media_session"), pkg) == (target, 3)
    post = metrics(pkg)
    dispatched = post[-1]["id"] - pre[-1]["id"] if post and pre else None
    pid = shell("pidof", pkg).strip()
    if not pid.isdigit():
        raise RuntimeError("No running playback process")
    # Sampling starts after the media-key burst. Never attribute toybox top
    # interval averages to individual first-play or skip events.
    usage = []
    for _ in range(args.samples):
        usage.append(cpu(shell("top", "-b", "-n", "2", "-d", "1", "-p", pid), pid))
        pss_kib.append(pss(shell("dumpsys", "meminfo", pkg)))
    final = session(shell("dumpsys", "media_session"), pkg)
    post = metrics(pkg) or post
    playing = [row for row in post if row["startedMs"] is not None and row["stalls"] is not None]
    stalled = sum(row["stalls"] > 0 for row in playing)
    burst_ok = (burst is not None and stable and final == (target, 3)
                and (dispatched is None or dispatched == 20))
    return {
        "package": pkg, "version": version[1],
        "firstSessionMs": summary(first), "skipSessionMs": summary(skips),
        "firstSamplesMs": first, "skipSamplesMs": skips,
        "firstFailureRate": first.count(None) / args.starts,
        "skipFailureRate": (args.runs - summary(skips)["n"]) / args.runs,
        "burst20": {"finalSessionMs": burst, "requestsObserved": dispatched,
                    "stableFinalTrack": burst_ok},
        "steadyPssKiB": summary(pss_kib), "steadyCpuPctOfCore": summary(usage),
        "firstPreparedMs": summary(row["preparedMs"] for row in starts),
        "firstStartedMs": summary(row["startedMs"] for row in starts),
        "firstRenderedMs": summary(row["renderedMs"] for row in starts),
        "skipPreparedMs": summary(row["preparedMs"] for row in pre if row["id"] > 1),
        "skipStartedMs": summary(row["startedMs"] for row in pre if row["id"] > 1),
        "bufferingRequestRate": stalled / len(playing) if playing else None,
        "bufferingObservedRequests": len(playing) or None,
        "firstRequests": starts, "lastProcessRequests": post,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--baseline")
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--out", type=Path, default=Path("out/playback.json"))
    parser.add_argument("--runs", type=int, default=30, help="manual skips per package")
    parser.add_argument("--starts", type=int, default=30, help="first play after fresh process launches")
    parser.add_argument("--settle", type=float, default=1.4)
    parser.add_argument("--samples", type=int, default=4, help="steady CPU sample intervals")
    parser.add_argument("--tap", nargs=2, type=int)
    parser.add_argument("--physical", action="store_true")
    args = parser.parse_args()
    packages = [p for p in (args.baseline, args.candidate) if p]
    if any(not re.fullmatch(r"studio\.flow\.music(?:\.preview\d+)?", p) for p in packages):
        parser.error("Only ShangyinMusic packages are supported.")
    if len(set(packages)) < len(packages) or min(args.starts, args.runs, args.samples) < 1:
        parser.error("Use distinct packages and positive sample counts.")
    if shell("getprop", "ro.kernel.qemu").strip() != "1" and not (args.physical and args.tap):
        parser.error("Use a test emulator or supply --physical and --tap X Y on a dedicated phone.")
    geometry = re.findall(r"(\d+)x(\d+)", shell("wm", "size"))
    if not geometry:
        parser.error("Cannot detect display size")
    w, h = map(int, geometry[-1])
    tap = args.tap or [round(w * 180 / 412), round(h * 245 / 892)]
    report = {"sdk": int(shell("getprop", "ro.build.version.sdk")), "size": [w, h],
              "timing": "Host input command to first visible PLAYING session with expected demo. Includes ADB and polling.",
              "buffering": "After start only, MediaPlayer events in latest process, last 128 requests. No baseline events in 0.9.7.",
              "results": []}
    for pkg in packages:
        try:
            result = sample(pkg, args, tap)
            report["results"].append(result)
            args.out.parent.mkdir(exist_ok=True, parents=True)
            args.out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
            print(json.dumps({k: v for k, v in result.items() if not isinstance(v, list)}), flush=True)
        finally:
            shell("am", "force-stop", pkg)
    if any(r["firstFailureRate"] or r["skipFailureRate"] or not r["burst20"]["stableFinalTrack"]
           for r in report["results"]):
        sys.exit("Playback failures detected. Check benchmark JSON.")


if __name__ == "__main__":
    main()
