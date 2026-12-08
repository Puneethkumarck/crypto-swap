# Design

## Context

See proposal.md for why. Today `ExchangeWorkflowImpl.refund` waits on `refundAddressGiven` with no deadline once `RefundActivities.isRefundPending` says the Exchange is in `REFUND_ADDRESS_MISSING` (#31). The refund itself is `RefundRequester` (fee read outside a transaction) and `ExchangeCommandHandler.requestRefund` (one transaction through the outbox), with the in-flight Stage chosen by `RefundReason.refundStage()`. The cooldown (#33) is `coolDown`, a blocking 7-day timer that ends the Workflow. custody-service already has `TransferPurpose.MOVE_TO_HOLDING` (no destination) and `REFUND_FROM_HOLDING`; ledger-service takes generic entries and has `HOLDING_WALLET`. The decisions in #34's comment of 2026-12-08 bind this design.

## Goals / Non-Goals

**Goals:**
- One durable timer that bounds Refund Pending, decided from the record when it fires.
- Reuse the refund machinery (result, timeout, Posting, Refunded) for the refund from the holding wallet, changing only its source, amount, purpose and Stage.
- Keep the Workflow alive after the address is released, so a late claim is not dropped by a closed Workflow.

**Non-Goals:**
- Holding a late Refund Address for an operator: #135 decides it; this change refunds automatically.
- An operator's retry of a failed or unrequested move: #40, like every other failed step (a `TODO(#40)` marks it).
- Showing the move on the Ops Console or the status page: #45 shows transfers; the Guest sees Refund Pending as before.
- Releasing the address after the other `REFUND_UNAVAILABLE` paths (screening, a later claim); only the holding timer's, as decided.

## Decisions

1. **Timer start from the Stage history.** The move is due at the time of the last `REFUND_ADDRESS_MISSING` entry in the Stage history plus `holding-move-delay`. A new Activity `holdingMoveDueAt` answers it (null outside Refund Pending), replacing `isRefundPending`. No new column, and Exchanges already waiting before the deploy get a due time too. Alternative: record the due time on entry; rejected, as it leaves existing rows without one.

2. **The timer's Activity decides from the record** (as `closeApproval` does). `HoldingMoveRequester.requestMove` returns a `HoldingMoveStart`: `MOVE_REQUESTED` with its wait, `ADDRESS_ON_FILE` (the Workflow then calls `requestRefund` as on the signal), or `NOTHING_TO_MOVE`. The command handler re-checks the Refund Address inside its transaction and answers `ADDRESS_ON_FILE` when one arrived since the read (learnings, #42), so nothing moves and the Workflow requests the refund. A fourth answer, `STOPPED`, reports a move that could not be requested and stopped for an operator.

3. **Amounts.** Withheld for the move `W = fee` for BTC and ETH, zero for tokens; moved `M = D - W`. The move goes ahead only when `D > 2 × fee` (BTC and ETH), else `NOTHING_TO_MOVE` → `REFUND_UNAVAILABLE`. The refund from the holding wallet sends `M - fee'` with the fee read then. `Exchange.refundableAmount()` is `M` once a move is recorded and `amountReceived()` before; `canRefund`, `refundWithheld` and `recordRefund` use it.

4. **A copy of the move.** `HoldingMove` (reference, amount, withheld, state, hash, fee), like `RefundTransfer` without a destination, kept in a `holding_move` JSON column (Flyway `V17__34_...`), amounts as decimal strings.

5. **Stages and the refund Stage.** New Stages `HOLDING_MOVE_*`, `HOLDING_POSTING_*` and `HOLDING_REFUND_TRIGGERED`, all `REFUND_PENDING`; the longest reference is `{uuid}:HOLDING_POSTING_COMPLETED`, 62 characters, within custody-service's 64. `Exchange.refundStage()` answers `HOLDING_REFUND_TRIGGERED` once a move is recorded, otherwise the reason's Stage, so `awaitsRefund`, `settleRefund`, `refundTimedOut`, `refundWait` and the result routing carry over unchanged. `isDelayed` adds `HOLDING_MOVE_FAILED`; `HOLDING_POSTING_FAILED` is not delayed, as the coins are safe, like a failed payout Posting.

6. **Where an address is wanted.** `Exchange.awaitsRefundAddress()` is true with none on file in `REFUND_ADDRESS_MISSING`, `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and the three `HOLDING_POSTING_*` Stages. `isRefundDecided`, `refundAddressSettable` (#42) and the guest refund state follow it. The route, the operator's set, the reissue (#43) and the Notifier already key on it, so they carry over. `refundUnrequested`'s guard admits the two Stages a refund from the holding wallet starts from (learnings, #32).

7. **Events and mapping.** `HoldingMoveRequested` maps to `RequestTransferCommand(MOVE_TO_HOLDING, destination null)`. `HoldingPostingRequested` maps to the move's Posting. `RefundRequested` and `RefundPostingRequested` gain `fromHoldingWallet`: the mapper then sends `REFUND_FROM_HOLDING` and credits `HOLDING_WALLET` in place of `CUSTODY`, with the deposit leg being the amount moved.

8. **Workflow shape.** In `refund()`, after `requestRefund` answers no wait:
   - `dueAt = refunds.holdingMoveDueAt(id)`; null means no wait (as today when not pending).
   - `Workflow.await(until dueAt, () -> refundAddressGiven)`. On the signal, the refund is requested again as today.
   - Otherwise `holding.requestMove(id)` (bounded like `requestRefund`, `moveUnrequested` past the bound):
     - `ADDRESS_ON_FILE` requests the refund.
     - `NOTHING_TO_MOVE` runs `coolDown` and completes.
     - `MOVE_REQUESTED` waits for the result, then requests the Posting and waits for its result until its timeout; past it the Workflow goes on, and a late result is applied alongside, as the coins are in the holding wallet either way.
   - `STOPPED` (the move could not be requested) ends the Workflow for an operator.
   - Then `Promise cooled = Async.procedure(this::coolDown, id)`, `Workflow.await(() -> refundAddressGiven)`, the refund from the holding wallet through the same `requestRefund` and result path, and `cooled.get()` before returning without a second cooldown. If the address arrives during the move, the await returns at once. `refund()` now answers `RefundEnd { POSTED, HOLDING_DONE, STOPPED }`, and `run` cools down only on `POSTED`.

9. **The move's waits.** The result reuses `transferResults` and the refund timeout (`EXCHANGE_REFUND_TIMEOUT`), since both are custody-service transfers. The Posting reuses `postingResults` and `EXCHANGE_POSTING_TIMEOUT`. `HoldingActivities` mirror `RefundActivities` and `RefundPostingActivities`: `requestMove`, `moveUnrequested`, `applyMove`, `moveTimedOut`, `requestHoldingPosting`, `applyHoldingPosting`, `holdingPostingTimedOut`.

10. **Cooldown admission.** `Exchange.isFinishedWithAddress` admits `HOLDING_POSTING_COMPLETED`, `HOLDING_POSTING_FAILED` and `REFUND_UNAVAILABLE`, and every Stage a claim from the holding wallet reaches, so a retried `startCooldown` that runs after the claim moved on still answers. Once a cooldown is recorded it answers it, as today.

11. **ADR-0024** gets one bullet admitting the fee-estimate read for the Activity that requests the move, on the refund's terms. harness.md's exchange-service row is updated for the move, its Posting and the new variable.

## Ledger check

For D = 0.5 BTC, fee estimates 0.0001 then 0.0001, reported fees 0.00009 (move) and 0.00008 (refund):

| Posting | CUSTODY | HOLDING_WALLET | OWED_TO_GUESTS | NETWORK_FEES |
| --- | --- | --- | --- | --- |
| Deposit | +0.5 | | −0.5 | |
| Move | −0.4999 −0.00009 | +0.4999 | +0.0001 | −0.0001 +0.00009 |
| Refund | | −0.4998 −0.00008 | +0.4999 | −0.0001 +0.00008 |
| Net | +0.00001 | +0.00002 | 0 | −0.00003 |

(Debit +, credit −.) `OWED_TO_GUESTS` nets to zero. The CUSTODY and HOLDING_WALLET remainders are the estimate less the actual fee, left on chain as today's refund leaves them, and each fee posts once. For tokens W = 0 and the fee legs are in ETH.

## Risks / Trade-offs

- [A Workflow open indefinitely after the release] → Temporal keeps an idle Workflow cheaply, and its history holds a handful of events. A claim never comes to a closed Workflow, which would drop it at ERROR.
- [Open Workflows that reached the refund replay against new code] → `isRefundPending` is replaced by `holdingMoveDueAt` and a timer, so every open Workflow whose history ran `refund()` fails replay: one waiting in `REFUND_ADDRESS_MISSING`, and also one whose refund, its result, its Posting or its cooldown is still under way. As #33 did, the pull request says to deploy only when no open Workflow has reached the refund, or to accept that those Workflows need resetting. Versioning is #132.
- [The fee estimate at the timer differs from the refund's later] → the `2 × fee` check uses one read; a later, higher fee can still leave nothing to refund, which the claim then reports as `REFUND_UNAVAILABLE` (tested).
- [A late move Posting result after the claim started] → the Posting result steps act only in `HOLDING_POSTING_TRIGGERED` and `HOLDING_POSTING_FAILED`, so a later one is logged and changes nothing.

## Migration Plan

Flyway `V17__34_add_exchange_holding_move.sql` adds a nullable `holding_move` JSON column. `EXCHANGE_HOLDING_MOVE_DELAY` defaults to 7 days. To roll back, revert before any Exchange enters a `HOLDING_*` Stage, because old code cannot read those Stages.
