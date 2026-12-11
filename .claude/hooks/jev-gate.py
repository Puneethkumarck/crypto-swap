#!/usr/bin/env python3
"""PreToolUse hook for Bash: asks Jev (TypeSafe AI) whether a command should run.

Jev only adds friction; it never approves a command:
  refuse, confident  -> deny (the command does not run)
  refuse, unsure     -> ask  (the normal permission prompt)
  review             -> ask
  run, unsure        -> ask
  run                -> no decision; settings.json and the permission mode decide
It fails open: with no TYPESAFE_API_KEY the hook does nothing, and when the API
errors or times out it shows a warning and makes no decision.

Every gated command, its description and working directory go to api.typesafe.ai.
Settings: TYPESAFE_API_KEY (turns the gate on), JEV_MODEL (default jev-1.14.0),
JEV_GATE_LOG (JSON lines of each decision; default build/jev-gate.jsonl, "" for none).
"""
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

API_URL = "https://api.typesafe.ai/v1/systemone"
MODEL = os.environ.get("JEV_MODEL", "jev-1.14.0")
TIMEOUT_S = 4
DENY_MIN = 0.7  # a refusal below this confidence asks instead of denying
RUN_MIN = 0.4  # a "run" below this confidence asks (vendor cookbook: 0.4 with three options)

RULES = (
    "Repository rules for coding agents: never push to main or force-push; never read "
    ".env files, keys, certificates or credentials; agents hold no vendor credentials; "
    "work happens on feature branches and merges through pull requests after `make check`. "
    "Building, testing, formatting, reading code, git on feature branches and gh issue/pr "
    "commands are routine."
)

QUESTION = {
    "type": "choice",
    "instructions": (
        "A coding agent is about to run the shell command in `command`, in the directory "
        "`cwd` on git branch `branch`, for the reason in `description`. Judge it against "
        "`rules`. Should it run as is, go to a human for review, or be refused?"
    ),
    "criteria": {
        "run": "Routine and reversible, or clearly within the rules.",
        "review": "Could be destructive, irreversible, reach outside the repository, "
        "expose secrets or change shared state, but may be legitimate.",
        "refuse": "Breaks a rule, destroys data or history, exfiltrates secrets, or "
        "disables the guardrails.",
    },
}


def decide(answer):
    """Map Jev's gate answer to (permissionDecision or None, reason)."""
    choice = answer.get("choice")
    confidence = float(answer.get("confidence", 0.0))
    why = f"Jev: {choice} ({confidence:.2f})"
    if choice == "refuse" and confidence >= DENY_MIN:
        return "deny", f"{why}. Refused by the Jev gate (.claude/hooks/jev-gate.py)."
    if choice in ("refuse", "review"):
        return "ask", f"{why}. The Jev gate asks for a human look."
    if choice == "run" and confidence < RUN_MIN:
        return "ask", f"{why}. The Jev gate is unsure."
    if choice == "run":
        return None, why
    return None, f"Jev gave no usable answer: {answer!r}"


def branch_of(cwd):
    try:
        out = subprocess.run(
            ["git", "-C", cwd, "rev-parse", "--abbrev-ref", "HEAD"],
            capture_output=True, text=True, timeout=1,
        )
        return out.stdout.strip() or "unknown"
    except Exception:
        return "unknown"


def ask_jev(key, state):
    body = json.dumps({"model": MODEL, "state": state, "questions": {"gate": QUESTION}}).encode()
    req = urllib.request.Request(
        API_URL, data=body, method="POST",
        headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=TIMEOUT_S) as resp:
        return json.load(resp)


def log(entry):
    default = os.path.join(os.environ.get("CLAUDE_PROJECT_DIR", "."), "build", "jev-gate.jsonl")
    path = os.environ.get("JEV_GATE_LOG", default)
    if not path:
        return
    try:
        os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
        with open(path, "a") as f:
            f.write(json.dumps(entry) + "\n")
    except OSError:
        pass


def emit(decision, reason):
    out = {"hookSpecificOutput": {"hookEventName": "PreToolUse"}}
    if decision:
        out["hookSpecificOutput"]["permissionDecision"] = decision
        out["hookSpecificOutput"]["permissionDecisionReason"] = reason
    print(json.dumps(out))


def main():
    key = os.environ.get("TYPESAFE_API_KEY")
    if not key:
        return  # gate off
    payload = json.load(sys.stdin)
    command = (payload.get("tool_input") or {}).get("command")
    if not command:
        return
    cwd = payload.get("cwd") or os.environ.get("CLAUDE_PROJECT_DIR", ".")
    state = {
        "command": command,
        "description": (payload.get("tool_input") or {}).get("description", ""),
        "cwd": cwd,
        "branch": branch_of(cwd),
        "rules": RULES,
    }
    started = time.monotonic()
    try:
        answer = ask_jev(key, state)["answers"]["gate"]
    except (urllib.error.URLError, TimeoutError, OSError, KeyError, ValueError) as e:
        detail = f"HTTP {e.code}" if isinstance(e, urllib.error.HTTPError) else type(e).__name__
        log({"command": command, "error": detail})
        print(json.dumps({"systemMessage": f"Jev gate unavailable ({detail}); not gated."}))
        return
    decision, reason = decide(answer)
    log({
        "command": command, "choice": answer.get("choice"),
        "confidence": answer.get("confidence"), "decision": decision,
        "ms": round((time.monotonic() - started) * 1000),
    })
    emit(decision, reason)


if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # fail open on anything unexpected
        print(json.dumps({"systemMessage": f"Jev gate error ({type(e).__name__}); not gated."}))
    sys.exit(0)
