# Exchange Workflow changes replay recorded histories

Temporal runs the Exchange Workflow (ADR-0005) by replaying its recorded history against the Workflow code that is deployed now. A deploy that changes what the Workflow does at a step an Exchange has already taken makes that Exchange's next Workflow task fail. Its money then stops moving until someone deploys a fix. #32 is an example: it changed the result of `SweepActivities.checkAmountReceived` from the enum `AmountCheck` to the record `AmountCheckResult` and added a wait after it, with no version branch. An Exchange whose history held the old result would have failed on replay. No environment keeps Exchanges in flight across a deploy yet, so nothing failed (#132). We want the rule settled, and the check in the build, before one does. The user decided both open points on 2026-12-10.

## What this means

- **What is incompatible.** A change is incompatible when the Workflow, replaying a recorded history, does something different at a step that history already holds. That covers:
  - an Activity, timer, Signal wait, side effect or child Workflow added, removed or reordered before that step;
  - an Activity, Signal or the Workflow type renamed;
  - an Activity's result or a Signal's argument that no longer deserializes from what was recorded, such as a changed type or a new required field.

  A change to an Activity's implementation, a change after the last step any history holds, and a new optional field are compatible.
- **The default is `Workflow.getVersion`.** An incompatible change is guarded by `Workflow.getVersion("<change-id>", Workflow.DEFAULT_VERSION, 1)`, with one change id per change, and keeps the old branch. The old branch is removed only once no open Workflow holds the old marker. The first `getVersion` call of a change id stays, with its minimum raised, as the Temporal SDK recommends.
- **A new Workflow type is the exception.** It is used only for a rewrite that version branches cannot express. The old type stays registered on the worker until its last Workflow closes.
- **The check is the replay test.** `ExchangeWorkflowReplayTest` replays every history under exchange-service's `src/test/resources/workflow-histories/` against the current `ExchangeWorkflowImpl`, in `make fast` and so in `make check`. The histories cover:
  - an Exchange that converted and finished;
  - Exchanges still running: waiting for a Refund Address, waiting for the Guest's approval after a drifted `checkAmountReceived` (the wait #32 added), held for review, and expired in their late-deposit window;
  - Signals.

  `./gradlew :exchange-service:exchange-service:recordWorkflowHistories` records them again on Temporal's test environment, with a fixed client identity. Neither `fast` nor `check` runs it. It refuses to overwrite a history, so recording one again means deleting it first, which is a visible act in the diff.
- **When the rule binds.** It binds from the first environment that keeps Exchanges in flight across a deploy. From then on:
  - a committed history is never edited or re-recorded;
  - an incompatible change takes a version branch, and the replay test passes on the old histories and on a new one recorded with the change;
  - a history exported from that environment (`temporal workflow show --output json`) is added beside the recorded ones.

  Until then, a change that breaks replay records the histories again in its own pull request and says so in the description.
- **Earlier changes need nothing.** #30 and #32 have no version branch. No history from before them is kept anywhere, and the first histories were recorded after them.

## Considered Options

- **A new Workflow type for every incompatible change.** This gives no branches in the code. But the worker carries a copy of the Workflow per change, and the Signals and starter have to know which type an Exchange runs.
- **The rule from now, with no re-recording before the first kept environment.** This starts the habit at once. But each Workflow change before then would carry a branch that no running Workflow needs.
- **Only a rule in `harness.md`, with no replay test.** Review alone missed #32's change. The replay test catches it, as shown below.

## Consequences

- When the replay test was added, two deliberate violations proved it. Each made it fail on the histories that hold the step (`converted-then-stopped.json`, `waiting-for-refund-address.json` and, since the review, `waiting-for-approval.json`):
  - a new required field on `AmountCheckResult` failed with a `DataConverterException`, because the recorded result no longer deserializes. Changing `checkAmountReceived` back to returning `AmountCheck`, #32 in reverse, could not be tried on its own, since the Workflow tests that stub it would no longer compile;
  - a second `checkAmountReceived` before the sweep failed with a `NonDeterministicException`.
- A change the recorded histories do not reach is not caught. That includes a step no history has taken yet. It also includes a command a still-running history has not recorded: replay checks the new code's commands only against the events the history holds, so an Activity added after the last recorded event of `held-for-review.json` passes. A Workflow change adds or re-records a history that reaches the step it changes, and review holds it to that.
- A history recorded on the test environment and one exported from a real server hold the same events, so the replay test reads both.

An extra deposit (#39) refines this: `ExtraDepositWorkflow` is a second Workflow type, whose histories are recorded under `src/test/resources/extra-deposit-workflow-histories` by the same `recordWorkflowHistories` task and replayed by `ExtraDepositWorkflowReplayTest`. The Exchange Workflow's change for it is behind `Workflow.getVersion("extra-deposit-reports", DEFAULT_VERSION, 1)`.
