#!/usr/bin/env bash
# PreToolUse hook for Bash: the deny rules in settings.json match a push that names
# main or a force option. A bare `git push` names neither, so this refuses it while
# main is checked out in the directory the push runs from: the `-C` path if the push
# names one, else the directory of a leading `cd`, else the shell's working directory.
# Worktrees on a feature branch can therefore push while the main checkout sits on main.
if ! command -v jq >/dev/null 2>&1; then
  echo "crypto-swap agent hooks need jq (https://jqlang.org); this hook did nothing." >&2
  exit 1
fi
input=$(cat)
command=$(jq -r '.tool_input.command // empty' <<<"$input")
cwd=$(jq -r '.cwd // empty' <<<"$input")
push='(^|[;&|[:space:]])git(([[:space:]]+-[cC][[:space:]]+[^[:space:]]+)|([[:space:]]+-[^[:space:]]+))*[[:space:]]+push([[:space:]]|$)'
if printf '%s' "$command" | grep -Eq "$push"; then
  dir=${cwd:-$CLAUDE_PROJECT_DIR}
  lead_cd=$(printf '%s' "$command" | sed -nE 's/^[[:space:]]*cd[[:space:]]+("([^"]+)"|([^[:space:];&|]+)).*/\2\3/p')
  [ -n "$lead_cd" ] && dir=$(cd "$dir" 2>/dev/null && cd "${lead_cd/#\~/$HOME}" 2>/dev/null && pwd)
  dash_c=$(printf '%s' "$command" | grep -Eo 'git[[:space:]]+-C[[:space:]]+("[^"]+"|[^[:space:]]+)[^;&|]*[[:space:]]push' | head -1 \
    | sed -E 's/^git[[:space:]]+-C[[:space:]]+("([^"]+)"|([^[:space:]]+)).*/\2\3/')
  [ -n "$dash_c" ] && dir=$(cd "${dir:-.}" 2>/dev/null && cd "${dash_c/#\~/$HOME}" 2>/dev/null && pwd)
  branch=$(git -C "${dir:-$CLAUDE_PROJECT_DIR}" rev-parse --abbrev-ref HEAD 2>/dev/null)
  # A directory that cannot be resolved, or detached HEAD on no branch, is judged by the main checkout.
  [ -z "$branch" ] && branch=$(git -C "$CLAUDE_PROJECT_DIR" rev-parse --abbrev-ref HEAD 2>/dev/null)
  if [ "$branch" = "main" ]; then
    jq -n '{hookSpecificOutput: {hookEventName: "PreToolUse", permissionDecision: "deny",
      permissionDecisionReason: "main is checked out where this push runs. Agents do not push to main: switch to a feature branch and open a pull request."}}'
  fi
fi
exit 0
