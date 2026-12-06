## Coding harness

Checks, `make` targets, guardrails and the engineering standards (Claude artifacts, read through the Claude Docs connector) are in `docs/agents/harness.md`. Run `make fast` before ending a turn and `make check` before a merge. Where a standard and an ADR in `docs/adr/` disagree, the ADR wins.

## Agent skills

### Work loop

`/issue-to-pr` takes one `ready-for-agent` issue from pick to merged pull request. See the Work loop section of `docs/agents/harness.md`.

### Learnings

What earlier agents found out the hard way is in `docs/agents/learnings.md`. Read it before starting an issue; `/issue-to-pr` adds to it at the end of each one.

### Issue tracker

Issues are tracked in this repo's GitHub Issues via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Uses the five default triage labels (needs-triage, needs-info, ready-for-agent, ready-for-human, wontfix). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `CONTEXT.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
