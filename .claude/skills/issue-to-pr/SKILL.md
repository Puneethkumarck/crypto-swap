---
name: issue-to-pr
description: Take one ready-for-agent GitHub issue from pick to merged pull request - OpenSpec propose and apply, one review round by fresh agents, fixes, pull request, merge after a passing `make check`. It does not wait for CI on main; the next run fixes a red main first. Use when the user says "work the next issue", "work loop", or runs `/loop /issue-to-pr`.
---

One run takes **one issue** from pick to merge, then ends. The session itself does the proposal, implementation and fixes, and runs on Opus 5.5 (`claude-opus-5-5`); when it runs on another model, report that and end the run. Reviews run on Fable 5.1, `claude-fable-5-1` (step 4). `/loop /issue-to-pr` repeats it until no issue is eligible.

All state is in GitHub and the change folder: the assignee, the pushed branch, the pull request, the ticks in `tasks.md`, the `Review round done` comment. The gate's result is in a file on this machine (step 7). Every commit is pushed (`git push -u origin <branch>`), so the work is visible to whoever picks it up. A run that finds work in progress **resumes** at the first step whose completion criterion is not yet met.

**Checks.** One issue has **one** heavy run: `make check`, started in step 7 on the branch's last commit. It is the gate of step 8. Before it, run no `check`, `pitest`, `jacocoTestCoverageVerification` or `make check-changed`, for one build or for all.

- While you work, run the narrowest check that covers the change: compile, and the unit test class you are writing. Run `fast` once, as `make fast`, when the step ends (step 3, and step 4 after its last fix); not `./gradlew :<build>:fast` after each task, which runs every unit test of the service again.
- Each `integrationTest` or `businessTest` call starts its containers and a Spring context before the first test. Write the integration tests of a task group first, then run them in one call with a `--tests` for each class; after a failure, rerun only the classes that failed.
- Never run `integrationTest` or `businessTest` without `--tests`, and name only classes you wrote or changed: the gate runs the rest, and a filtered run's result is not reused.
- One Gradle build at a time in a checkout. While one runs in the background, start no other; the stop hook skips its `make fast` while a Gradle build runs in the session's project directory.
- Run any command that may take more than a few minutes as a background command and wait for its completion notice; never poll with a `sleep` or `until` loop. In a Workflow a turn's end is the agent's return, so wait there in a blocking call, as the Workflow's rules say. A unit test that waits forever (in a Workflow test, on an Activity nobody stubbed) fails after two minutes and is named in the output.

**Run log.** When a step starts, run `.claude/skills/issue-to-pr/step-log.sh <n> <step>` with the step's name: `pick` (once the issue number is known), `propose`, `apply`, `review`, `learnings`, `archive`, `gate` (step 7) or `merge` (once the gate has exited 0). A run that resumes an issue marks `resume` first, then the step it resumes at. When work on an issue stops (the run ends, hands off, or leaves the pull request for a human), run it with `stop`, then record the run as **Record the run** says.

## Steps

### 1. Pick

Require `git status --porcelain --untracked-files=no` to print nothing; on a dirty tree, report what is uncommitted and end the run.

Then read the CI run of `main`'s head commit: `git fetch origin` and `gh run list --workflow check --commit "$(git rev-parse origin/main)" --json databaseId,status,conclusion,attempt`. No run, or one still queued or in progress, is not waited for: go on. A finished run with any conclusion but `success` means `main` is red, and this run deals with that instead of picking an issue:

- A red-main issue is already open (`gh issue list --state open --search "main is red in:title"`): when it is labelled `ready-for-human`, report that `main` is red and waits for a human, end the run, and in a loop stop the loop. Otherwise resume it on its `fix/<n>-*` branch as **Fix a red main** says.
- Read `gh run view <id> --log-failed`. When the cause is not in the code (a container that did not start, a cancelled run, a test `learnings.md` names as flaky) and `attempt` is 1, `gh run rerun <id> --failed` and go on to pick.
- Otherwise `gh issue create --title "main is red: check run <id>" --label ready-for-agent`, with the failing lines and the commit in its body, assign it to this account, `git switch -c fix/<n>-main-red origin/main`, and follow **Fix a red main**. That is this run's pull request.

Otherwise run `.claude/skills/issue-to-pr/next-issue.sh`.

- `none`: report that nothing is eligible and end. In a loop, stop the loop.
- `pick <n>`: `gh issue edit <n> --add-assignee @me`, `git fetch origin` and `git switch -c feat/<n>-<change-name> origin/main`. `<change-name>` is the kebab-case name the OpenSpec change will carry.
- `resume <n>`: `git fetch origin`, switch to its `feat/<n>-*` branch and resume. When no such branch exists, create it as for `pick`.

Done when the run of `main`'s head commit did not fail (or fixing it is this run's work), the issue is assigned to this account, and its branch is checked out with a clean tree.

### 2. Propose

Read the issue with its comments (`docs/agents/issue-tracker.md`), its parent spec, `CONTEXT.md`, `docs/agents/learnings.md`, and every ADR and engineering standard that covers the area (`docs/agents/harness.md` lists the standards). Then run the `openspec-propose` skill for the issue. `tasks.md` holds no task that runs `make check`, a whole test suite or a coverage or mutation gate: step 7 does that.

The proposal follows the ADRs. When the issue needs a decision no ADR settles, or its text contradicts an ADR, **hand off** (below) with the question; architecture is the user's to decide.

Done when `openspec validate <change-name>` passes, every acceptance criterion in the issue is covered by a scenario in the change's specs, and the change is committed.

### 3. Apply

Run the `openspec-apply-change` skill, each task test-first.

Done when every task in `tasks.md` is ticked, the tests you wrote pass, `make fast` exits 0, and the work is committed. Go straight to step 4: the reviewers do not wait for a check.

### 4. Review with fresh agents

Spawn two agents in one message, each on Fable 5.1 (`claude-fable-5-1`). In a Workflow, pass `model: 'claude-fable-5-1'` to `agent()`. The Agent tool accepts only the `fable` alias, which may select a later Fable; say so in the pull request when that is what ran. Each brief holds only what is listed here, so the review is of the code and not of your account of it:

- **Spec review**: the diff command `git diff origin/main...HEAD`, the issue number, and the change folder `openspec/changes/<change-name>`. Report requirements that are missing or partial, behaviour nobody asked for, and requirements implemented wrongly, each with the spec line and `file:line`.
- **Code review**: the same diff command, `docs/agents/harness.md`, `docs/adr/`, `CONTEXT.md` and the standards listed in `harness.md`. Report correctness bugs, each with the input that triggers it, and breaches of a standard or ADR, each citing the rule and `file:line`. Leave out what `make check` already enforces.

There is one review round. Fix every finding, test-first where it is behaviour, or record under `## Review findings not fixed` (for the pull request body) why it is wrong. When a finding you accept as real cannot be fixed, **hand off**. Run the tests of each fix, then `make fast` once after the last one, and commit; the fixes are not reviewed again. Then comment on the issue `Review round done: <x> fixed, <y> not fixed`, so a resumed run does not review again.

Done when every finding of the round is fixed or recorded as wrong, `make fast` exits 0 on the committed tree, and the issue carries the `Review round done` comment.

### 5. Record learnings

Look back over the run: what cost a failed check, a review round or a wrong turn, and what you would want to know at the start of the next issue. Add each lasting learning to `docs/agents/learnings.md` as that file describes, sharpening or deleting existing entries rather than duplicating them. Most runs add nothing; do not record what the code, an ADR or `harness.md` already says.

Done when `docs/agents/learnings.md` holds this run's learnings, if any, and is committed.

### 6. Archive

Run the `openspec-archive-change` skill so `openspec/specs/` carries the change's requirements for the next proposal, and commit. The archive folder is gitignored and stays local, so the commit holds the updated `openspec/specs/` and the removal of `openspec/changes/<change-name>`.

Done when `openspec/changes/<change-name>` is gone from the committed tree and `openspec validate --all` passes.

### 7. Start the gate and open the pull request

Steps 5 and 6 added the branch's last commits, so start the gate now, with nothing uncommitted, as a background command that writes its commit and exit code to the gate file:

```
sha=$(git rev-parse HEAD); make check > <log> 2>&1; echo "$sha $?" > "$(git rev-parse --path-format=absolute --git-common-dir)/issue-to-pr/<n>.gate"
```

While it runs, do the rest of this step, which needs no Gradle, and make no commit.

`gh pr create` against `main`. The body starts with `Closes #<n>`, since the issues it blocks are released only when it closes. It then lists each acceptance criterion with the test that proves it, and any `## Review findings not fixed`. Then post the illustrated summary by following `.claude/skills/illustrated-pr-summary/SKILL.md`; when a later commit changes behaviour, run it again so the summary is updated in place.

Done when the gate was started on the branch's last commit, the pull request is open, its body starts with `Closes #<n>`, its head is the branch's last commit, and it carries one `<!-- illustrated-summary -->` comment.

### 8. Merge

CI runs only on pushes to `main`, so no check is reported on the pull request. The gate before the merge is `make check` on this machine. The run on `main` confirms it afterwards, and nobody waits for it: a failed run is fixed by the next run, in its own pull request, before any other work is pushed (step 1).

1. **The gate**: the gate file reads `<sha> 0`, where `<sha>` is the pull request's head commit, and nothing is uncommitted. When the file is missing or names another commit, run the gate again; builds it already passed come from the cache. When it holds another exit code, fix the cause, run the failing test class alone, commit, push, and run the gate again; run the illustrated summary again when the fix changes behaviour. A failure in a build the branch does not change gets one more gate run before it is treated as real. After two failed gates on your own code, **hand off**.
2. `git fetch origin`. When `git merge-base --is-ancestor origin/main HEAD` fails, `main` has moved: merge `origin/main` into the branch, push, and run the gate again, so the tree that merges is the tree that passed.
3. A pull request stays open for a human when `git diff --name-only origin/main...HEAD` lists a path under `ledger-service/` or `custody-service/`, or when the change sends funds out (a payout, refund, sweep or withdrawal; judge this from the change's specs). Comment on the pull request that `make check` passes locally on `<sha>`, `gh issue edit <n> --add-label ready-for-human --remove-label ready-for-agent`, make no new commit, `git switch main`, and record the run as `awaiting-human`. This is not a hand off.
4. Otherwise `gh pr merge <pr> --squash --match-head-commit <sha> --delete-branch`, so the issue lands on `main` as one commit.
5. `git switch main` and `git pull --ff-only` (not in a worktree whose `main` is checked out elsewhere). The run ends here: it does not wait for the `check` run of the squash commit. `make check` passed on that tree on this machine, and step 1 of the next run reads the result. In a Workflow, the agent ends at the merge and returns the squash commit's SHA.

Done when the pull request is merged, the issue is closed, the run is recorded, and `main` is checked out and up to date with `origin/main` (in a Workflow: the squash commit's SHA is returned).

## Fix a red main

A red `main` gets a small pull request of its own, with no OpenSpec change, so steps 2 and 6 do not apply. Its step marks are `pick`, `apply`, `review`, `learnings`, `gate` and `merge`.

1. Where the failure is behaviour, write the failing test first; fix; run that test and `make fast`; commit.
2. One code review as in step 4, briefed with the diff command and the failed run's log. There is no spec review.
3. Steps 5, 7 and 8. The pull request body starts with `Closes #<n>`, the red-main issue, and names the failed run.

When the fix needs a decision, or step 8.3 keeps it open, the issue is relabelled `ready-for-human`, and later runs stop at step 1 until a human merges it.

## Record the run

`.claude/skills/issue-to-pr/step-log.sh <n> report` prints the minutes per step and in total. Add them as one row of the run log, the Claude artifact [issue-to-pr Run Log](https://claude.ai/artifact/PwgQNsbv2SZZeHUYXDSQLE): call the artifact server's `db_write` with slug `b9cb7f41-9347-4102-a096-8936cf84453f` and one `set` op at `runs/<n>-<yyyy-mm-dd>`, whose data is

```json
{"issue": 33, "title": "<issue title>", "date": "<yyyy-mm-dd>", "flow": "one check, no CI wait",
 "outcome": "merged | awaiting-human | handed-off", "steps": {"pick": 0, "…": 0}, "total": 0,
 "heavyBuilds": 1, "notes": "<what cost time, in a sentence, or empty>"}
```

`steps` and `total` are the report's; `heavyBuilds` is the number of times the run started `make check`. A row that already exists for the issue and day is replaced (give its version as `ifVersion`). When the session has no `db_write` tool (a Workflow agent), put the report's JSON in the final message instead, and the session that started the Workflow adds the row. The row holds numbers and one sentence: no code, names of people or secrets.

## Hand off

When a step says to hand off: add anything the run learned to `docs/agents/learnings.md` (step 5), comment on the issue with what blocks it and what a human must decide or do, `gh issue edit <n> --add-label ready-for-human --remove-label ready-for-agent --remove-assignee @me`, commit and push any work in progress to the branch, leave the branch and any pull request open, `git switch main`, and record the run. The run ends there; the next run picks another issue.
