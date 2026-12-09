"""Offline unit tests for scripts/demo-checkin1.sh (zero live network calls)."""

import os
import subprocess
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
DEMO_SCRIPT = REPO_ROOT / "scripts" / "demo-checkin1.sh"


class TestDemoCheckin1(unittest.TestCase):
    def test_script_exists_and_is_executable(self):
        self.assertTrue(DEMO_SCRIPT.exists(), f"Missing {DEMO_SCRIPT}")
        self.assertTrue(
            os.access(DEMO_SCRIPT, os.X_OK),
            f"{DEMO_SCRIPT} must be executable (chmod +x)",
        )

    def test_bash_syntax_valid(self):
        proc = subprocess.run(
            ["bash", "-n", str(DEMO_SCRIPT)],
            capture_output=True,
            text=True,
            check=False,
        )
        self.assertEqual(proc.returncode, 0, f"bash -n failed: {proc.stderr}")

    def test_dry_run_prints_all_four_steps_without_network(self):
        proc = subprocess.run(
            ["bash", str(DEMO_SCRIPT), "--dry-run", "--date", "2026-12-10"],
            capture_output=True,
            text=True,
            cwd=str(REPO_ROOT),
            check=False,
        )
        self.assertEqual(proc.returncode, 0, f"dry-run failed: {proc.stderr}")
        out = proc.stdout

        # Step 1: Transit
        self.assertIn("api.transitous.org", out)
        self.assertIn("Hildesheim Hbf", out)
        self.assertIn("Goslar", out)
        self.assertIn("v6.db.transport.rest", out)
        self.assertIn("NXDOMAIN", out)

        # Step 2: Weather
        self.assertIn("api.open-meteo.com", out)
        self.assertIn("geocoding-api.open-meteo.com", out)

        # Step 3: POIs & Wikimedia User-Agent Quirk
        self.assertIn("de.wikipedia.org", out)
        self.assertIn("403", out)
        self.assertIn("200", out)
        self.assertIn("User-Agent", out)

        # Step 4: Unified Spike Runner
        self.assertIn("verify_external_apis.py", out)
        self.assertIn("2026-12-10", out)


if __name__ == "__main__":
    unittest.main()
