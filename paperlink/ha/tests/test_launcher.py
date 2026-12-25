"""Test lifecycle and HA vs standalone entrypoint with stub Java/nginx processes.

Run with python3 ha/tests/test_launcher.py (requires jq and bash).
"""
import json
import os
from pathlib import Path
import signal
import subprocess
import tempfile
import time
import unittest

LAUNCHER = Path(__file__).resolve().parents[1] / "run.sh"
STUB = r'''#!/usr/bin/env python3
import os
from pathlib import Path
import signal
import sys
import time

name = Path(sys.argv[0]).name
if name == "nginx" and "-t" in sys.argv:
    sys.exit(0)
folder = Path(os.environ["STUB_DIR"])
signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
(folder / (name + ".pid")).write_text(str(os.getpid()))
(folder / (name + ".host")).write_text(os.environ.get("OEPL_HTTP_HOST", ""))
if name == os.environ.get("STUB_FAIL"):
    time.sleep(0.35)
    sys.exit(7)
if os.environ.get("STUB_ONESHOT"):
    sys.exit(0)
while True:
    time.sleep(0.1)
'''

class LauncherTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for name in ("java", "nginx"):
            executable = self.root / name
            executable.write_text(STUB)
            executable.chmod(0o755)
        options = self.root / "options.json"
        options.write_text(json.dumps({
            "configuration_source": "home_assistant",
            "radio_profile": "conbee-ii",
            "channel": 25,
            "baudrate": 0,
            "rtscts": False,
            "xonxoff": False,
            "radio_enabled": False,
            "ap_mac": "0200000000000001",
            "enable_integration_api": False
        }))
        self.env = os.environ | {
            "PATH": f"{self.root}:{os.environ['PATH']}",
            "OEPL_HA_APP": "true",
            "OEPL_HA_OPTIONS_FILE": str(options),
            "STUB_DIR": str(self.root),
        }

    def wait_for(self, name):
        deadline = time.monotonic() + 5
        while not (self.root / name).exists() and time.monotonic() < deadline:
            time.sleep(0.05)
        self.assertTrue((self.root / name).exists(), name)

    def start(self, **extra):
        process = subprocess.Popen([str(LAUNCHER)], env=self.env | extra)
        def cleanup():
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=5)
        self.addCleanup(cleanup)
        return process

    def assert_gone(self, name):
        pid = int((self.root / (name + ".pid")).read_text())
        with self.assertRaises(ProcessLookupError):
            os.kill(pid, 0)

    def test_standalone_executes_java_only(self):
        process = self.start(OEPL_HA_APP="false", STUB_ONESHOT="1")
        self.assertEqual(0, process.wait(timeout=5))
        self.assertTrue((self.root / "java.pid").exists())
        self.assertFalse((self.root / "nginx.pid").exists())

    def test_sigterm_stops_both_and_java_is_loopback_only(self):
        process = self.start()
        self.wait_for("java.host")
        self.wait_for("nginx.pid")
        self.assertEqual("127.0.0.1", (self.root / "java.host").read_text())
        process.send_signal(signal.SIGTERM)
        self.assertEqual(0, process.wait(timeout=5))
        self.assert_gone("java")
        self.assert_gone("nginx")

    def test_crash_stops_peer_and_propagates_exit_status(self):
        process = self.start(STUB_FAIL="nginx")
        self.assertEqual(7, process.wait(timeout=5))
        self.assert_gone("java")
        self.assert_gone("nginx")

if __name__ == "__main__":
    unittest.main()
