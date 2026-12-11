# Design

## Context

See proposal.md for why. The decisions are on #39: 10 Dec (Q1 to Q6) and the consolidated comment of 11 Dec, which supersedes the three before it. Facts this design rests on, checked in today's code:

- **Deposit routing.** `DepositNotifiedHandler` signals the Exchange's Workflow for every report that carries an Exchange ID. In the Workflow, `latestSeen`, `recordedTransfers` and `transfersKeepingTheAddress` live in memory only.
  - After confirmation, `followReportsOnceTheDepositWaitEnded` calls no Activity for a report; it only adds the transfer to `transfersKeepingTheAddress`.
  - `keepOrRelease` then holds the address at the cooldown's end.
- **Where the Exchange Workflow is closed.** Before the sweep (`TODO(#167)`), at the holding-move stops, after a refund that was not posted, and always after the cooldown. `TemporalExchangeWorkflowSignals` drops a signal to a closed Workflow.
- **Amounts.** The sweep, the refund and the holding move all take the confirmed deposit's amount (`confirmedDeposit()`), never a balance, so an extra deposit is never sent with them.
- **Address release.** `Exchange.releaseAddress` refuses a held address. `holdAddress` keeps the first holder.
- **custody-service** returns a deposit named by transfer ID and Deposit Address. The request's Exchange ID must equal the one custody-service recorded for the deposit, and its Asset must be the deposit's. It refuses a dropped or unconfirmed deposit, and returns a deposit only once unless the earlier return failed (#176). References are at most 64 characters. Results echo the reference and the Exchange ID.
- **ledger-service** deduplicates by reference alone, and accepts any balanced Posting per Asset under an Exchange ID.
- **The result consumers** route by `exchangeId` only, and the Workflow matches references by equality.
- **The search** maps a Status to its Stages over `exchange_search_view`. The Notifier decides from `event.status()`, re-checked against the live Exchange. The website gates the approval, Refund Address and deposit panels on `status`.
- **ADR-0030 does not bind yet** (no environment keeps Exchanges across a deploy), so a change that breaks replay re-records the histories and says so in the pull request.

## Goals / Non-Goals

**Goals:**
- No irregular deposit is lost: each gets a record in the transaction that first sees it as irregular, whatever the Exchange Workflow's state.
- One rule decides "irregular", from the Exchange row, in every entry point.
- The Guest's own Exchange never waits on an extra deposit, and the Guest keeps every action.

**Non-Goals:**
- **Refunding a same-Asset deposit** that arrives once the Stage's own Status is Finished, Refunded or Expired after the window: that is #168. Today's hold and ERROR stay.
- **Screening an extra deposit.** The record carries an optional screening slot that #168 switches on; #39 never screens.
- **A Ledger loss account** for a drop after a return was sent: logged at ERROR, a separate decision.
- **The fate of dust never returned**, which is for finance and legal.

## Decisions

### 1. The record is a child of the Exchange aggregate, in its own table

`ExtraDeposit` is a record inside `Exchange` (`List<ExtraDeposit> extraDeposits`), with its own public ID, state machine (`ExtraDeposit.Status` and a static `StateMachine` table with `ExtraDepositStateMachineException`), status history (status, time, actor, nullable reason), required confirmations and below-minimum verdict fixed at first sight, return attempts and every order's `Idempotency-Key`.

- It is stored in `exchange_extra_deposit`, one row per (exchange, transfer ID) and unique on that pair. The status history, return, orders and retries are JSON columns on that row.
- It is saved only through `ExchangeRepository`. The records are a collection the Exchange entity owns, so Hibernate counts a change to a child alone as a change to the Exchange and checks and bumps its `@Version`. An integration test proves it.
- Its public ID is name-based (`UuidCreator.getNameBasedSha1` of the Exchange and the transfer), not random. A first report delivered twice, or read again after a lost commit, then names the same record, so an operator's link to it stays valid. This departs from ADR-0012's random public IDs only here; the ID reveals nothing a caller does not already hold.
- This satisfies "save the record through the Exchange aggregate, so its version check holds".
- **Why not a separate aggregate** like `UnassignedDeposit`: the overlay, the hold and the candidates must be decided in one transaction with the Exchange's own state. Two aggregates would need two transactions (Architecture standard).
- **Why not a JSON column on `exchange`:** the decision names the table, and #168 to #170 add columns per deposit.

`exchange.open_extra_deposits` (an int written by the mapper) is the count of records that count as open, read by `exchange_search_view` and `ExchangeSummary` for the Status.

### 2. Candidates are kept on the row

`exchange.deposit_candidates` (JSON) keeps each same-Asset transfer other than the deposit, seen while the deposit is unconfirmed: transfer ID, hash, amount, confirmations and first seen. They are written by the existing `recordDeposit` Activity, which today only logs such a transfer.

- `Exchange.recordDeposit` removes the transfer it takes, and `dropSteps` removes a dropped candidate.
- `confirmDeposit` opens a record for every candidate left, in the same change. The Workflow's in-memory replay after a drop (`applyAgainOtherTransfersSeen`) stays as it is.

### 3. One classifier, two entry points

`Exchange.fitOf` gains `EXTRA_DEPOSIT` (open or update a record) and `CANDIDATE`, and keeps `KEEPS_THE_ADDRESS` for #168's case:
- `WRONG_ASSET` becomes `EXTRA_DEPOSIT`.
- `OTHER_TRANSFER` becomes `CANDIDATE` before the confirmation, `EXTRA_DEPOSIT` while the Stage's own Status is in progress, and `KEEPS_THE_ADDRESS` once it is Finished, Refunded, or Expired after the window.
- A transfer that has a record is always `EXTRA_DEPOSIT` (no promotion).

"In progress" reads the Stage's Status, never the shown Status or the cooldown's presence.

`ExchangeCommandHandler.recordDeposit` applies it in one transaction and is the only writer. It is reached two ways:
- **The consumer.** `DepositNotifiedHandler` reads the row. When the fit is `EXTRA_DEPOSIT` it calls the handler directly and does not signal the Exchange Workflow; otherwise it signals the Workflow as today.
- **The Exchange Workflow's Activities.** `recordDeposit` before confirmation, and a new `DepositActivities.recordLaterDeposit` that the report follower calls after confirmation. It answers a `LaterDeposit` record (`keepsTheAddress`), and the follower adds the transfer to `transfersKeepingTheAddress` only when it says so.

At confirmation `keepOtherTransfersSeen` no longer seeds the in-memory set, because the candidates' records were opened in the confirming transaction.

A record opened or updated writes an `ExtraDepositSignalEntry` to the outbox in the same transaction (signal-with-start, Decision 4).

**Why both entry points:** the row read by the consumer may predate the confirmation (the "handled after the confirmation" scenario), and the Exchange Workflow may be closed. Each path re-reads the row inside the transaction, so the version check settles a race between them.

### 4. `ExtraDepositWorkflow`: a loop over the record

- **Identity.** One Workflow per record, ID `extra-deposit-{exchangeId}-{12 hex}`, input `ExtraDepositStart(exchangeId, transferId)`, on the same task queue.
- **Start.** The outbox relay calls `signalWithStart` with the signal `changed()` and `WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY`. A start the server answers as already running counts as done.
- **Signals.** `changed()` is sent when a report, a drop or an operator's order was written to the row. `postingResult(reference, outcome)` and `transferResult(reference, …)` come from the result consumers.
- **The loop.**
  1. `ExtraDepositActivities.next(exchangeId, transferId)` reads the record and takes whichever step is due:
     - request the deposit Posting once confirmed;
     - request the reversing Posting after a drop;
     - publish a return the operator ordered;
     - republish after a retry order;
     - request the return Posting after a completed return, or the fee Posting after a failed one;
     - close the record, then release the address (Decision 6).
  2. `next` returns an `ExtraDepositStep` record. It holds the awaited reference and kind (`POSTING`, `TRANSFER` or none), the timeout's name, and whether the record is closed.
  3. The Workflow waits for either a matching result, or a `changed()` signal while it waits for an operator or a report. With a timeout: past it, `timedOut(exchangeId, transferId, reference)` logs at ERROR and marks the record delayed, and the Workflow keeps waiting.
  4. A matching result goes to `applyPosting(…)` or `applyTransfer(…)`, and the loop goes on. A record read as closed ends the run. Closed means `RETURN_POSTING_COMPLETED`, `CLOSED`, `DROPPED` or `DROP_POSTING_COMPLETED`; `DROP_POSTING_FAILED` waits for a retry.
- **The Workflow decides nothing from memory.** Every decision is in an Activity that reads the row, so a redelivered start, a late result or a closed Exchange Workflow changes nothing.
- **Result shapes.** Activities return records, never enums (ADR-0030's #32 example), so a field can be added later.
- **Why not the Exchange Workflow:** it is closed in several Stages and after its cooldown (11 Dec). Option C, a state machine with no timers, would leave a stuck return with no timeout (Q5).

### 5. Routing results and drops

- **Results.** The `X` segment is the second `:`-separated part of a reference, starting with `X`. `TransferSettledHandler` and `DepositPostedHandler` check it before signalling the Exchange Workflow, and send results with it to `ExtraDepositWorkflowSignals`. A not-found or closed target is logged at ERROR and dropped, as `dropIfClosed` does.
- **Drops.** `DepositDroppedHandler` checks the row: a dropped transfer with a record is written to the record by `ExchangeCommandHandler.dropExtraDeposit` (state change plus `changed()` signal), and otherwise goes on as today.

### 6. Address hold and release

- **At the cooldown's end.** `ExchangeCommandHandler.releaseAddress`, the Activity's handler, holds the address for the first open record's transfer instead of releasing it when a record counts as open. This changes the implementation only.
- **New transition.** `Exchange.releaseHeldAddress`: the cooldown has ended, it is held by a transfer that has a record, and no record counts as open. It moves the cooldown to released and emits `DepositAddressReleaseRequested`.
- **Who runs it.** `next` runs it in the transaction that closes the last record. That is one Activity transaction, so another record cannot open between the check and the release unnoticed, because the version check would fail the commit.
- **A hold for a transfer without a record** (#168) fails the guard, so it is never undone this way.

### 7. Status overlay

- `Exchange.status()` answers `VERIFYING` while `openExtraDeposits() > 0`, and `ownStatus()` answers the Stage's Status. `verifyingReason()` answers `DEPOSIT_SCREENING` for the screening Stages first, then `IRREGULAR_DEPOSIT`.
- **Status events.** `statusChanged` events from Stage changes keep firing as today, with `status()`; under the overlay they repeat Verifying. Opening the first counting record, and closing the last, each emit one `ExchangeStatusChanged`. Consumers of the Status topic must therefore accept a repeated Verifying, and the pull request names this for the human merge.
- **The Notifier** decides from `exchange.ownStatus()` when the event reads Verifying, so the approval, Refund Address and Finished notices still go out, each once (`exchange_notice`).
- **The guest read** adds `ownStatus` (nullable) and the new `VerifyingReason.IRREGULAR_DEPOSIT`. The website picks its panels by `ownStatus ?? status`.
- **Ops.** The ops read adds `ownStatus` and `extraDeposits`, and the ops search maps `VERIFYING` to "Stage in the Verifying Stages or `open_extra_deposits > 0`". Other Statuses need their Stages and `open_extra_deposits = 0`.
- **Guest actions** are decided from the Stage, as today (`awaitsApproval`, `awaitsRefundAddress`), so the overlay does not block them.

### 8. Operator routes

They follow #44's and #40's shape.
- **Return.** `ExtraDepositReturnService`, not transactional, validates the address and, for BTC and ETH, reads `NetworkFeeProvider.estimate`. Then `ExchangeOperatorCommandHandler.orderExtraDepositReturn`, in one transaction, appends the `ReturnOrder` to the record, records the `RETURN_EXTRA_DEPOSIT` action (ADR-0026) and writes the `changed()` signal entry.
- **Close and retry** need no remote read and write the same way.
- **Idempotency.** Every key is kept on the record (unique per record and action), and a repeat is answered from it.
- **Errors.** A wrong state answers 409 `CSW-EXC-0040` (`EXTRA_DEPOSIT_NOT_ACTIONABLE`), and nothing to retry answers 409 `CSW-EXC-0041` (`EXTRA_DEPOSIT_RETRY_NOT_OFFERED`).

### 9. References and IDs

- **Reference hash.** `X` plus the first 10 hex of `SHA-256(transferId)`. With the 36-character Exchange ID and the separators that is 49 characters, leaving 15 for `{STEP}:{N}`.
- **Step tokens.** `DEPOSIT`, `RETURN`, `RETURNED`, `DROPPED`, `FEE`, at most 8 characters, so `N` up to 9999 fits 64. A unit test pins the longest.
- **Numbering.** A retry after a refusal takes the next number. A retry after a timeout keeps the reference.
- **Workflow ID.** It uses 12 hex of the same digest.

### 10. Minimum returnable amount

`ExtraDepositMinimums` is a `@Validated` configuration record per Asset, read with `${ENV:default}`. The defaults are 0.0005 BTC, 0.005 ETH, 20 USDT and 20 USDC: well above the usual network fee, and listed in the pull request for review. The verdict `belowMinimum` is fixed on the record when it is created.

### 11. Exchange Workflow changes and replay

- **What changes.** The follower calls `recordLaterDeposit`, and confirmation no longer seeds `transfersKeepingTheAddress` from `latestSeen`. The recorded histories that hold a report after confirmation (`cooldown-*` and the late-deposit histories) are affected.
- **Branch or re-record.** Under ADR-0030's pre-binding rule the change takes a `Workflow.getVersion("extra-deposit-reports", DEFAULT_VERSION, 1)` branch, which keeps the old path for an Exchange already in flight. A branch is cheap here and leaves no re-recording to explain.
- **Proof.** A deliberate break proves that a history reaches the follower.
- **The new type.** `ExtraDepositWorkflow` gets its own recorded histories, recorded by the same recorder and replayed by `ExtraDepositWorkflowReplayTest`: confirmed and posted then returned, and dropped while confirming.

### 12. ADRs and docs

- **ADR-0005, ADR-0024 and ADR-0030:** a refinement line saying a second Workflow type is allowed for a separate lifecycle, with its own ID, its own histories under the replay test from its first commit, and results routed to it by reference.
- **ADR-0011 and CONTEXT.md (Status):** the overlay rule. Every Stage still maps to one Status; the shown Status is Verifying while an extra deposit counts as open.
- **ADR-0029:** a second release path, the deposit's Workflow after the last close, under the same conditions.
- **CONTEXT.md:** the term **Extra deposit**.
- **`harness.md`:** the exchange-service Layout row.

## Risks / Trade-offs

- **[A repeated Verifying on the Status topic]** Today's consumers (the Notifier) decide from the live Exchange, so a repeat does nothing. → A Notifier test, and a line in the pull request.
- **[A candidate seen only in Workflow memory before this change]** An Exchange in flight at deploy has no persisted candidates. → No environment keeps Exchanges across a deploy (ADR-0030), so none are lost.
- **[Two writers race on one row]** The consumer and an Activity, or two records' Workflows. → Each transaction re-reads the row and the forced version increment fails the loser, which is retried (listener retries, Activity retries). An integration test covers the version bump.
- **[A return in flight when the drop arrives]** custody-service refuses the return of a dropped deposit (#176). The record's failed result then waits for an operator, and is logged.
- **[Dust stays in `OWED_TO_GUESTS`]** Visible in the Ops view as below the minimum. Its final fate is out of scope.

## Migration Plan

- Flyway: `exchange_extra_deposit`, with `exchange.open_extra_deposits INT NOT NULL DEFAULT 0` and `exchange.deposit_candidates JSON NULL`. `exchange_search_view` is redefined with `open_extra_deposits`.
- The worker registers `ExtraDepositWorkflowImpl` and its Activities.
- Rollback: the new columns are additive. The new Workflow type would have to stay registered while any of its Workflows runs.
