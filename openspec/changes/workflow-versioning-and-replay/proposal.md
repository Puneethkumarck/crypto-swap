# Proposal

## Why

When the Exchange Workflow's code changes, Temporal replays an Exchange's recorded history against the new code. A change that alters what the Workflow does at a step it already took fails that replay. #32 changed the result type of `SweepActivities.checkAmountReceived` and added a wait after it, and nothing in the build would notice if an Exchange in flight held the old result. No environment keeps Exchanges across a deploy today, so nothing is broken yet. The rule and the test have to be in place before one does (#132).

## What Changes

- An ADR decides how the Exchange Workflow and its Activities change once Workflows outlive a deploy:
  - `Workflow.getVersion` is the default for an incompatible change.
  - A new Workflow type is used only for a rewrite that a version branch cannot express.
  - The rule binds from the first environment that keeps Exchanges in flight across a deploy. Until then, a change that breaks replay re-records the histories in its own pull request and says so.
  - Earlier changes (#30, #32) need no version branch, because no history from before them is kept. The baseline histories are recorded after them.
- Committed histories of the Exchange Workflow, recorded on Temporal's test environment, sit in exchange-service's test resources. They cover finished and still-running Exchanges, signals, and the `checkAmountReceived` step with the wait after it.
- A replay test runs every committed history against the current Workflow code with Temporal's `WorkflowReplayer`, in `fast` and in `check`. A change that breaks replay fails the build.
- A recorder, which neither `fast` nor `check` runs, writes the histories again on request.
- `docs/agents/harness.md` lists the replay check under "Checks beyond the standards".

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `exchange-workflow`: adds two requirements. A running Exchange Workflow must keep replaying after a change to its code, proved by replaying committed histories. A change that breaks replay must branch with a version marker once an environment keeps Exchanges across deploys.

## Impact

- exchange-service: a new test class and recorder in `src/test`, history files under `src/test/resources`, and a Gradle task in its build file to record them. No production code changes.
- `docs/adr/`: one new ADR.
- `docs/agents/harness.md`: one row in "Checks beyond the standards".
