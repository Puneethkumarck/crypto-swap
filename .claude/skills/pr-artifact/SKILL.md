---
name: pr-artifact
description: Attach GitHub pull request artifacts to one PR of this repo - an Assessment (Markdown brief with an attached chart of where the lines went) and a Code Tour (HTML page of the code diff with notes inline), both tied to the PR head commit. Use when the user says "PR artifact", "code tour", "walk me through PR #N", "annotate PR #N" or runs `/pr-artifact <number>`.
---

Attach two artifacts to pull request `<number>` (open or merged) in its **Artifacts** tab (GitHub Pull Request Artifacts, public preview). Viewers need **profile picture → Feature preview → Pull Request Artifacts** turned on to see the tab.

1. Read the change: `gh pr view <number> --json title,body,files` and `gh pr diff <number>`. Skip the diff of recorded or generated files (`src/test/resources/**/*.json` Workflow histories, `openapi/`, lockfiles); for a big PR, have an agent read the code diff and write the notes.
2. Write the notes file to the session scratchpad as `<number>.json`:
   - `lede`: two or three sentences on what the change does and why.
   - `points`: four to six bullets, one fact each, taken from the diff and not from the description alone.
   - `picture` (optional): a small HTML fragment, either `<table class="lv stack">` or `<ul class="steps">` with `<li class="k">` for the key step.
   - `notes`: `{ "<path>": [{ "match": "<text from one diff line of that file>", "text": "<note>" }] }`. A note says why the line is there or what it guards against, not what it says. State only what the diff shows. Mark a guess as one.
   - `fold` (optional): a regex of paths to list without their diff, replacing the default.
3. Render, from the repo root (`<dir>` is the scratchpad):
   - `python3 .claude/skills/pr-artifact/render.py <number> <dir>/<number>.json <dir>/pr-<number>.html` writes the Code Tour. It prints the note count; a `match` that is not in its file's diff falls to the end of that file, so fix it and render again.
   - `python3 .claude/skills/pr-artifact/assessment.py <number> <dir>/<number>.json <dir>` writes `assessment-<number>.md` and the chart `lines-<number>.png`. Look at the chart once.
4. Publish: `python3 .claude/skills/pr-artifact/publish.py <owner>/<repo> <number> <dir>`. It uploads the chart as a Markdown attachment, then `PUT`s `Assessment` (`generic`) and `Code Tour` (`embedded_html`) to `/repos/{owner}/{repo}/pulls/{n}/artifacts/{name}` with the head commit as `commit_oid`. Publishing again under the same name saves a new version; GitHub keeps the history.
5. Check the PR's Artifacts tab, then give the user the link `https://github.com/<owner>/<repo>/pull/<number>/artifacts`. The artifacts are visible to everyone who can see the PR. This repo's workflow files hold Anthropic organization and federation IDs: say so if a page shows them.

## Versions

Every save is a new version; nothing is overwritten.

- `GET repos/{o}/{r}/pulls/{n}/artifacts/{number}` returns `.artifact` and `.versions[]` (each with `version`, `body`, `commit_oid`).
- `PATCH` the same path with `body` saves a new version. Send `commit_oid` in the same request: a PATCH that leaves it out saved a version with no commit (seen on #214, version 2).
- To restore version K, take that version's `body` and `commit_oid` and PATCH them. The restore is saved as a new version, as `gh pr-artifact edit --restore-version K` does.
- `DELETE` removes an artifact for good; its versions cannot be restored.

## In CI

`.github/workflows/pr-assessment.yml` runs `assessment.py <n> - <dir>` and `publish.py ... --expect-head <sha>` on every push to a pull request from this repository. With `-` for the notes the Assessment holds facts only, and it is published by `github-actions[bot]`, so it sits beside the one this skill publishes under the author's name. In Actions, `publish.py` asks for an upload grant on the pull request before it uploads the chart; the grant needs `contents: write`, which the workflow does not give a job running branch code, so there the Assessment goes out without the chart (its Size line has the same numbers).
