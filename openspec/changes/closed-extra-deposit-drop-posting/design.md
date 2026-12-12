# Design

## Context

`ExtraDeposit` closes from the posted states with no return in flight and from a failed move to the holding wallet (`CLOSED`, settled). Settling ends the `ExtraDepositWorkflow`, whose start uses the reuse policy that allows a new run only after a failed one, so it does not run again. `ExchangeCommandHandler.dropExtraDeposit` records `droppedAt` on a closed record and logs at ERROR. Posting results with an `X` reference go through `ExtraDepositResults` to the Workflow, and a signal to a closed Workflow is logged at ERROR and dropped. An operator's retry is saved as an order and carried out by the Workflow's `dueSteps`.

## Goals / Non-Goals

**Goals:**
- A drop of a closed record reaches the Ledger as the reversing Posting, once.
- Its result, and an operator's retry after a refusal, are applied without a Workflow.
- The Exchange's Status, Deposit Address hold, review and cooldown read exactly as they did with the record `CLOSED`.

**Non-Goals:**
- A drop after a return went out (#188), or after a return only requested (#176).
- Restarting the record's Workflow or changing its reuse policy.
- A record reopened by a late confirmation after a close (#179).

## Decisions

1. **The record leaves `CLOSED` for the drop Posting statuses.** A new transition `CLOSED → DROP_POSTING_TRIGGERED` carries the existing drop Posting request, and the existing transitions take it to `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED` and back on a retry. The reference stays `…:DROPPED:{n}`, numbered by the times the record entered `DROP_POSTING_TRIGGERED`. A separate drop field on a record kept in `CLOSED` was the alternative; it would duplicate the drop Posting machinery the status history already gives, and the Ops view would show `CLOSED` while a reversal is refused.
2. **A record that was closed counts as settled.** `isSettled()` is true for a status in the settled set or for any record that has entered `CLOSED`. Every Exchange-level rule that reads a record (open count, Deposit Address hold, review overlay, cooldown restart, late claim, the Workflow's next step) already goes through `isSettled()`, so the Exchange is unchanged. `restartsTheCooldown()` stays true, as it was for `CLOSED`, and the Exchange only restarts the cooldown when a record starts restarting it, so it does not restart again.
3. **The drop handler requests it and sends no Workflow signal.** `droppedSteps` on a `CLOSED` record sets `droppedAt` and moves it to `DROP_POSTING_TRIGGERED`; on a record already dropped it returns nothing, so a repeated drop posts once. `Exchange.dropExtraDepositSteps` adds no `ExtraDepositChanged` for a record that was closed, since no Workflow would run it.
4. **Results are routed by the record, not by a failed signal.** `ExtraDepositResults.postingResult` looks the record up by reference as it does now. For a record that was closed and awaits that reference it calls the existing `ExchangeCommandHandler.applyExtraDepositPosting`, which applies `extraDepositPostedSteps` and publishes in one transaction, logging a refusal at ERROR; other records still go to their Workflow. A result for a reference a closed record does not await is logged at ERROR and dropped, as a result for a closed Workflow was.
5. **The retry of a closed record is carried out in the operator command.** `Exchange.orderExtraDeposit` validates the order as now and, for a record that was closed, returns no `ExtraDepositChanged`. `ExchangeOperatorCommandHandler.orderExtraDeposit` then applies `Exchange.closedExtraDepositDueSteps` through the state updater with its injected clock and publishes every event. The order, the request in the outbox and the operator action commit together (ADR-0026).
6. **No Posting timeout, so the retry is always offered while a Posting is awaited.** A closed record has no Workflow to time a Posting out. Instead it offers the retry in `DROP_POSTING_TRIGGERED` as a delayed record does, and the retry requests the same reference again; ledger-service answers a repeated reference with its first result. ADR-0030 does not apply: no Workflow or Activity code changes.

## Risks / Trade-offs

- **[A record closed and dropped before this change]** → It holds `droppedAt` with no reversal, and a repeated drop changes nothing. No environment is deployed (README), so no such record exists and no backfill is added.
- **[A lost Posting result]** → With no timeout nothing marks the record delayed, but the retry is offered while it waits, so an operator can request the same reference again.
