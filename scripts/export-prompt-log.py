#!/usr/bin/env python3
"""Automated transcript-to-markdown prompt logger for TripPulse."""

import argparse
import json
import re
from datetime import datetime, timezone
from pathlib import Path

USER_REQUEST_RE = re.compile(r"<USER_REQUEST>(.*?)</USER_REQUEST>", re.DOTALL)
STRIP_TAGS_RE = re.compile(
    r"<(?:ADDITIONAL_METADATA|USER_SETTINGS_CHANGE)>.*?</(?:ADDITIONAL_METADATA|USER_SETTINGS_CHANGE)>",
    re.DOTALL,
)
MILESTONE_RE = re.compile(
    r"^\s*(?:\[?\s*(?:MID\s*[:\-–—]\s*|M)(\d+(?:\.\d+[a-z]?)?)\s*\]?)\s*[:\-–—]?\s*",
    re.IGNORECASE,
)
FENCED_4_RE = re.compile(r"````.*?````", re.DOTALL)
FENCED_3_RE = re.compile(r"```.*?```", re.DOTALL)
INLINE_CODE_RE = re.compile(r"`[^`\n]+`")


def extract_prompt(content: str) -> str:
    """Extract user prompt from <USER_REQUEST> tags or stripped raw content."""
    if not content:
        return ""
    match = USER_REQUEST_RE.search(content)
    if match:
        return match.group(1).strip()
    cleaned = STRIP_TAGS_RE.sub("", content)
    return cleaned.strip()


def detect_milestone(prompt: str, current_mid: str) -> tuple[str, str]:
    """Detect explicit M<id> prefix at start of prompt; otherwise reuse current_mid."""
    match = MILESTONE_RE.match(prompt)
    if match:
        return match.group(1), prompt
    return current_mid, prompt


def milestone_filename(mid: str) -> str:
    """Route Milestone ID (e.g. '1.2') to core milestone file ('M1.md')."""
    core = mid.split(".", 1)[0]
    return f"M{core}.md"


def format_timestamp(iso_str: str, target_tz=None) -> str:
    """Convert ISO-8601 timestamp to 'YYYY-MM-DD HH:mm:ss ±HH:MM' in local/target tz."""
    normalized = iso_str.strip()
    if normalized.endswith("Z"):
        normalized = normalized[:-1] + "+00:00"
    dt = datetime.fromisoformat(normalized)
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    local_dt = dt.astimezone(target_tz) if target_tz is not None else dt.astimezone()
    offset = local_dt.strftime("%z")
    offset_with_colon = f"{offset[:3]}:{offset[3:]}" if len(offset) == 5 else "+00:00"
    return f"{local_dt.strftime('%Y-%m-%d %H:%M:%S')} {offset_with_colon}"


def mask_code(text: str) -> str:
    """Replace fenced and inline code blocks with literal ##CODE##."""
    masked = FENCED_4_RE.sub("##CODE##", text)
    masked = FENCED_3_RE.sub("##CODE##", masked)
    masked = INLINE_CODE_RE.sub("##CODE##", masked)
    return masked


def pair_turns(events: list[dict], default_mid: str, since_step: int = 0) -> list[dict]:
    """Pair USER_INPUT events with subsequent non-empty PLANNER_RESPONSE content."""
    turns: list[dict] = []
    active_mid = default_mid
    pending_user: dict | None = None
    responses: list[str] = []

    def flush_pending():
        if pending_user is not None and responses:
            step_idx = pending_user.get("step_index", 0)
            if step_idx >= since_step:
                turns.append(
                    {
                        "created_at": pending_user["created_at"],
                        "mid": pending_user["mid"],
                        "prompt": pending_user["prompt"],
                        "output": "\n\n".join(responses),
                    }
                )

    for event in events:
        etype = event.get("type")
        if etype == "USER_INPUT":
            flush_pending()
            pending_user = None
            responses = []

            raw_content = event.get("content")
            if not raw_content:
                continue
            prompt = extract_prompt(raw_content)
            if not prompt:
                continue
            active_mid, prompt = detect_milestone(prompt, active_mid)
            pending_user = {
                "step_index": event.get("step_index", 0),
                "created_at": event.get("created_at", ""),
                "mid": active_mid,
                "prompt": prompt,
            }
        elif etype == "PLANNER_RESPONSE" and pending_user is not None:
            resp_content = event.get("content")
            if isinstance(resp_content, str) and resp_content.strip():
                responses.append(resp_content.strip())

    flush_pending()
    return turns


def export_transcript(
    transcript_path: Path,
    out_dir: Path,
    default_mid: str = "1.0",
    since_step: int = 0,
    target_tz=None,
) -> dict[str, int]:
    """Read transcript JSONL and append deduplicated entries to docs/milestones/M<core>.md."""
    events: list[dict] = []
    with transcript_path.open("r", encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            events.append(json.loads(line))

    turns = pair_turns(events, default_mid=default_mid, since_step=since_step)
    out_dir.mkdir(parents=True, exist_ok=True)

    counts: dict[str, int] = {}
    file_cache: dict[Path, str] = {}

    for turn in turns:
        ts = format_timestamp(turn["created_at"], target_tz=target_tz)
        masked_prompt = mask_code(turn["prompt"])
        masked_output = mask_code(turn["output"])
        prefix = f"[{ts}] MID: ##{turn['mid']}##, Prompt: ##{masked_prompt}##"
        entry = f"{prefix}, Output: ##{masked_output}##\n"

        target_file = out_dir / milestone_filename(turn["mid"])
        if target_file not in file_cache:
            file_cache[target_file] = (
                target_file.read_text(encoding="utf-8") if target_file.exists() else ""
            )

        if prefix in file_cache[target_file]:
            continue

        needs_newline = bool(file_cache[target_file]) and not file_cache[target_file].endswith("\n")
        with target_file.open("a", encoding="utf-8") as out_fh:
            if needs_newline:
                out_fh.write("\n")
            out_fh.write(entry)

        file_cache[target_file] += ("\n" if needs_newline else "") + entry
        counts[target_file.name] = counts.get(target_file.name, 0) + 1

    return counts


def main() -> int:
    parser = argparse.ArgumentParser(description="Export Antigravity transcript to milestone prompt logs.")
    parser.add_argument("--transcript", required=True, help="Path to transcript_full.jsonl or transcript.jsonl")
    parser.add_argument("--out-dir", default="docs/milestones", help="Output directory (default: docs/milestones)")
    parser.add_argument("--default-mid", default="1.0", help="Fallback Milestone ID (default: 1.0)")
    parser.add_argument("--since-step", type=int, default=0, help="Minimum step_index to export (default: 0)")
    args = parser.parse_args()

    counts = export_transcript(
        transcript_path=Path(args.transcript),
        out_dir=Path(args.out_dir),
        default_mid=args.default_mid,
        since_step=args.since_step,
    )
    print(f"Exported entries: {counts}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
