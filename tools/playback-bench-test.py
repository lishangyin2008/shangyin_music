"""Host-only checks for playback-bench.py. Fake dumpsys data is never a device result."""
import importlib.util
from pathlib import Path
from types import SimpleNamespace
import json
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("bench", Path(__file__).with_name("playback-bench.py"))
bench = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bench)

PKG = "studio.flow.music"
CANDIDATE = PKG + ".preview098"


def block(package, index, state):
    return f"""
   package={package}
   state=PlaybackState {{state={state}, position=40, buffered position=0}}
   metadata: size=4, description={bench.DEMOS[index]}, Artist, null
"""


def row(idx):
    return (f"    FlowPlayback id={idx} requested=3 actual=3 source=LOCAL "
            "attempts=1 resolvedMs=3 dataMs=3 preparedMs=35 startedMs=40 "
            "renderedMs=-1 stalls=0 stalledMs=0 endMs=-1 cacheBytes=-1 "
            "networkBytes=-1 retries=-1 state=PLAYING_OR_PAUSED")


class ScriptTest(unittest.TestCase):
    def test_sessions(self):
        text = block(CANDIDATE, 0, "BUFFERING(6)") + block(PKG, 1, "3")
        self.assertEqual(bench.session(text, PKG), (1, 3))
        self.assertEqual(bench.session(text, CANDIDATE), (0, 6))
        self.assertEqual(bench.session(block(CANDIDATE, 2, "3"), PKG), (None, None))
        self.assertEqual(bench.session(block(PKG, 0, "3").replace("海风来信", "private"), PKG), (None, None))

    def test_metrics(self):
        rows = bench.read_metrics("\n".join([
            "private", row(4) + " session=private", row(5), "FlowDiagnostics v1",
            "FlowDiagnostic site=PLAYER reason=DECODE count=1 lastSec=3"
        ]))
        self.assertEqual(len(rows), 2)
        self.assertIsNone(rows[0]["renderedMs"])
        self.assertEqual(rows[1]["id"], 5)
        self.assertNotIn("private", json.dumps(rows))
        self.assertEqual(bench.read_metrics("unknown command"), [])

    def test_cpu_pss(self):
        self.assertEqual(bench.pss("  TOTAL 23067 3456 5"), 23067)
        self.assertEqual(bench.pss(" TOTAL PSS:  23353 TOTAL RSS: 77944"), 23353)
        header = " PID USER S %CPU %MEM ARGS\n"
        first = header + " 348 user R 100 12 com.xyz\n"
        self.assertIsNone(bench.cpu(first, "348"))
        self.assertEqual(bench.cpu(first + header + "348 user R 35.1 5 com.xyz", "348"), 35.1)
        grouped = " PID USER S[%CPU] %MEM ARGS\n348 user R 13.5 5 com.xyz\n"
        self.assertEqual(bench.cpu(grouped * 2, "348"), 13.5)
        self.assertIsNone(bench.pss("No process found"))
        self.assertEqual(bench.summary([None, 2, 3]), {"n": 2, "p50": 2.5, "p95": 3})
        self.assertIsNone(bench.summary([])["p50"])

    def test_simulated_driver(self):
        # ADB is replaced with an isolated fixture. A failed key burst must
        # register as a failure even if the final track happens to match.
        for pkg, drop in [(PKG, 0), (CANDIDATE, 0), (CANDIDATE, 4)]:
            index = requests = 0

            def fixture(*cmd):
                nonlocal index, requests
                if cmd[:2] == ("dumpsys", "package"):
                    return "versionName=0.9.7\n"
                if cmd[:2] == ("dumpsys", "window"):
                    return "mCurrentFocus=Window{abc u0 " + pkg + "/studio.flow.Main}"
                if cmd[:2] == ("dumpsys", "media_session"):
                    return block(pkg, index, "3")
                if cmd[:2] == ("dumpsys", "activity"):
                    return "\n".join(row(i + 1) for i in range(requests)) if pkg == CANDIDATE else ""
                if cmd[:2] == ("input", "tap"):
                    index, requests = 0, 1
                if cmd[:2] == ("input", "keyevent"):
                    for key in cmd[2 + (drop if len(cmd) > 3 else 0):]:
                        index = (index + (1 if key == 87 else -1)) % 4
                        requests += 1
                if cmd[0] == "pidof":
                    return "510"
                return ""

            args = SimpleNamespace(starts=3, runs=30, samples=2, settle=0)
            with patch.object(bench, "shell", fixture), patch.object(bench.time, "sleep"):
                report = bench.sample(pkg, args, (180, 245))
            self.assertEqual(report["burst20"]["stableFinalTrack"], drop == 0)
            self.assertEqual(report["skipSessionMs"]["n"], 30)
            self.assertEqual(report["firstRenderedMs"]["n"], 0)
            self.assertEqual(report["skipPreparedMs"]["n"], 30 if pkg == CANDIDATE else 0)
            self.assertEqual(report["bufferingRequestRate"], 0 if pkg == CANDIDATE else None)
            self.assertFalse(any(s in str(report) for s in bench.DEMOS))


if __name__ == "__main__":
    unittest.main()
