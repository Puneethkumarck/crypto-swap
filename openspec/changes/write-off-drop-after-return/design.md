## Context

`ExchangeCommandHandler.dropExtraDeposit` applies a drop to an extra deposit, from `DepositDroppedHandler` (an event handler) whether or not the record's Workflow still runs. A record whose return was sent only records `droppedAt` and logs at ERROR (`returnWasSent()`). `UnassignedDepositDroppedHandler` does the same for an unassigned deposit past its return (`droppedAfterConfirmations`, the default ERROR branch). Return results are applied by `ExchangeCommandHandler.applyExtraDepositTransfer` (from the extra deposit's Activity) and `UnassignedDepositReturnSettledHandler`. `WriteOffCommandHandler.record` (#186) keeps one write-off per origin and logs it at ERROR.

## Goals / Non-Goals

**Goals:**
- Record one pending write-off when a deposit's return went out and the deposit is dropped, in either order, for extra and unassigned deposits.
- Prove #186's approval end to end in a business test.

**Non-Goals:**
- A drop after a move to the holding wallet or a refund from it: the issue covers a deposit's return only; those paths keep today's handling.
- Showing the write-off on the extra or unassigned deposit's Ops view: the write-off list (`GET /ops/v1/write-offs`) names its subject and origin.

## Decisions

1. **The aggregate says whether a loss is due and builds the command.** `ExtraDeposit.dropLoss()` and `UnassignedDeposit.dropLoss()` answer `Optional<RecordWriteOff>`: present when `droppedAt` is set and the return went out. For an extra deposit that is `depositReturn.state() == COMPLETED`; for an unassigned deposit it is a status in `RETURN_COMPLETED` or `RETURN_POSTING_*`, the only statuses a completed return reaches. The rules stay in the domain model, and the handlers only pass the command on.
2. **Scheduled through the outbox with the fact that completes the loss.** The drop handlers and the two return-result paths publish a `WriteOffDue` event after saving the record. `OutboxEventPublisher` stores it as a `WriteOffDueEntry` in the same transaction, keyed by the Exchange ID or the Deposit Address. `ExchangeOutboxHandler` then calls `WriteOffCommandHandler.record` in its own transaction. One transaction writes one aggregate (Architecture Standards), and the outbox delivers the entry until it succeeds, so the loss cannot be lost after the record commits. The origin is unique, so a redelivered entry, drop or result, or both paths seeing the loss, record one write-off. Alternatives considered: calling `record` in the caller's transaction, rejected because it writes two aggregates in one transaction, which only an ADR may allow (ADR-0026 admits only an operator action); and a plain in-memory event listener, rejected because a crash between the two transactions would lose the write-off.
3. **Origins.** Extra deposit: `{exchangeId}:X{hash}:DROPPED`, the record's reference prefix with the step name the write-offs spec already uses in its example. Unassigned deposit: `{key}:DROPPED`. Both are well under 128 characters.
4. **Credit `CUSTODY` for the deposit amount.** The deposit Posting debited `CUSTODY` for the amount and the return credited it for the amount sent plus the fee, so the drop leaves `CUSTODY` higher than custody by the deposit amount (ADR-0031, the issue's criterion).
5. **No Workflow change.** The extra deposit's Activity already calls `applyExtraDepositTransfer`; the write-off is recorded inside that handler call, which is idempotent by origin. No command or history changes.

## Risks / Trade-offs

- [The write-off is recorded a moment after the record commits] → the drop's ERROR line names the write-off's origin, and `WriteOffCommandHandler.record` logs the pending write-off at ERROR once it is kept; an entry that keeps failing is counted by `outbox.records.failed` like any other.

