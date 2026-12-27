#!/usr/bin/env python3
"""Documentation & OpenAPI contract sync tests for TripPulse.

Stdlib only (no PyYAML): the CI job `scripts-and-docs` runs
`python3 -m unittest discover -s scripts -p "test_*.py" -v` without
installing third-party packages.
"""

import re
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
DOCS = REPO_ROOT / "docs"
MILESTONES = DOCS / "milestones"
SPECS = REPO_ROOT / "specs"

ENTRY_HEADER_RE = re.compile(
    r"^\[(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2} [+-]\d{2}:\d{2})\] MID: ##(2\.\d+)##, Prompt: ##",
    re.MULTILINE,
)
GOOGLE_KEY_RE = re.compile(r"AIza[0-9A-Za-z\-_]{15,}")
PATH_RE = re.compile(r"^  (/api/v1/[^:\s]+):\s*$")
VERB_RE = re.compile(r"^    (get|post|put|delete|patch):\s*$")


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def parse_openapi_endpoints(yaml_text: str) -> set[tuple[str, str]]:
    """Extract (VERB, path) pairs from a top-level OpenAPI paths block.

    Deliberately parser-free (stdlib only). Relies on the two-space path
    indentation and four-space verb indentation used across `specs/*.yaml`.
    """
    endpoints: set[tuple[str, str]] = set()
    current_path: str | None = None
    for line in yaml_text.splitlines():
        path_match = PATH_RE.match(line)
        if path_match:
            current_path = path_match.group(1)
            continue
        verb_match = VERB_RE.match(line)
        if verb_match and current_path is not None:
            endpoints.add((verb_match.group(1).upper(), current_path))
        elif line and not line.startswith(" "):
            current_path = None
    return endpoints


class M2PromptLogTests(unittest.TestCase):
    def test_m2_prompt_log_chronological_mids_and_masked(self):
        m2_path = MILESTONES / "M2.md"
        self.assertTrue(m2_path.exists(), "docs/milestones/M2.md must exist")
        text = read(m2_path)

        self.assertNotIn("`", text, "M2.md must contain zero unmasked backticks")
        self.assertIsNone(
            GOOGLE_KEY_RE.search(text),
            "M2.md must not leak raw Google/OpenAI API keys",
        )

        matches = ENTRY_HEADER_RE.findall(text)
        self.assertGreaterEqual(
            len(matches), 50, f"expected >= 50 M2 entries, found {len(matches)}"
        )

        mids = {mid for _, mid in matches}
        for expected in ("2.0", "2.1", "2.2"):
            self.assertIn(expected, mids, f"M2.md must contain MID {expected}")

        timestamps = [ts for ts, _ in matches]
        self.assertEqual(
            timestamps,
            sorted(timestamps),
            "M2.md entry timestamps must be monotonically non-decreasing",
        )

        lowered = text.lower()
        for marker in (
            "prompt: ##okay dont put this in the prompt log",
            "prompt: ##dont put this in prompt log",
        ):
            self.assertNotIn(marker, lowered, f"opt-out prompt leaked into M2.md: {marker}")


class ProjectDocumentationTests(unittest.TestCase):
    def setUp(self):
        self.path = DOCS / "PROJECT_DOCUMENTATION.md"
        self.assertTrue(self.path.exists(), "docs/PROJECT_DOCUMENTATION.md must exist")
        self.text = read(self.path)

    def test_project_documentation_student_info_and_eu_scope(self):
        self.assertIn("Son Thien Nguyen", self.text)
        self.assertIn("1751364", self.text)
        self.assertNotIn("[Your Name]", self.text)
        self.assertNotIn("[Your Student ID Number]", self.text)

        section_1 = self.text.split("# 2. System Architecture Diagram", 1)[0]
        for token in ("Europe", "European"):
            self.assertIn(token, section_1, "Section 1 must describe the EU-wide scope")

        for token in ("WALK_TRANSIT", "BIKE_TRANSIT", "CAR_TRANSIT", "REGIONAL_ONLY"):
            self.assertIn(token, section_1)
        self.assertRegex(section_1, r"(?i)nager")
        self.assertRegex(section_1, r"(?i)spot story")

        reflection = self.text.split("# 4. AI / API Reflection Report", 1)[-1]
        self.assertIn("# 5. Lessons Learned", self.text)
        for token in ("Transitous", "v6.db.transport.rest", "User-Agent", "placeId"):
            self.assertIn(token, reflection, f"Section 4/5 must mention {token}")

    def test_project_documentation_matches_all_openapi_endpoints_and_external_apis(self):
        expected: set[tuple[str, str]] = set()
        for spec_name in (
            "api-gateway.yaml",
            "mobility-service.yaml",
            "context-service.yaml",
            "itinerary-ai-service.yaml",
        ):
            expected |= parse_openapi_endpoints(read(SPECS / spec_name))

        self.assertNotEmpty(expected)
        for verb, path in sorted(expected):
            self.assertIn(
                path,
                self.text,
                f"{verb} {path} missing from PROJECT_DOCUMENTATION.md",
            )

        for token in (
            "POST /api/v1/trips/refine",
            "POST /api/v1/trips/save",
            "GET /api/v1/trips/code/{shortCode}",
            "DELETE /api/v1/trips/{tripId}",
            "POST /api/v1/itineraries/save",
            "GET /api/v1/itineraries/code/{shortCode}",
            "DELETE /api/v1/itineraries/{tripId}",
        ):
            self.assertIn(token, self.text, f"missing explicit endpoint {token}")

        self.assertIn("date.nager.at", self.text)
        self.assertIn("PublicHolidays", self.text)
        self.assertIn("date.nager.at", read(DOCS / "ARCHITECTURE.md"))

    # -- tiny stdlib-friendly helpers -------------------------------------
    def assertNotEmpty(self, container):
        self.assertTrue(container, "expected non-empty collection")

    def assertTrue(self, condition, msg=None):
        if not condition:
            self.fail(msg or "condition was false")


class EndOfMilestoneGateTests(unittest.TestCase):
    def test_end_of_milestone_gate_present_in_agents_and_progress(self):
        gate = "End-of-Milestone Documentation & Prompt-Log Gate"
        for rel in ("AGENTS.md", "docs/PROGRESS.md"):
            text = read(REPO_ROOT / rel)
            self.assertIn(gate, text, f"{rel} must contain the mandatory doc gate")
            for token in (
                "docs/PROJECT_DOCUMENTATION.md",
                "docs/ARCHITECTURE.md",
                "scripts/export-prompt-log.py",
            ):
                self.assertIn(token, text, f"{rel} gate must reference {token}")
            self.assertRegex(text, r"specs/\*\.yaml", f"{rel} gate must reference specs/*.yaml")


if __name__ == "__main__":
    unittest.main()
