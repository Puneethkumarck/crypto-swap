# Tasks

Each group ends compiling, with its tests passing, committed and pushed. Run the narrowest test class while working, and `make fast` once when group 3 (apply) ends. No group runs `make check`.

## 1. Domain: the extra deposit record

- [x] 1.1 `ExtraDeposit` record in `domain.exchange.model.core`.
  - Fields: public ID, transfer ID, hash, amount, confirmations, required confirmations, `belowMinimum`, first seen, dropped at, delayed, return (`ExtraDepositReturn`: attempt, key, destination, reason, operator, amount sent, withheld, state, hash, fee), orders (return, close, retry, each with its key), retries counted per step, and status history (status, time, actor, reason).
  - Statuses: `CONFIRMING`, `CONFIRMED`, `DROPPED`, `DEPOSIT_POSTING_TRIGGERED/COMPLETED/FAILED`, `RETURN_TRIGGERED/COMPLETED/FAILED`, `RETURN_POSTING_TRIGGERED/COMPLETED/FAILED`, `RETURN_FEE_POSTING_TRIGGERED/COMPLETED/FAILED`, `DROP_POSTING_TRIGGERED/COMPLETED/FAILED`, `CLOSED`, with a static `StateMachine` and `ExtraDepositStateMachineException`.
  - Verify: `ExtraDepositTest`, with a transition test over every pair and a `@Nested` group per step.
- [x] 1.2 References: `{exchangeId}:X{10 hex}:{STEP}:{N}` with tokens `DEPOSIT`, `RETURN`, `RETURNED`, `DROPPED`, `FEE`, numbered on a retry after a refusal, and kept after a timeout. Workflow ID `extra-deposit-{exchangeId}-{12 hex}`, and `isExtraDepositReference`. Verify: `ExtraDepositReferenceTest`, which pins the longest at 64 characters or fewer.
- [x] 1.3 Each step's Posting entries: deposit, return (zero figures left out), fee, and drop reversal. Verify: unit tests compare whole `PostingEntry` lists.
- [ ] 1.4 `ExtraDepositMinimums` configuration record, `EXTRA_DEPOSIT_MINIMUM_RETURN_*` with defaults 0.0005, 0.005, 20 and 20, refusing a missing or non-positive value. Verify: a properties test with an empty map, 0 and the defaults.
- [x] 1.5 `Exchange` gains `extraDeposits` and `depositCandidates`, in `createNew` and the fixtures. Verify: compile, and the existing `ExchangeTest` passes.
- [x] 1.6 `Exchange.fitOf` with `EXTRA_DEPOSIT`, `CANDIDATE` and `KEEPS_THE_ADDRESS`, decided from the Stage's own Status. A transfer with a record is always `EXTRA_DEPOSIT`. Verify: `ExchangeTest` cases per Stage group, wrong Asset in every Status, and no promotion.
- [x] 1.7 Candidates: `depositSteps` records a candidate (or raises its confirmations), `recordDeposit` removes the transfer taken, `dropSteps` removes a dropped candidate, and `confirmDeposit` opens a record per candidate in the same change. Verify: `ExchangeTest`, including the drop that replays a candidate.
- [x] 1.8 `Exchange.extraDepositSteps(seen, required, minimums, clock)`: open a record or raise its confirmations, and emit `ExtraDepositChanged`. Also `dropExtraDepositSteps`, which moves it to `DROPPED`, or marks it dropped after its Posting, or logs after a return. Verify: `ExchangeExtraDepositTest`, with run-twice cases.
- [x] 1.9 Overlay: `openExtraDeposits()`, `status()`, `ownStatus()` and `verifyingReason()`. One `ExchangeStatusChanged` when the first record counting as open opens and when the last closes, none for a record below the minimum. Verify: `ExchangeExtraDepositTest`, which builds expected `ExchangeChangeResult` lists whole.
- [x] 1.10 Record steps driven by the Workflow: `nextExtraDepositStep`, `applyExtraDepositPosting`, `applyExtraDepositTransfer`, `extraDepositTimedOut`, operator orders (return with fee, close, retry), each guarded and idempotent on its key. Also `releaseHeldAddress`, and the hold for an open record at the cooldown's end. Verify: `ExchangeExtraDepositTest` `@Nested` groups per step, and the release guard against a hold for a transfer with no record.

## 2. Persistence

- [x] 2.1 Flyway migration: `exchange_extra_deposit`, unique on (exchange, transfer ID) and on public ID, with JSON columns; `exchange.open_extra_deposits` and `exchange.deposit_candidates`; `exchange_search_view` redefined with `open_extra_deposits`. Verify: the service starts in `ExchangeRepositoryAdapterIntegrationTest`.
- [ ] 2.2 Entity, embeddable and JSON records, and the mapper (amounts as decimal strings, times as ISO strings), plus the forced version increment on save. Verify:
  - `ExchangeEntityMapperTest`;
  - `ExchangeRepositoryAdapterIntegrationTest`: a round trip of a record with odd microseconds, a change to a child alone that bumps the version, and a stale version refused.
- [x] 2.3 Search: Status `VERIFYING` includes `open_extra_deposits > 0`, other Statuses exclude it, and `ExchangeSummary` reads the overlay. Verify: `ExchangeRepositoryAdapterIntegrationTest` search cases.

## 3. Command handlers and Activities' domain

- [x] 3.1 `ExchangeCommandHandler.recordDeposit` applies the classifier: candidates, records, and the outbox `ExtraDepositSignalEntry` written in the same transaction. `recordLaterDeposit` answers `LaterDeposit(keepsTheAddress)`. Verify: `ExchangeCommandHandlerTest` `ExtraDepositTests`, with `shouldWriteNothing…` run-twice tests for each new public method.
- [x] 3.2 `dropExtraDeposit`, `nextExtraDepositStep`, `applyExtraDepositPosting`, `applyExtraDepositTransfer` and `extraDepositTimedOut` (ERROR and delayed), with the last-close release. Verify: `ExchangeCommandHandlerTest`, including run-twice cases.
- [x] 3.3 `releaseAddress` holds the address for an open record. Verify: `ExchangeCommandHandlerTest`.
- [ ] 3.4 Operator commands in `ExchangeOperatorCommandHandler` (return, close, retry, each writing its operator action), and `ExtraDepositReturnService` (address check, fee read, not transactional). Verify:
  - `ExchangeOperatorCommandHandlerTest` and `ExtraDepositReturnServiceTest`: replay, key reuse, 409 states, fee no larger than the deposit;
  - an integration test that a failed operator-action write rolls back.

## 4. Workflows

- [x] 4.1 `ExtraDepositWorkflow` with `ExtraDepositWorkflowImpl`, `ExtraDepositActivities` with its Impl, the `ExtraDepositStep` and result records, and the signals `changed`, `postingResult` and `transferResult`.
  - Timeouts from `EXCHANGE_POSTING_TIMEOUT` and `EXCHANGE_REFUND_TIMEOUT`.
  - The run ends at once when the record is closed.
  - Verify: `ExtraDepositWorkflowImplTest` on the time-skipping environment: confirmed then posted, refused then retried, late result, return completed and posted, return failed then ordered again, return timeout, drop while confirming, closed at start.
- [ ] 4.2 Start and signals. `TemporalExtraDepositWorkflowSignals` uses signal-with-start, `ALLOW_DUPLICATE_FAILED_ONLY` and already-started as done. `ExchangeOutboxHandler` relays `ExtraDepositSignalEntry`, and a result for a closed Workflow is logged at ERROR. `TemporalConfiguration` registers the type and Activities. Verify: `TemporalExtraDepositWorkflowSignalsTest`, `ExchangeOutboxHandlerTest` and `TemporalExtraDepositWorkflowSignalsIntegrationTest`.
- [x] 4.3 Exchange Workflow: the follower calls `recordLaterDeposit` under `Workflow.getVersion("extra-deposit-reports", DEFAULT_VERSION, 1)`, and confirmation no longer seeds `transfersKeepingTheAddress`. Verify: `ExchangeWorkflowImplTest` cases for a report after confirmation (record vs keeps the address), and a deliberate break showing a recorded history fails.
- [ ] 4.4 Recorded histories for `ExtraDepositWorkflow` (returned and posted, dropped while confirming) and `ExtraDepositWorkflowReplayTest`, plus one new Exchange Workflow history with a report after confirmation. Verify: both replay tests pass, and a deliberate break of `ExtraDepositStep`'s shape fails one.

## 5. Consumers

- [x] 5.1 `DepositNotifiedHandler`: `EXTRA_DEPOSIT` goes to the command handler, everything else to the Exchange Workflow. Verify: `DepositNotifiedHandlerTest`.
- [x] 5.2 `DepositDroppedHandler`: a transfer with a record goes to `dropExtraDeposit`. Verify: `DepositDroppedHandlerTest`.
- [ ] 5.3 `TransferSettledHandler` and `DepositPostedHandler` route `X` references to the extra deposit's Workflow. Verify: their tests, and the consumers' integration tests through the binding for a return result and a Posting result.

## 6. Ops Console

- [ ] 6.1 `-api`:
  - `ExtraDepositReturnRequest`, `ExtraDepositCloseRequest` and `ExtraDepositRetryRequest`, validated as their siblings are (well-formed Unicode, sizes);
  - `OpsRoutes` paths;
  - `OperatorActionType` values;
  - `OpsExchangeResponse.extraDeposits` and `ownStatus`;
  - their fixtures and invalid-request providers.

  Verify: request tests.
- [ ] 6.2 `ExtraDepositController`: three routes with `@OperatorIdempotencyKeyHeader`, error codes `CSW-EXC-0040` and `0041`, 404 for an unknown deposit, mapped in `GlobalExceptionHandler`, and paths pinned in `RouteAdmissionIntegrationTest`. Verify: `ExtraDepositControllerIntegrationTest` covers every scenario of the operator requirements.
- [ ] 6.3 The ops read lists extra deposits and `ownStatus`. Verify: `OpsExchangeMapperTest` and `OpsExchangeControllerIntegrationTest`.

## 7. Guest read, Notifier and website

- [ ] 7.1 `-api` `VerifyingReason.IRREGULAR_DEPOSIT` and `ExchangeResponse.ownStatus`, and `GuestMapper`. The OpenAPI document is regenerated (`OpenApiDriftIntegrationTest`), and so is the website client (`npm run generate:api`). Verify: `GuestMapperTest` and the drift tests.
- [ ] 7.2 The Notifier decides from `ownStatus` under the overlay. Verify: `ExchangeStatusChangedHandlerTest` for payout and approval under the overlay, and one notice per kind.
- [ ] 7.3 Website: the irregular-deposit copy in `VERIFYING_REASONS`, and the panels chosen by `ownStatus ?? status`. Verify: `ExchangeStatus.test.tsx` cases for Awaiting Approval, Waiting and Refund Pending under the overlay.

## 8. Business tests

- [ ] 8.1 `ExtraDepositBusinessTest`, with steps shared through `ExtraDepositBusinessTestHelper`:
  - USDT to an ETH Exchange, through Verifying, posted, returned by an operator and posted; then the Exchange reads its own Status and one Finished record is published;
  - a second same-Asset deposit while Exchanging, while the Exchange finishes;
  - a drop while confirming;
  - the address held at the cooldown's end and released after the last close.

  Verify: run with `--tests` for the class.

## 9. Docs

- [ ] 9.1 ADR-0005, ADR-0024 and ADR-0030 refinement lines; ADR-0011 overlay; ADR-0029 second release path; CONTEXT.md Status and the **Extra deposit** term; the `harness.md` exchange-service Layout row. Then `grep -rn` `#140 refunds it`, `TODO(#39)` and "change nothing yet" across docs and code and fix each hit. Verify: the greps return no stale hits.

## Workflow follow-up

- Archive after the review round. The pull request waits for a human merge (funds sent out).
