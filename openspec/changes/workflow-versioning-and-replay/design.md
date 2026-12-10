# Design

## Context

The Exchange Workflow (`ExchangeWorkflowImpl`) runs on Temporal with the default data converter (`TemporalConfiguration` sets none), so Activity results and Signal arguments are recorded in a history as JSON. The Workflow tests (`ExchangeWorkflowImplTest`, `ExchangeWorkflowExpiryRaceTest`) run it on `TestWorkflowEnvironment` with Mockito mocks for every Activity interface. Nothing replays a recorded history today. No ADR or engineering standard says how a Workflow change is versioned (ADR-0005, ADR-0011 and ADR-0024 cover what the Workflow does, not how it changes). The user decided the two open points on 2026-12-10:

- The rule binds from the first environment that keeps Exchanges across a deploy.
- `Workflow.getVersion` is the default tool, and a new Workflow type is the exception.

Temporal SDK 1.41.1 provides:

- `WorkflowClient.fetchHistory(workflowId)`, which returns a `WorkflowExecutionHistory`.
- `WorkflowExecutionHistory.toJson(boolean)` and `fromJson(String)`.
- `WorkflowReplayer.replayWorkflowExecution(history, Class<?>...)` in `temporal-testing`, which throws when the history does not replay.

These signatures were read from the SDK jars, because the documentation service was out of quota.

## Goals / Non-Goals

**Goals:**

- An ADR with the rule, and a replay check in `fast` and `check` that fails on a change that breaks replay.
- Histories that cover the step #32 changed, Signals, a finished Workflow and Workflows still running.

**Non-Goals:**

- Versioning the changes made so far (#30, #32). No history from before them is kept anywhere, and the baseline is recorded after them.
- Exporting histories from a real environment. None exists. When one does, its histories can be added to the same directory.
- Replaying in an integration test against the Temporal container. The replayer needs no server.
- Changing `ExchangeWorkflowImpl` or any Activity.

## Decisions

1. **An ADR, `0030-exchange-workflow-changes-replay-recorded-histories.md`.** The rule is an architecture decision with options the user chose between, so an ADR records it (ADR-0010 makes ADRs binding over the standards), rather than a line in `harness.md`. The ADR covers:
   - what counts as incompatible: a different command sequence at a recorded step (an Activity, timer, Signal wait or side effect added, removed or reordered), an Activity or Signal renamed, or a recorded result or argument that no longer deserializes;
   - `getVersion` with a change id per change, kept until no open Workflow holds the old marker;
   - a new Workflow type only for a rewrite;
   - the switch: from the first environment that keeps Exchanges across a deploy, committed histories are never edited;
   - re-recording in the pull request before then;
   - why #30 and #32 need nothing.

   `harness.md` gets a row in "Checks beyond the standards" that points to the ADR.

2. **Histories are committed JSON under `src/test/resources/workflow-histories/`, one file per scenario.** JSON is what `fromJson` reads and what the Temporal CLI exports (`temporal workflow show --output json`), so a history from a future environment can be dropped in beside them. Alternative: build histories on each run from the current code. Rejected, because recording and replaying the same code always passes.

3. **The replay test is a JUnit test in `src/test`, `ExchangeWorkflowReplayTest`, parameterized over the files in that directory.** It runs in `fast` (unit tests) and so also in `check`, and needs no container. Each file is one test case named after the file, so a failure names the history (spec: "names the history"). A second test asserts that at least one history ends with the Workflow still running (its last event is not a close event). It also fails when the directory is empty, so a lost resource path cannot pass silently.

4. **A recorder, `ExchangeWorkflowHistoryRecorder`, in `src/test`.** It is gated by `@EnabledIfSystemProperty(named = "workflowHistories.record", matches = "true")`, so `test`, `fast` and `check` skip it. A Gradle task `recordWorkflowHistories` in exchange-service's build:
   - runs a `Test` task over the test classes, filtered to the recorder;
   - sets the property and the output directory `src/test/resources/workflow-histories`;
   - never caches its result.

   The recorder drives each scenario on `TestWorkflowEnvironment` with mocked Activities, fetches the history and writes `toJson(true)`. The client identity is fixed (`exchange-workflow-history-recorder`) through `TestEnvironmentOptions.setWorkflowClientOptions`, so no history carries this machine's `pid@hostname`. Alternative: a `main` class with a `JavaExec` task. Rejected, because a JUnit class reuses the test classpath, JUnit's lifecycle and Mockito as the other Workflow tests do.

5. **Scenarios:**

   | File | Ends | Covers |
   | --- | --- | --- |
   | `converted-then-stopped.json` | completed | deposit, Posting, screening, `checkAmountReceived` within limits and the wait after it, sweep, Venue credit, sweep Posting, a Venue Order that stops. Signals arrive before their waits, as in `ExchangeWorkflowImplTest.shouldApplyResultsThatArriveBeforeTheirWait` |
   | `waiting-for-refund-address.json` | running | `checkAmountReceived` outside the limits, no Refund Address on file, waiting for `refundAddressGiven` |
   | `waiting-for-approval.json` | running | `checkAmountReceived` drifted, waiting for `approvalAnswered` or the approval timer: the wait #32 added |
   | `held-for-review.json` | running | the deposit screened and held, waiting for `reviewDecided` |
   | `expired-in-late-window.json` | running | no deposit, expired at the deadline, its late-deposit window timer open |

   The recorder keeps its own small Signal helpers. `ExchangeWorkflowImplTest` is not changed: its walks assert behaviour per test, while the recorder's are one walk per history, so no walk is shared between them.

6. **Proof by deliberate violation** (`harness.md`: a new rule is seen to fail). Two temporary edits, each reverted, with their failures recorded for the pull request:
   - A new required field on `AmountCheckResult`, so the recorded result no longer deserializes. Returning `AmountCheck` again, #32 in reverse, was the first plan, but the Workflow tests that stub `checkAmountReceived` would no longer compile.
   - The Workflow calls `checkAmountReceived` twice before the sweep, which adds an Activity at a recorded step.

## Risks / Trade-offs

- [A history recorded on the test server differs from one from a real server] → The replayer reads the same event types either way. The ADR says to add an exported history from the first kept environment. Task 4.1 puts that in the ADR.
- [Re-recording before the switch hides an incompatibility] → Intended until the switch, and the pull request must say it re-recorded (spec scenario). Task 4.1 states it in the ADR, so the review can hold a pull request to it.
- [A history file holds a test value that looks real] → The recorder uses the fixtures' fake values, and task 2.3 greps the files for a host name before committing.
- [The fixed-port check reads test resources] → Numbers in the JSON (event ids, timestamps) could match its patterns. Task 3.2 runs `make fast` once with the files in place.
- [`replayWorkflowExecution` might accept a history that ends in a running state without checking the open tail] → Task 3.3's deliberate violations include a change at a step the running histories recorded (the amount check in `waiting-for-refund-address`), so a pass on them would show it.

## Migration Plan

Nothing to deploy. The histories and the test land together. Rollback is reverting the commit.
