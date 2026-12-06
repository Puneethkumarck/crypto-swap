#!/usr/bin/env bash
# Times the steps of one /issue-to-pr run, for the run log artifact.
#   step-log.sh <issue> <step>   the step starts now: pick, propose, apply, review,
#                                learnings, archive, gate or merge
#   step-log.sh <issue> stop     work stops now (the run ends, hands off, or waits for a human)
#   step-log.sh <issue> resume   a new session takes the issue up; the time since the last mark,
#                                when the session before it ended without `stop`, counts for no step
#   step-log.sh <issue> report   minutes per step and in total, as JSON
# The marks are kept in the git directory, which every worktree shares and no commit holds.
# Time between a `stop` and the next mark counts for no step.
set -euo pipefail
issue=${1:?issue number}; mark=${2:?step, stop, resume or report}
[[ $issue =~ ^[0-9]+$ ]] || { echo "the issue must be a number: $issue" >&2; exit 1; }
log="$(git rev-parse --path-format=absolute --git-common-dir)/issue-to-pr/$issue.log"
case "$mark" in
  pick | propose | apply | review | learnings | archive | gate | merge | stop | resume)
    mkdir -p "$(dirname "$log")"
    echo "$(date +%s) $mark" >>"$log"
    ;;
  report)
    [ -f "$log" ] || { echo "no marks for issue $issue" >&2; exit 1; }
    LC_ALL=C awk -v now="$(date +%s)" '
      function close_step(until) { if (step != "" && step != "stop") spent[step] += until - since }
      $2 == "resume" { step = "stop"; next }
      { close_step($1); since = $1; step = $2 }
      END {
        close_step(now)
        n = split("pick propose apply review learnings archive gate merge", order, " ")
        printf "{\"steps\":{"
        for (i = 1; i <= n; i++) { m = spent[order[i]] / 60; total += m; printf "%s\"%s\":%.1f", (i > 1 ? "," : ""), order[i], m }
        printf "},\"total\":%.1f}\n", total
      }' "$log"
    ;;
  *) echo "unknown mark: $mark" >&2; exit 1 ;;
esac
