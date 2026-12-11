# Design

## Context

#40 (`exchange-operator-recovery`) built the mechanism this change reuses:

- an operator's order on `POST /ops/v1/exchanges/{id}/recovery`, kept in `Exchange.recoveries` (`OperatorRecovery`), recorded with its operator action and signalled through the outbox (`recoveryOrdered`);
- `Exchange.RETRY_STAGES`, `retryOffered()`, `retrySteps(...)` and `openRecovery()`, which ties an order to the Stage entry it answers (#40's learning);
- `ExchangeCommandHandler.carryOutRecovery(id, stop)`, called through `RecoveryActivities.carryOut`, which answers a `Recovery` (`RETRIED` with a `ResultWait`, `RETURN` or `NONE`);
- `ExchangeWorkflowImpl.untilApplied(...)` and `awaitRecovery(...)`, which wait for the late result or the order;
- numbered Posting references from `refusedPostings` (`attemptReference`), and transfers that carry an `attempt` (`PayoutTransfer`, `VenueReturnTransfer`).

Before the sweep, the Workflow today uses the plain `await` helper, which waits for the late result forever after a timeout, and `return`s at each `TODO(#167)`. The stops it reaches are:

| Stop | Entered by | Today |
| --- | --- | --- |
| `DEPOSIT_POSTING_FAILED` | refusal, timeout | ends on refusal; waits forever after a timeout |
| `DEPOSIT_SCREENING_FAILED` | timeout only | waits forever |
| `SWEEP_FAILED`, no sweep | limits read or funding-address read failed for good | ends |
| `SWEEP_FAILED`, sweep | failure, timeout | ends on failure; waits forever after a timeout |
| `HOLDING_MOVE_FAILED`, no move | fee read failed for good | ends |
| `HOLDING_MOVE_FAILED`, move | failure, timeout | ends on failure; waits forever after a timeout |
| `REFUND_FAILED`, no refund | fee read failed for good | ends |
| `REFUND_FAILED`, refund | failure, timeout | ends on failure; waits forever after a timeout |
| `REFUND_POSTING_FAILED` | refusal, timeout | goes on to the cooldown and ends on refusal; blocks the cooldown after a timeout |

custody-service answers a repeated transfer reference from its record: a transfer still in flight is resumed, and an answered one is not sent again. compliance-service and ledger-service publish nothing for a reference already on record. A same-reference retry therefore only recovers a request that was lost, as #40's Venue credit does. A numbered reference gets a new answer.

## Goals / Non-Goals

**Goals:**

- Every stop in the table waits for its late result or an operator's order, with the reference rule of #40 and #121.
- The `REFUND` action, and a held or set address in `HOLDING_MOVE_FAILED`, lead to a refund only once it is known that the coins have not left the Deposit Address.

**Non-Goals:**

- Screening of the Refund Address before a refund. That is #183, which is open.
- A refund from custody at `DEPOSIT_POSTING_FAILED` or `DEPOSIT_SCREENING_FAILED`. A deposit that is not in the Ledger, or not screened, cannot be refunded with a Posting that balances, or under compliance's rules. A retry is the only action there.
- A Guest's own Refund Address in `HOLDING_MOVE_FAILED`. It is still refused with `CSW-EXC-0031`, since the operator decides there.
- `PAYOUT_POSTING_FAILED`, `VENUE_RETURN_POSTING_FAILED` and `HOLDING_POSTING_FAILED`. They are not in the issue's list, and their Workflow already goes on.

## Decisions

### D1. Reuse #40's order, route and signal, with one new action

- **Retry Stages.** `RETRY_STAGES` gains `DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_FAILED`, `SWEEP_FAILED`, `HOLDING_MOVE_FAILED`, `REFUND_FAILED` and `REFUND_POSTING_FAILED`.
- **The new action.** `RecoveryAction` gains `REFUND`, and the API's `RecoveryOrderRequest` action enum gains it too. `Exchange.refundOffered()` holds in `SWEEP_FAILED` with no open order when the sweep is absent or `FAILED`. `orderRecovery` checks it the way it checks `retryOffered()` and `returnOffered()`.
- **The audit trail.** The operator action is `REFUND_FROM_CUSTODY`, in the domain and the API `OperatorActionType`.
- **Why not reuse `RETURN`.** `RETURN` means a withdrawal from the Venue, with its own Stages and Posting. A refund from custody takes the #30 path and Stages. One action word for two money paths would make the audit trail ambiguous.
- **Alternative considered: a separate route per stop.** Rejected for the same reason #40 rejected it.

### D2. `Recovery` answers two more kinds

`RecoveryKind` gains two values:

- **`REFUND`.** The Workflow leaves the stop for `refund(EXCHANGE_FAILED)`. Like `RETURN`, `carryOutRecovery` writes nothing for it. The refund's request steps mark the order carried out, as `venueReturnSteps` does: `Exchange.refundSteps`, `stopWithoutRefundAddress`, `stopRefundUnavailable` and `failRefundRequest` each append `carryOutRecovery` while a `REFUND` order is open.
- **`RESTART`.** The step was never requested, so the Workflow runs it again from its start. `carryOutRecovery` marks the order carried out and, for the move, moves the Exchange from `HOLDING_MOVE_FAILED` back to `REFUND_ADDRESS_MISSING`, so that `HoldingMoveRequester` decides afresh. For the sweep and the refund it changes no Stage: the Activities accept `SWEEP_FAILED` or `REFUND_FAILED` with no transfer as a Stage to request from.

`recoveryCarriedOut` (the run-twice path) answers `RESTART` and `REFUND` from the last carried-out order, as it answers `RETURN` today.

### D3. References and attempts

- **Postings.** The deposit Posting and the refund Posting use `attemptReference` over `refusedPostings`, as the sweep Posting does. `postingSteps` and `refundPostingSteps` record a `REFUSED` for the current reference in `_TRIGGERED` (with the move to `_FAILED`) and in `_FAILED` (no Stage change). The handlers' request paths read the current reference, not `referenceOf(stage)`.
- **Transfers.** `SweepTransfer`, `HoldingMove` and `RefundTransfer` gain `attempt` (`int`, 1 for the first). Their JSON records gain a nullable `attempt`, read as 1 when absent, as `PayoutJson` does. No migration is needed, since the columns are JSON.
- **A retry after a failure.** It replaces the copy with one requested under `{first reference}:{attempt+1}`. The amount, withheld amount and destination are those of the failed copy, so no fee is read again; this mirrors `venueReturnRetrySteps`.
- **A retry after a timeout.** The copy is still `REQUESTED`, so the retry keeps it and publishes its request again.

### D4. Retry steps per stop

`Exchange.retrySteps` gains these cases. Each ends with `carryOutRecovery`.

| Stop | Transfer state | Steps |
| --- | --- | --- |
| `DEPOSIT_POSTING_FAILED` | — | to `DEPOSIT_POSTING_TRIGGERED`, `DepositPostingRequested` under the current reference |
| `DEPOSIT_SCREENING_FAILED` | — | to `DEPOSIT_SCREENING_TRIGGERED`, `DepositScreeningRequested` under its reference |
| `SWEEP_FAILED` | `REQUESTED` | to `SWEEP_TRIGGERED`, `SweepRequested` for the copy |
| `SWEEP_FAILED` | `FAILED` | to `SWEEP_TRIGGERED`, new copy `:{n}`, `SweepRequested` |
| `SWEEP_FAILED` | none | none (`RESTART`) |
| `HOLDING_MOVE_FAILED` | `REQUESTED` | to `HOLDING_MOVE_TRIGGERED`, `HoldingMoveRequested` for the copy |
| `HOLDING_MOVE_FAILED` | `FAILED` | to `HOLDING_MOVE_TRIGGERED`, new copy `:{n}`, `HoldingMoveRequested` |
| `HOLDING_MOVE_FAILED` | none | to `REFUND_ADDRESS_MISSING` (`RESTART`) |
| `REFUND_FAILED` | `REQUESTED` | to `refundStage()`, `RefundRequested` for the copy |
| `REFUND_FAILED` | `FAILED` | to `refundStage()`, new copy `:{n}`, `RefundRequested` |
| `REFUND_FAILED` | none | none (`RESTART`) |
| `REFUND_POSTING_FAILED` | — | to `REFUND_POSTING_TRIGGERED`, `RefundPostingRequested` under the current reference |

The state machine gains each `_FAILED` → `_TRIGGERED` pair above, plus `HOLDING_MOVE_FAILED` → `REFUND_ADDRESS_MISSING`, and `REFUND_FAILED` → `REFUND_TRIGGERED`, `UNAPPROVED_REFUND_TRIGGERED` and `HOLDING_REFUND_TRIGGERED`. It also gains the transitions the refund and the re-run check need from `SWEEP_FAILED`: to `REFUND_TRIGGERED`, `UNAPPROVED_REFUND_TRIGGERED`, `REFUND_FAILED`, `REFUND_UNAVAILABLE`, `REFUND_ADDRESS_MISSING` and `AWAITING_APPROVAL`. From `HOLDING_MOVE_FAILED` it gains the refund from the Deposit Address: `REFUND_TRIGGERED`, `UNAPPROVED_REFUND_TRIGGERED`, `REFUND_FAILED` and `REFUND_UNAVAILABLE`. Some of the Stage pairs change the Status: `SWEEP_FAILED` (Exchanging) to a refund Stage (Failed or Refund Pending) publishes the Status change, as the first refund does. `retried(saved, stop)` in the handler answers each new stop's `ResultWait`, with the step's timeout (`postingTimeout`, `screeningTimeout`, `sweepTimeout`, `refundTimeout`).

The guards that decide "this step is due" accept the restart Stages, following #32's learning:

- `sweepWasDue` (`sweepUnrequested`) and `SweepRequester` accept `SWEEP_FAILED` with no sweep and the order carried out. A retry that fails the same way stays in `SWEEP_FAILED` (no self-transition), logged at ERROR.
- `refundWasDue` (`refundUnrequested`) accepts `REFUND_FAILED` with no refund, and `SWEEP_FAILED` with a `REFUND` order open, and `HOLDING_MOVE_FAILED` with an address on file.
- `isRefundDecided()` is false in those cases, so `RefundRequester` requests the refund.
- `ExchangeCommandHandler.requestRefund` and `stopWithoutRefundAddress` accept them as well.

### D5. The Workflow: one loop per stop

`ExchangeWorkflowImpl` changes as follows:

- **`post` and `screen`.** They run through `untilApplied` with their stop (`DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_FAILED`). The applier answers `null` for a refusal, so the step waits for an order.
- **The amount check and the sweep.** They run in one loop:
  1. A failed check (`null`), or a sweep that could not be requested (`null` wait), awaits a recovery on `SWEEP_FAILED`.
  2. `RESTART` goes round the loop again, from the amount check.
  3. `REFUND` runs `refund(EXCHANGE_FAILED)`, then `coolDown` on `POSTED`, and the Workflow returns.
  4. A requested sweep goes through `untilApplied(SWEEP_FAILED, …)`. Its `returned` flag means `REFUND`.

  A re-run check finds the earlier approval through `hasBeen(AWAITING_APPROVAL)`, so a Guest is not asked twice.
- **`refund`.** A `null` wait with no holding-move due date, in `REFUND_FAILED`, awaits a recovery (`RESTART`) and requests again. The Workflow learns that it is in `REFUND_FAILED` from a new `RecoveryActivities.stopOf(id)`, which answers the current Stage when it is a retry Stage and `null` otherwise. `refundSent` runs the transfer through `untilApplied(REFUND_FAILED, …)`.
- **The refund Posting.** The Posting is awaited once with its timeout. On `POSTED` it is applied. On a refusal or a timeout the stop is applied, and an `Async.procedure` waits for the late result or an order, with `untilApplied` semantics on `REFUND_POSTING_FAILED`. `refundSent` returns at once, so the cooldown starts as the spec says. `run` keeps the procedure's `Promise` and awaits every pending one before it returns, so the Workflow stays open. The main thread consumes no recovery order after the refund is sent, so the two never race for one.
- **The move.** `holdUnclaimed` and `moved` become one loop on `HOLDING_MOVE_FAILED`. It waits for:
  - the move's result (while its copy is `REQUESTED`);
  - a recovery order: `RETRIED` waits on the new wait, and `RESTART` runs `requestMove` again;
  - `refundAddressGiven`. When the move is absent or `FAILED`, it runs `requestRefund(reason)` and `refundSent`. When the move is `REQUESTED`, it keeps waiting for the move's result.

  A completed move goes on as today, to the holding Posting and `awaitClaim`. There `refundAddressGiven` is already true, so the refund from the holding wallet follows at once.
- **The waits.** Every recovery wait uses `hasNewRecoveryOrder()`. `awaitRecovery` and `untilApplied` gain handling for `RESTART` and `REFUND`, which is returned to the caller.

The Workflow is not version-branched. ADR-0030 does not yet bind, since no environment keeps Exchanges across a deploy, so the histories that replay differently are recorded again (D9).

### D6. A refund from the Deposit Address after a failed move

- **`movedToHolding()`.** It is true when `holdingMove` is `COMPLETED`. `refundStage()`, `refundableAmount()` and `RefundRequested`'s from-holding flag read it, instead of `holdingMove != null`. A failed or unrequested move then refunds the deposit from the Deposit Address (`REFUND`, the reason's own Stage), for the amount received less the fee estimate.
- **The held address.** In `HOLDING_MOVE_FAILED`:
  - `decideHeldRefundAddress` accepts it, through `holdsALateRefundAddress()`, which gains the Stage;
  - `RELEASE` emits `RefundAddressGiven`;
  - `REFUSE` clears the address and emits nothing.
- **The operator's address.** `refundAddressSettable()` drops `failedMoveWaitsForOperator()`. While none is on file, the Stage is settable. With one on file, `refundUnderWayForAddressOnFile()` still refuses it, with 409 `CSW-EXC-0033`. `setRefundAddress`'s `tellsTheWorkflow` gains `HOLDING_MOVE_FAILED`. Both predicates change together, after #34's learning, and an `ExchangeTest` covers the event per Stage.
- **The Guest's address.** `giveRefundAddress` is unchanged: `awaitsRefundAddress()` stays false in `HOLDING_MOVE_FAILED`.
- **A new writer of the Refund Address.** This follows #42's learning. `RefundRequester` reads the Exchange outside a transaction. `ExchangeCommandHandler.requestRefund` already re-reads it, and it now re-checks there that the move is not `REQUESTED` and that the address is on file, throwing `ConcurrentChangeException` when either check fails.

### D7. Where the order ends up in the API and the trail

- `RecoveryOrderRequest.action` takes `REFUND`.
- `OperatorActionType.REFUND_FROM_CUSTODY` is added in `exchange-service-api` and in the domain, and mapped in `ExchangeOperatorCommandHandler.actionOf`.
- No new route or error code is needed. `RecoveryNotOfferedException` names the action.

### D8. The guest read

`isDelayed()` already holds for each `_FAILED` Stage in scope. Releasing or refusing a held address clears `heldRefundAddress`, so the guest read leaves `ADDRESS_HELD`. No website change is needed.

### D9. Histories (ADR-0030)

`ExchangeWorkflowReplayTest` is run after the Workflow change. Each history that no longer replays is deleted and recorded again. `ExchangeWorkflowHistoryRecorder` gains two scenarios:

- `deposit-posting-refused-then-retried`, which goes on to screening;
- `sweep-failed-then-refunded`.

A deliberate break at the deposit Posting's retry must make the first one fail (#132's learning). The pull request lists the histories recorded again.

## Risks / Trade-offs

- **A refund ordered while a sweep may still land.** This would send twice. → `REFUND` is not offered while the sweep is `REQUESTED` (a timeout). The handler's `requestRefund` re-checks in its transaction that no sweep is `REQUESTED` or `COMPLETED`.
- **An address released while the move may still land.** → The refund waits for the move's result (D5, D6). The handler re-checks that the move is not `REQUESTED`.
- **A re-run amount check now quotes the Venue again.** It may decide differently, for example outside the limits now. → That is the point of the retry; the spec says the check decides.
- **The refund Posting retry keeps a Workflow open past its cooldown.** → That is intended: the Ledger still owes the record. The operator either retries or leaves it, as with any stop.
- **Existing Workflow tests that called `getResult` after one of these stops now hang** (#38's learning). → Task 6 makes them await the stop instead, and each new group stubs every wait it reaches (#32's learning).
- **The re-recorded histories hide an incompatibility.** → ADR-0030 allows it before the first kept environment. The pull request says so.

## Migration Plan

- No database migration. The JSON transfer records gain an optional `attempt`, read as 1 when it is absent.
- The Workflow change is not version-branched (D5, D9).
- Rollback: revert the commit. Nothing is in flight across a deploy yet (ADR-0030), so no row written by the new code needs reading by the old.
