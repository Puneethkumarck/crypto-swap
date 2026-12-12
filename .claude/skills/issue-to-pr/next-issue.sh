#!/usr/bin/env bash
# Prints the issue the work loop takes next:
#   resume <n>   an open ready-for-agent issue already assigned to this account
#   pick <n>     the lowest-numbered eligible issue
#   none         nothing is eligible
# Eligible: open, labelled ready-for-agent, unassigned, not a parent of another issue,
# no open blocker, and no open pull request on a branch named <type>/<n>-...
# A parent is the first #<n> in an issue's "## Parent" section; later references there
# ("Split from #183") are notes, not parents.
set -euo pipefail

me=$(gh api user --jq .login)
issues=$(gh api --paginate 'repos/{owner}/{repo}/issues?state=all&per_page=100' \
  | jq -s '[.[][] | select(.pull_request | not)]')
branches_with_open_pr=$(gh pr list --state open --limit 200 --json headRefName --jq '[.[].headRefName]')

jq -r --arg me "$me" --argjson branches "$branches_with_open_pr" '
  def section($name): (.body // "") | [scan("(?s)## " + $name + "\\s*\\n(.*?)(?=\\n## |\\z)")] | (.[0][0] // "");
  def refs: [scan("#(\\d+)") | .[0] | tonumber];

  . as $all
  | ([$all[] | select(.state == "open") | .number]) as $open
  | ([$all[] | section("Parent") | refs | first // empty] | unique) as $parents
  | [$all[] | select(.state == "open" and any(.labels[]; .name == "ready-for-agent"))] as $ready
  | ([$ready[] | select(any(.assignees[]; .login == $me)) | .number] | min) as $mine
  | if $mine then "resume \($mine)"
    else
      ([$ready[]
        | select((.assignees | length) == 0)
        | select(.number as $n | $parents | index($n) | not)
        | select((.issue_dependencies_summary.blocked_by // 0) == 0)
        | select([section("Blocked by") | refs[]] | all(. as $b | $open | index($b) | not))
        | select(.number as $n | $branches | all(test("^[a-z]+/\($n)-") | not))
        | .number] | min) as $next
      | if $next then "pick \($next)" else "none" end
    end
' <<<"$issues"
