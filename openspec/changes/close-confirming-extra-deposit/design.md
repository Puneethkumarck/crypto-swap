# Design

## Context

An `ExtraDeposit` record in `CONFIRMING` is driven by its `ExtraDepositWorkflow`, which waits for a change while no step is awaited (`ExchangeCommandHandler.nextExtraDepositStep`, `ExtraDeposit.dueSteps`). An operator's order is recorded on the record by `ExchangeOperatorCommandHandler.orderExtraDeposit`; for a running Workflow it is carried out by the Workflow's next `dueSteps`, and for a record an operator closed it is carried out in the request (`Exchange.closedExtraDepositDueSteps`, #181). Once closed, the record is settled (`wasClosed()`), so it does not count as open, keep the address or hold a review, and the Posting-result handler applies results the record still awaits (`ExtraDepositResults.postingResult`, #181).

Deposit reports reach a known record through `Exchange.extraDepositSteps`, which today changes only a `CONFIRMING` record and always signals the Workflow. Drops of a closed record are applied in `ExtraDeposit.droppedSteps`, which today assumes every `CLOSED` record was posted.

## Goals / Non-Goals

**Goals:**
- Close from `CONFIRMING` after the cooldown's end, with the close carried out by the running Workflow.
- A late confirmation or drop of such a record handled by the report and drop handlers, with no Workflow.

**Non-Goals:**
- Returning or closing a reopened record: #194. Such orders answer 409.
- Screening or refunding a reopened `COOLDOWN` record: nothing drives it until #194.
- A reversal of a reopened record's recorded deposit Posting after a drop: recorded and logged at ERROR for an operator, since what follows a reopen is #194's decision.

## Decisions

1. **"Closed while confirming" is read from the history.** `ExtraDeposit.closedWhileConfirming()` is true when the status just before the first `CLOSED` is `CONFIRMING`. It stays true after a reopen, so the same predicate keeps `restartsTheCooldown()` false at the close and after it, and tells `droppedSteps` and the report path apart from a record closed after its Posting. A current status of `CLOSED` alone cannot tell the two closes apart.

2. **The cooldown check is the Exchange's.** `Exchange.orderExtraDeposit` takes the clock's instant and passes `cooldownEnded` (a cooldown exists and `now` is not before `endsAt`, released or not) to `ExtraDeposit.ordered`. A close of a `CONFIRMING` record is admitted only then, with no pending order and no drop recorded; otherwise `ExtraDepositNotActionableException` (409 `CSW-EXC-0040`) before anything is saved or audited. The check is made at the order, which is when the operator acts; a cooldown restarted between the order and its carry-out does not undo it.

3. **The close runs through the Workflow.** `carryOut(CLOSE)` admits `CONFIRMING` → `CLOSED`. It runs inside `Exchange.onExtraDeposit` (via `extraDepositDueSteps`), which publishes the Status change and releases a held address in the same transaction. A record whose confirmations were already reported is refused, and if the transfer confirms after the close was accepted but before the Workflow runs, `dueSteps` marks the close carried out with no effect and posts the record: the operator closed a stuck transfer, not a confirmed deposit, and a close left pending would otherwise block a `COOLDOWN` record's holding move and close it later against its refund.

4. **The reopen is a step of the deposit report.** `ExtraDeposit.reportedSteps` returns, for a `CLOSED` record closed while confirming and a report reaching `requiredConfirmations`, one step that raises the confirmations and moves `CLOSED` → `DEPOSIT_POSTING_TRIGGERED` (the transition's action is the existing deposit Posting request, reference `…:DEPOSIT:1`, numbered by `timesEntered`). `Exchange.extraDepositSteps` passes `signal = !wasClosed()`, as `dropExtraDepositSteps` does: a signal-with-start for a record whose Workflow has ended could start a fresh run once Temporal no longer keeps the old one, and that run would screen and refund the record. `ExchangeCommandHandler.recordDeposit` logs the reopen at ERROR when a record moved from `CLOSED`. Applied again, the record is no longer `CLOSED`, so nothing changes (ADR-0011's run-twice rule).

5. **The Posting result and the retry reuse #181's path.** The awaited reference of a closed record is applied by `applyExtraDepositPosting`; `offersRetry` already offers a retry for a closed record awaiting a step or holding a refused Posting, and `retried` already rebuilds `DEPOSIT_POSTING_FAILED` → `DEPOSIT_POSTING_TRIGGERED` under the next number. As in #181, a handler-applied Posting has no timeout; the retry while it awaits is the operator's way back.

6. **A reopened record takes no return or close.** `isReturnable()` adds `!wasClosed()`. A closed record was never in a returnable status before, so this changes nothing else. `awaitsScreening()` also excludes a closed record, so a `next` Activity run after the Workflow ended (a retried completion, a start after Temporal no longer keeps the run) does not screen a reopened `COOLDOWN` record. Both keep a reopened `IRREGULAR` record in `DEPOSIT_POSTING_COMPLETED` from being returned in the request with nobody awaiting the transfer.

7. **Drops.** The drop and result logs say what an operator must do only once it is known: a drop of a reopened record still awaiting its Posting is a WARN, a recorded Posting of a dropped reopened record is an ERROR to reconcile, and a refused one, which moves the record to `DROPPED`, is a WARN. `droppedSteps`: `CLOSED` and closed while confirming → `DROPPED` (no Posting); a reopened `DEPOSIT_POSTING_FAILED` → `DROPPED`; a reopened `DEPOSIT_POSTING_TRIGGERED` or `_COMPLETED` → `droppedAt` only. `postedSteps` for a reopened, dropped record whose deposit Posting is refused adds the move to `DROPPED`, so a refused Posting does not wait for a retry of a deposit that no longer exists. `dropExtraDeposit` logs by outcome: reversal requested (ERROR, as today), closed while confirming (WARN, nothing posted), reopened (ERROR once its Posting is recorded, WARN while it awaits the result).

8. **The Guest does not see a closed record.** `laterDepositState` returns empty for any record an operator closed, so a reopened `COOLDOWN` record does not read "checking" on the status page for good.

## Risks / Trade-offs

- [A reopened record's recorded Posting is not reversed when the transfer later drops] → logged at ERROR with the Exchange and transfer IDs for an operator; #194 decides what drives a reopened record.
- [The transfer confirms between the accepted close and its carry-out] → the close lapses (Decision 3) and the record is posted, screened and refunded as today; the operator sees the order carried out and the record posted.
- [The reopened record's deposit Posting has no timeout, as #181's reversal has none (ADR-0024 asks for one)] → the owner chose a handler-applied Posting (option 3, 2026-12-12); the retry is offered while it awaits, and #194 decides what drives a reopened record.
- [An unstated business-test timing] → the business tests wait for the hold to be published before the close and for each Posting request by reference, with a transfer ID of their own.
