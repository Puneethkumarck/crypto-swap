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
2. **Recorded in the transaction that applies the later fact.** The drop handlers and the two return-result paths call `WriteOffCommandHandler.record` after saving the record, inside their own `@Transactional` method, so the record and its write-off commit together. The origin is unique, so a redelivered drop or result, or both paths seeing the loss, record one write-off. Alternative considered: a domain event and a listener. Rejected: a second transaction could lose the write-off after the record committed, and nothing would find the loss again.
3. **Origins.** Extra deposit: `{exchangeId}:X{hash}:DROPPED`, the record's reference prefix with the step name the write-offs spec already uses in its example. Unassigned deposit: `{key}:DROPPED`. Both are well under 128 characters.
4. **Credit `CUSTODY` for the deposit amount.** The deposit Posting debited `CUSTODY` for the amount and the return credited it for the amount sent plus the fee, so the drop leaves `CUSTODY` higher than custody by the deposit amount (ADR-0031, the issue's criterion).
5. **No Workflow change.** The extra deposit's Activity already calls `applyExtraDepositTransfer`; the write-off is recorded inside that handler call, which is idempotent by origin. No command or history changes.

## Risks / Trade-offs

- [`WriteOffCommandHandler` joins the caller's transaction] → it is `@Transactional` with default propagation; a failure rolls back the drop or result too, which is retried by its consumer or Activity. Tested by the handler tests that run each path twice.
- [The ERROR line for a drop after a sent return] → kept, now naming the write-off's ID; the write-off's own ERROR line follows from `record`.
