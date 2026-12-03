---
name: illustrated-pr-summary
description: Post an illustrated summary on a crypto-swap pull request (Mermaid figures, product language), or update the one already there.
disable-model-invocation: true
---

One run leaves exactly one **illustrated summary** comment on one pull request. A reader who does not read code can then see what the PR changes for Guests, operators and the money without reading code. `/issue-to-pr` runs this at step 7 for every pull request; a person runs it as `/illustrated-pr-summary <pr>`.

The method (persona, storyboard, Mermaid rules, closing sections) belongs to the `illustrated-feature-guide` skill in its PR-summary mode. This file adds only what is particular to crypto-swap. When that skill is not installed, say so and end the run without posting anything.

## Steps

### 1. Load the method

Invoke the `illustrated-feature-guide` skill. Then read its `references/pm-persona.md` and `references/pr-summary.md`, and follow them for this PR, using the crypto-swap reference below wherever they ask for vocabulary, evidence or colours.

Done when you know the PR number and have both reference files in context.

### 2. Build the delta table

Fill the delta table (`before | after | who notices | evidence`) from the sources in **Where the facts are**.

Done when every row cites a line of the diff or a test, and the PR is classed as behaviour change, new rule, enabling work or docs only.

### 3. Draw, render, look

Draw the figures with the **colour roles** below. Then render each block with `mmdc -i fig.mmd -o fig.png -b white -w 1000` and read every PNG. Fix any of these:
- figures that stack where they should sit side by side (a `flowchart TB` with `direction LR` subgraphs and `A ~~~ B` keeps them in order)
- labels that wrap mid-phrase
- arrows that cross labels

Done when every figure has been rendered and seen. For **enabling work** and **docs-only** PRs, draw only "Before and after" and "Where this sits", and say in bold that Guests see no change.

### 4. Post or update

The comment starts with the marker line `<!-- illustrated-summary -->`, then the heading `# Illustrated summary: <PR title>`, which replaces the method's heading. Find an earlier one with `gh api repos/{owner}/{repo}/issues/<pr>/comments --jq '.[] | select(.body | startswith("<!-- illustrated-summary -->")) | .id'`.
- If one exists, edit it with `gh api -X PATCH repos/{owner}/{repo}/issues/comments/<id> -F body=@<file>`.
- Otherwise post a new one with `gh pr comment <pr> --body-file <file>`.

Done when the pull request carries exactly one comment with the marker, and it describes the PR's head commit.

## Crypto-swap reference

### Where the facts are

| Fact | Source |
|---|---|
| Vocabulary for every label (Exchange, Guest, Deposit Address, Venue, Ledger, Posting, Margin, Status names) | `CONTEXT.md` |
| What the PR promises, criterion by criterion | The PR body's acceptance table, which names the test proving each criterion. Use those tests as the delta's evidence. |
| Decisions that override the issue text | The issue's latest comments: `gh issue view <n> --json title,body,comments` |
| The design and its trade-offs | `openspec/changes/<name>/`, or `openspec/specs/` once archived |
| The running example (amounts, Assets, fees) | The service's business tests under `src/business-test/` and their fixtures. Use their real values. |
| Time limits and retry counts | `application.yml`, as `${ENV_NAME:default}`. Give the default and name the variable in the appendix. |
| Where the PR sits | Epic #3 and the issues' `## Blocked by` sections |
| Why a rule exists | `docs/adr/`. Name the ADR in the appendix, never in the body. |

Read files on the PR branch with `git show "origin/<branch>:<path>"`. Keep the quotes: zsh reads `$B:e…` as a modifier.

### Status, not Stage

A Guest sees the **Status**: Waiting, Confirming, Exchanging, Sending, Finished, Awaiting Approval, Verifying, Failed, Refund Pending, Refunded or Expired. The Stage enum is internal and belongs only in the appendix. "Taking longer than usual" is the Guest's view of `delayed`. Name the operator's view as the Ops Console.

### Money

Every PR that moves funds or writes a Posting gets a rules figure answering three questions: how much moves, who pays the network fee, and what the Ledger records. For USDT and USDC the fee is in ETH.

### Colour roles

Use the same `classDef`s in every figure:

```
classDef ours    fill:#dcf2e2,stroke:#2e8a4e,color:#1f2430
classDef outside fill:#fde9d9,stroke:#c0662b,color:#1f2430
classDef person  fill:#e3ecfb,stroke:#2f5fb3,color:#1f2430
classDef timer   fill:#efe6fb,stroke:#7a4fc0,color:#1f2430
classDef data    fill:#fff6d5,stroke:#b8860b,color:#1f2430
classDef status  fill:#eef0f4,stroke:#6b7280,color:#1f2430
classDef fail    fill:#fbe3e1,stroke:#c0392b,color:#1f2430
classDef later   fill:#f4f4f5,stroke:#9ca3af,color:#6b7280,stroke-dasharray:5 4
classDef now     fill:#e3ecfb,stroke:#2f5fb3,color:#1f2430,stroke-width:3px
```

- `ours`: our services. `outside`: BitGo, Binance, Didit. `person`: the Guest or an operator.
- `timer`: time limits. `data`: example values. `status`: a Status. `fail`: refusals and failures.
- `later`: work a future issue adds, labelled with that issue. `now`: this PR in the "Where this sits" figure.
