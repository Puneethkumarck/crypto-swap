---
name: work-issue
description: Take one ready-for-agent GitHub issue from pick to merged pull request - OpenSpec propose and apply, review by fresh agents, fixes, pull request, merge on green CI. Use when the user says "work the next issue", "work loop", or runs `/loop /work-issue`.
---

One run takes **one issue** from pick to merge, then ends. `/loop /work-issue` repeats it until no issue is eligible.

All state is in GitHub and the change folder: the assignee, the pushed branch, the pull request, the ticks in `tasks.md`. Every commit is pushed (`git push -u origin <branch>`), so the work is visible to whoever picks it up. A run that finds work in progress **resumes** at the first step whose completion criterion is not yet met.

## Steps

### 1. Pick

Require `git status --porcelain --untracked-files=no` to print nothing; on a dirty tree, report what is uncommitted and end the run. Then run `.claude/skills/work-issue/next-issue.sh`.

- `none`: report that nothing is eligible and end. In a loop, stop the loop.
- `pick <n>`: `gh issue edit <n> --add-assignee @me`, `git fetch origin` and `git switch -c feat/<n>-<change-name> origin/main`. `<change-name>` is the kebab-case name the OpenSpec change will carry.
- `resume <n>`: `git fetch origin`, switch to its `feat/<n>-*` branch and resume. When no such branch exists, create it as for `pick`.

Done when the issue is assigned to this account and its branch is checked out with a clean tree.

### 2. Propose

Read the issue with its comments (`docs/agents/issue-tracker.md`), its parent spec, `CONTEXT.md`, and every ADR and engineering standard that covers the area (`docs/agents/harness.md` lists the standards). Then run the `openspec-propose` skill for the issue.

The proposal follows the ADRs. When the issue needs a decision no ADR settles, or its text contradicts an ADR, **hand off** (below) with the question; architecture is the user's to decide.

Done when `openspec validate <change-name>` passes, every acceptance criterion in the issue is covered by a scenario in the change's specs, and the change is committed.

### 3. Apply

Run the `openspec-apply-change` skill, each task test-first.

Done when every task in `tasks.md` is ticked, `make check` exits 0, and the work is committed.

### 4. Review with fresh agents

Spawn two agents in one message. Each brief holds only what is listed here, so the review is of the code and not of your account of it:

- **Spec review**: the diff command `git diff origin/main...HEAD`, the issue number, and the change folder `openspec/changes/<change-name>`. Report requirements that are missing or partial, behaviour nobody asked for, and requirements implemented wrongly, each with the spec line and `file:line`.
- **Code review**: the same diff command, `docs/agents/harness.md`, `docs/adr/`, `CONTEXT.md` and the standards listed in `harness.md`. Report correctness bugs, each with the input that triggers it, and breaches of a standard or ADR, each citing the rule and `file:line`. Leave out what `make check` already enforces.

Fix every finding, or record under `## Review findings not fixed` (for the pull request body) why it is wrong. Re-run `make check`, commit, and review again with two new agents. Two rounds at most: when the second round still reports a finding you accept as real and cannot fix, **hand off**.

Done when a round reports no accepted finding left unfixed and `make check` exits 0 on the committed tree.

### 5. Archive

Run the `openspec-archive-change` skill so `openspec/specs/` carries the change's requirements for the next proposal, and commit. The archive folder is gitignored and stays local, so the commit holds the updated `openspec/specs/` and the removal of `openspec/changes/<change-name>`.

Done when the change folder is under `openspec/changes/archive/` and `openspec validate --all` passes.

### 6. Open the pull request

`gh pr create` against `main`. The body starts with `Closes #<n>`, since the issues it blocks are released only when it closes. It then lists each acceptance criterion with the test that proves it, and any `## Review findings not fixed`.

Done when the pull request is open, its body starts with `Closes #<n>`, and its head is the branch's last commit.

### 7. Merge on green

The repository has no branch protection, so this step is the only gate.

1. Wait for CI with `gh pr checks <pr> --watch` as a background command.
2. **Green** means the `make check` check reports `pass` for the pull request's current head commit. When no check is reported yet, CI has not started: watch again.
3. On a failed check, read `gh run view <run-id> --log-failed`, fix, run `make check`, push, and wait again. Three reported failures at most, then **hand off**.
4. On a conflict with `main`, merge `origin/main` into the branch, run `make check`, push, and wait again.
5. A pull request stays open for a human when `git diff --name-only origin/main...HEAD` lists a path under `ledger-service/` or `custody-service/`, or when the change sends funds out (a payout, refund, sweep or withdrawal; judge this from the change's specs). Comment that CI is green, and **hand off** without merging.
6. Otherwise `gh pr merge <pr> --merge --match-head-commit <sha> --delete-branch`.

Done when the pull request is merged, the issue is closed, and `main` is checked out and up to date with `origin/main`.

## Hand off

When a step says to hand off: comment on the issue with what blocks it and what a human must decide or do, `gh issue edit <n> --add-label ready-for-human --remove-label ready-for-agent --remove-assignee @me`, commit and push any work in progress to the branch, leave the branch and any pull request open, and `git switch main`. The run ends there; the next run picks another issue.
