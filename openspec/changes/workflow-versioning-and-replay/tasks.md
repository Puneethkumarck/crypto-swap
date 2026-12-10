# Tasks

## 1. Replay test

- [x] 1.1 Add `ExchangeWorkflowReplayTest` in `exchange-service/exchange-service/src/test/.../infrastructure/workflow/`:
  - one parameterized case per JSON file under `src/test/resources/workflow-histories/`, named after the file, which replays it with `WorkflowReplayer.replayWorkflowExecution(WorkflowExecutionHistory.fromJson(...), ExchangeWorkflowImpl.class)`;
  - a test that the directory holds at least one history and at least one whose last event is not a close event.

  Verify it compiles, and that it fails while the directory is still empty: `./gradlew :exchange-service:test --tests '*ExchangeWorkflowReplayTest'`, from `exchange-service/`.

## 2. Recorder and histories

- [x] 2.1 Add `ExchangeWorkflowHistoryRecorder` in the same test package. Gate it with `@EnabledIfSystemProperty(named = "workflowHistories.record", matches = "true")` and give it a fixed client identity `exchange-workflow-history-recorder`. Its scenarios are the ones in design decision 5. Each scenario reaches its end (`getResult` for the completed one, an `await` on the last Activity call for the running ones), fetches the history with `fetchHistory` and writes `toJson(true)` to the directory the system property `workflowHistories.directory` names. Verify that a plain `--tests '*ExchangeWorkflowHistoryRecorder'` run reports it skipped.
- [x] 2.2 Add the `recordWorkflowHistories` Gradle task to exchange-service's build. It is a `Test` task on the test source set, filtered to the recorder, sets both system properties with the directory `src/test/resources/workflow-histories`, and never caches its result. Verify that running it writes the four files.
- [x] 2.3 Check the files for any `identity` other than the fixed one, and for any host name or user path (`grep -n '"identity"'`, and `grep -n -i "$(hostname -s)"` finding nothing). Then run 1.1's test until it passes on the four histories, and commit them.

## 3. Proof

- [x] 3.1 Check that `converted-then-stopped.json` holds `checkAmountReceived` with its `AmountCheckResult` and the Signals of the walk, and that each running file's last event is not a close event. Verify by grepping the files for the Activity type and for `EVENT_TYPE_WORKFLOW_EXECUTION_SIGNALED`.
- [x] 3.2 Run `make fast` once with the histories committed. It must pass, including the fixed-port and comment checks.
- [x] 3.3 Apply design decision 6's two deliberate violations one at a time:
  - a new required field on `AmountCheckResult`;
  - a second `checkAmountReceived` call before the sweep.

  After each, run `ExchangeWorkflowReplayTest` alone. It must fail, naming `converted-then-stopped.json`, `waiting-for-refund-address.json` and `waiting-for-approval.json`. Record the failing case names and the exception line for the pull request. Revert each edit, and verify with `git status` that `src/main` is unchanged.

## 4. Documentation

- [x] 4.1 Write `docs/adr/0030-exchange-workflow-changes-replay-recorded-histories.md` as design decision 1 lists. It covers what is incompatible, `getVersion` as the default, a new type only for a rewrite, and the switch at the first environment that keeps Exchanges across a deploy. It also covers re-recording before the switch, said in the pull request; adding a history exported from that environment; and why #30 and #32 need no branch. Use the format of the other ADRs. Verify that the ADR names `getVersion`, `recordWorkflowHistories` and `ExchangeWorkflowReplayTest`.
- [x] 4.2 Add a row to `docs/agents/harness.md` › Checks beyond the standards: "Workflow replay". It proves that committed histories of the Exchange Workflow replay on the current code (ADR-0030), runs in `fast`, and is checked by `ExchangeWorkflowReplayTest`, with the histories recorded by `recordWorkflowHistories`. Verify that the row names the ADR and both names.
