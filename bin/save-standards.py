#!/usr/bin/env python3
"""Save the engineering standards as local Markdown for agents to read.

The standards are Claude Docs artifacts (docs/agents/harness.md, Standards). A Claude session
exports each one with the Claude Docs connector (format "markdown"); the export reaches the
session only as base64 inside the tool result, so this script reads the session's transcript
files and decodes every standards export it finds, keeping the newest revision of each.

    bin/save-standards.py <transcript .jsonl or saved tool-result file> [...]

The files go to docs/agents/standards/ in the main checkout, which git ignores. Worktrees share
that checkout's git directory, so every agent finds the copy at
"$(git rev-parse --path-format=absolute --git-common-dir)/../docs/agents/standards/".
"""

import base64
import datetime
import json
import pathlib
import re
import subprocess
import sys

# Export file name -> (local file, artifact link), as listed in docs/agents/harness.md.
STANDARDS = {
    "Engineering Standards.md": ("engineering-standards.md", "https://claude.ai/artifact/E71vc1FPGtD4c1MWkPy1Ef"),
    "Architecture Standards.md": ("architecture-standards.md", "https://claude.ai/artifact/5mwpdRjK5yjvdTnjgX74mE"),
    "Project Structure and Build Configuration.md": (
        "project-structure-and-build-configuration.md",
        "https://claude.ai/artifact/PHT21RnVf3UCc4NXuZQeR1",
    ),
    "Coding Standards.md": ("coding-standards.md", "https://claude.ai/artifact/3njNEGsu5wh6C72w3WUGoa"),
    "Testing Standards.md": ("testing-standards.md", "https://claude.ai/artifact/8vnrhprzF3QPsLDKuyeatr"),
}


# The Markdown export leaves each embedded diagram as "[embedded content: <name>]".
EMBED = re.compile(r"^(?:&#91;|\\?\[)embedded content: (?P<name>[^\]\\]*)\\?\]\s*$")


def point_at_diagrams(markdown, link):
    """Replace each diagram the export dropped with a pointer to the artifact section that holds it."""
    lines, section = [], "the top"
    for line in markdown.splitlines(keepends=True):
        heading = re.match(r"^#{1,6} (.+)$", line)
        if heading:
            section = f"section \"{heading.group(1).strip()}\""
        found = EMBED.match(line)
        if found:
            line = f"> Diagram not copied: {found.group('name').strip()}. See {section} of {link}.\n"
        lines.append(line)
    return "".join(lines)


def from_text(text):
    """Yield (rev, name, markdown bytes) when text holds one export result."""
    start = text.find('{"verdict"')
    if start < 0:
        return
    try:
        result, _ = json.JSONDecoder().raw_decode(text[start:])
    except json.JSONDecodeError:
        return
    data = result.get("data") or {}
    if data.get("format") == "markdown" and data.get("name") in STANDARDS and data.get("bytes_b64"):
        yield result.get("rev", 0), data["name"], base64.b64decode(data["bytes_b64"])


def exports(path):
    """Yield (rev, name, markdown bytes) for each standards export in a transcript (.jsonl), or in
    a tool result the client saved to a file because it was too large to show inline."""
    if not path.endswith(".jsonl"):
        # A saved tool result is a JSON array of content blocks.
        for block in json.load(open(path, encoding="utf-8")):
            if isinstance(block, dict):
                yield from from_text(block.get("text", ""))
        return
    for line in open(path, encoding="utf-8"):
        if "bytes_b64" not in line:
            continue
        content = (json.loads(line).get("message") or {}).get("content")
        for block in content if isinstance(content, list) else []:
            if not isinstance(block, dict) or block.get("type") != "tool_result":
                continue
            parts = block.get("content")
            texts = [p.get("text", "") for p in parts if isinstance(p, dict)] if isinstance(parts, list) else [parts or ""]
            for text in texts:
                yield from from_text(text)


def main(transcripts):
    common = subprocess.run(
        ["git", "rev-parse", "--path-format=absolute", "--git-common-dir"], capture_output=True, text=True, check=True
    ).stdout.strip()
    target = pathlib.Path(common).parent / "docs" / "agents" / "standards"
    target.mkdir(parents=True, exist_ok=True)

    newest = {}
    for transcript in transcripts:
        for rev, name, body in exports(transcript):
            if name not in newest or rev >= newest[name][0]:
                newest[name] = (rev, body)

    today = datetime.date.today().isoformat()
    for name, (rev, body) in sorted(newest.items()):
        local, link = STANDARDS[name]
        header = f"<!-- Copied from {link} (revision {rev}) on {today} by bin/save-standards.py. Edit the artifact, not this file. -->\n\n"
        (target / local).write_text(header + point_at_diagrams(body.decode("utf-8"), link), encoding="utf-8")
        print(f"{local}: revision {rev}, {len(body)} bytes")

    missing = sorted(set(STANDARDS) - set(newest))
    if missing:
        print("not found in the transcripts: " + ", ".join(missing), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__, file=sys.stderr)
        sys.exit(2)
    sys.exit(main(sys.argv[1:]))
