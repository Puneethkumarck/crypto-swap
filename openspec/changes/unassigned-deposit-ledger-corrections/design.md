## Context

`UnassignedDeposit` (exchange-service, `domain.unassigneddeposit`) is a state machine. Each Posting request it makes is a `UnassignedDepositPostingRequested` event that a transition action returns. The event is published through the outbox and mapped to ledger-service's `PostingRequestedEvent`. That contract has a `reference` and a free-text `description`, but no reason field.

`UnassignedDepositPostedHandler` applies a Posting result only when the reference is the one `awaitedReference()` names; any other result is logged and ignored. A late drop today only sets `droppedAt` and logs at ERROR. A failed return with a fee also only logs at ERROR. ledger-service accepts any Posting that balances per Asset, between any accounts.

## Goals / Non-Goals

**Goals**
- Reverse a late drop with a mirror Posting, and post a failed return's fee, as issue #120 decides.

**Non-Goals**
- A drop reported after a return was asked for, in `RETURN_TRIGGERED` or any later status including `RETURN_FAILED`. Coins may have left, so this stays ERROR-only for an operator, as the issue decides.
- A drop of a deposit whose Posting was refused. Nothing is recorded, so there is nothing to reverse.
- Any change to ledger-service or custody-service.

## Decisions

**1. The "reason `DEPOSIT_DROPPED`" goes in the reference.**
- The reference is `{key}:DEPOSIT_DROPPED` and the description is "Unassigned deposit dropped".
- Existing references end in the status that caused them, and the contract has no reason field.
- Rejected: a new field on `PostingRequestedEvent`. It would change ledger-service's contract for a label.

**2. The mirror has its own three statuses.**
- They are `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` and `DROP_POSTING_FAILED`, from `DEPOSIT_POSTING_COMPLETED`.
- They follow the deposit's and the return's Posting pairs, so the list shows the reversal, and a `REFUSED` result sits in a status an operator can find.
- None of the three is in `RETURNABLE`.
- `awaitedReference()` and the posted handler's "waits on a Posting" check include `DROP_POSTING_TRIGGERED`.
- `exchange-service-api`'s `UnassignedDepositStatus` gains the three values. japicmp is skipped (empty baseline), and adding enum values is compatible.

**3. A drop while the deposit's Posting is in flight waits for its result.**
- The drop handler sets `droppedAt` and publishes nothing.
- On `POSTED`, if `droppedAt` is set, the posted handler applies `depositPosted` and `dropPostingTriggered` through `UnassignedDepositStateUpdater` in one transaction, and publishes the mirror's event.
- On `REFUSED`, nothing was recorded, so there is no mirror.
- Rejected: publishing the mirror at once. If the deposit's Posting were then refused, the Ledger would hold a reversal of nothing.

**4. The failed return's fee Posting has its own triplet.**
- `RETURN_FAILED → RETURN_FEE_POSTING_TRIGGERED`, then `RETURN_FEE_POSTING_COMPLETED` or `RETURN_FEE_POSTING_FAILED`, as the architecture standard's rule for every asynchronous step requires. The move happens in the transaction that records the failure, and only when the reported fee is above zero.
- The reference is `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}`, built from the status like every other reference, and the description is "Unassigned deposit return failed".
- Both end states are returnable, so the issue's "the sender is still owed the full deposit" holds. Only the few seconds in `RETURN_FEE_POSTING_TRIGGERED` answer 409.
- A result for an earlier attempt is not what `awaitedReference()` names, so it is ignored, as other stale results are.
- Rejected, after review: no status at all, with the result only logged. A refused fee Posting would then leave no trace in the list.

**5. Handlers keep their shape.**
- The drop handler's default branch splits:
  - `DEPOSIT_POSTING_COMPLETED` runs `droppedAfterConfirmations` and `dropPostingTriggered` and publishes;
  - `DEPOSIT_POSTING_TRIGGERED` records the drop and waits;
  - every other status keeps today's ERROR.
- The existing `droppedAt != null` guard makes a redelivered drop do nothing.

## Risks / Trade-offs

- [A return is refused with 409 while its fee Posting is in flight.] → The Ledger answers within seconds, and the operator can return it again once it does.
- [A drop after `RETURN_FAILED` is not reversed, although the coins are still in custody.] → The issue scopes automation to drops before any return. It stays ERROR-only, as today.

## Migration Plan

None. The status columns are `VARCHAR(32)`, and the longest new value, `RETURN_FEE_POSTING_COMPLETED`, has 28 characters. Rollback means reverting the deploy. A deposit left in a `DROP_POSTING_*` or `RETURN_FEE_POSTING_*` status would then not parse, so roll back only before such a drop occurs, or map those statuses first.
