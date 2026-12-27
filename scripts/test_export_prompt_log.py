import importlib.util
import json
import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path


def load_exporter():
    script_path = Path(__file__).resolve().parent / "export-prompt-log.py"
    spec = importlib.util.spec_from_file_location("export_prompt_log", script_path)
    if spec is None or spec.loader is None:
        raise ImportError(f"Cannot load {script_path}")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


class TestExportPromptLog(unittest.TestCase):
    def setUp(self):
        self.mod = load_exporter()

    def test_mask_code_fenced_inline_and_plain_text(self):
        raw = (
            "Here is a config:\n"
            "```yaml\n"
            "server:\n"
            "  port: 8080\n"
            "```\n"
            "And a nested markdown block:\n"
            "````markdown\n"
            "```bash\n"
            "echo hi\n"
            "```\n"
            "````\n"
            "Use `mvn test` to run tests, keep plain text intact."
        )
        expected = (
            "Here is a config:\n"
            "##CODE##\n"
            "And a nested markdown block:\n"
            "##CODE##\n"
            "Use ##CODE## to run tests, keep plain text intact."
        )
        self.assertEqual(self.mod.mask_code(raw), expected)

    def test_extract_user_request_ignores_metadata_and_settings(self):
        content = (
            "<USER_REQUEST>\n"
            "  Build the gateway service.\n"
            "</USER_REQUEST>\n"
            "<ADDITIONAL_METADATA>\n"
            "The current local time is: 2026-12-09T17:51:28+01:00.\n"
            "</ADDITIONAL_METADATA>\n"
            "<USER_SETTINGS_CHANGE>\n"
            "Model Selection changed.\n"
            "</USER_SETTINGS_CHANGE>"
        )
        self.assertEqual(self.mod.extract_prompt(content), "Build the gateway service.")
        self.assertEqual(self.mod.extract_prompt("  Plain prompt  "), "Plain prompt")

    def test_milestone_id_detection_and_core_file_routing(self):
        mid1, prompt1 = self.mod.detect_milestone("M1.0: Initialize repo", "0.9")
        self.assertEqual(mid1, "1.0")
        self.assertEqual(prompt1, "M1.0: Initialize repo")

        mid2, _ = self.mod.detect_milestone("[M2.1] - Add OpenAPI specs", mid1)
        self.assertEqual(mid2, "2.1")

        mid_explicit, _ = self.mod.detect_milestone("MID: 2.2 — Sync docs before M3.0a", mid2)
        self.assertEqual(mid_explicit, "2.2")

        mid_sub, _ = self.mod.detect_milestone("M3.0a: Audit Bean Validation", mid_explicit)
        self.assertEqual(mid_sub, "3.0a")
        self.assertEqual(self.mod.milestone_filename("3.0a"), "M3.md")

        mid3, _ = self.mod.detect_milestone("Continue with tests", mid2)
        self.assertEqual(mid3, "2.1")

        self.assertEqual(self.mod.milestone_filename("1.2"), "M1.md")
        self.assertEqual(self.mod.milestone_filename("2.0"), "M2.md")

    def test_format_timestamp_with_colon_offset(self):
        cet = timezone(timedelta(hours=1))
        formatted = self.mod.format_timestamp("2026-12-09T16:50:07Z", target_tz=cet)
        self.assertEqual(formatted, "2026-12-09 17:50:07 +01:00")

        # Also verify default local timezone produces ±HH:MM format with colon
        local_formatted = self.mod.format_timestamp("2026-12-09T16:50:07Z")
        self.assertRegex(local_formatted, r"^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2} [+-]\d{2}:\d{2}$")

    def test_pair_turns_skips_superseded_and_joins_multi_responses(self):
        events = [
            {"step_index": 0, "type": "USER_INPUT", "created_at": "2026-12-09T10:00:00Z", "content": "<USER_REQUEST>Superseded prompt</USER_REQUEST>"},
            {"step_index": 1, "type": "USER_INPUT", "created_at": "2026-12-09T10:01:00Z", "content": "<USER_REQUEST>M1.0: Real prompt</USER_REQUEST>"},
            {"step_index": 2, "type": "PLANNER_RESPONSE", "created_at": "2026-12-09T10:01:05Z", "content": ""},
            {"step_index": 3, "type": "PLANNER_RESPONSE", "created_at": "2026-12-09T10:01:10Z", "content": "Part one."},
            {"step_index": 4, "type": "PLANNER_RESPONSE", "created_at": "2026-12-09T10:01:20Z", "content": "Part two."},
            {"step_index": 5, "type": "USER_INPUT", "created_at": "2026-12-09T10:02:00Z", "content": "<USER_REQUEST>In-progress prompt</USER_REQUEST>"},
        ]
        turns = self.mod.pair_turns(events, default_mid="1.0", since_step=0)
        self.assertEqual(len(turns), 1)
        self.assertEqual(turns[0]["mid"], "1.0")
        self.assertEqual(turns[0]["prompt"], "M1.0: Real prompt")
        self.assertEqual(turns[0]["output"], "Part one.\n\nPart two.")

    def test_idempotent_append_preserves_existing_and_deduplicates(self):
        cet = timezone(timedelta(hours=1))
        events = [
            {"step_index": 0, "type": "USER_INPUT", "created_at": "2026-12-09T16:50:07Z", "content": "<USER_REQUEST>M1.2: Check `foo`</USER_REQUEST>"},
            {"step_index": 1, "type": "PLANNER_RESPONSE", "created_at": "2026-12-09T16:50:10Z", "content": "Checked ```python\nx = 1\n``` done."},
        ]
        with tempfile.TemporaryDirectory() as tmpdir:
            tmp_path = Path(tmpdir)
            transcript = tmp_path / "transcript.jsonl"
            out_dir = tmp_path / "milestones"
            out_dir.mkdir()

            m1_file = out_dir / "M1.md"
            existing_line = "[2026-12-08 10:00:00 +01:00] MID: ##1.0##, Prompt: ##Pre-existing##, Output: ##Kept##\n"
            m1_file.write_text(existing_line, encoding="utf-8")

            transcript.write_text("\n".join(json.dumps(e) for e in events) + "\n", encoding="utf-8")

            self.mod.export_transcript(transcript, out_dir, default_mid="1.0", since_step=0, target_tz=cet)
            first_content = m1_file.read_text(encoding="utf-8")
            self.assertIn(existing_line.strip(), first_content)
            expected_entry = (
                "[2026-12-09 17:50:07 +01:00] MID: ##1.2##, "
                "Prompt: ##M1.2: Check ##CODE####, "
                "Output: ##Checked ##CODE## done.##"
            )
            self.assertEqual(first_content.count(expected_entry), 1)

            # Second run must not duplicate or delete
            self.mod.export_transcript(transcript, out_dir, default_mid="1.0", since_step=0, target_tz=cet)
            second_content = m1_file.read_text(encoding="utf-8")
            self.assertEqual(first_content, second_content)


if __name__ == "__main__":
    unittest.main()
