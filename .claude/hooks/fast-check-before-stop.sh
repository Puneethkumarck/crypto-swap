#!/usr/bin/env bash
# Stop hook: a turn does not end while `make fast` fails. The failure goes back to the
# agent once; if the agent stops again the turn ends, so a broken environment cannot
# trap it (stop_hook_active is true on that second stop).
if ! command -v jq >/dev/null 2>&1; then
  echo "crypto-swap agent hooks need jq (https://jqlang.org); this hook did nothing." >&2
  exit 1
fi
input=$(cat)
if [ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false')" = "true" ]; then
  exit 0
fi

cd "$CLAUDE_PROJECT_DIR" || exit 0

# A Gradle build is already running in this checkout, or in the worktree the session works in
# (a background `make check`, a test run): a second one races it for the same build
# directories and breaks both (docs/agents/learnings.md). The hook then runs nothing and says so.
session_root=$(git -C "$(printf '%s' "$input" | jq -r '.cwd // "."')" rev-parse --show-toplevel 2>/dev/null || true)
for pid in $(pgrep -f gradle-wrapper.jar 2>/dev/null); do
  running=$(ps -o command= -p "$pid" 2>/dev/null || true)
  for root in "$(pwd -P)" "$session_root"; do
    [ -n "$root" ] || continue
    case "$running" in
      *"-jar $root/gradle/wrapper/gradle-wrapper.jar"*)
        jq -n --arg pid "$pid" '{systemMessage: ("make fast skipped: Gradle build " + $pid + " is running in this checkout.")}'
        exit 0
        ;;
    esac
  done
done

if output=$(make fast 2>&1); then
  exit 0
fi

# The failure summary, without Gradle's task progress lines.
summary=$(printf '%s\n' "$output" | grep -v -e '^> Task .*[A-Za-z]$' -e 'UP-TO-DATE$' -e 'NO-SOURCE$' -e '^WARNING' -e '^$' | tail -n 80)
jq -n --arg summary "$summary" \
  '{decision: "block", reason: ("`make fast` fails. Fix it before ending the turn, or say why it cannot be fixed.\n\n" + $summary)}'
