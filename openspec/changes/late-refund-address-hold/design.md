## Context

See proposal.md, Why. The Exchange already holds a Guest's Refund Address in one place: `VENUE_RETURN_ADDRESS_MISSING` (#40) keeps it in `heldRefundAddress`, the guest read answers `ADDRESS_HELD`, the status page says the address is being checked, and an operator's `RETURN` order releases it. After the move to the holding wallet (#34), the Workflow waits in `awaitClaim` for the Refund Address signal with no deadline, then asks the refund Activity, which reads the Exchange's `refundAddress`.

## Goals / Non-Goals

**Goals:**
- A late Guest address is held, never paid without an operator.
- An operator releases or refuses it under a key, in one audited transaction.

**Non-Goals:**
- How the operator checks ownership (#3, Out of Scope).
- A notice to the Guest on refusal. The status page answers `NO_REFUND_ADDRESS` again. The emailed notice of #41 is sent on a Status change, and none happens.
- Holding in `VENUE_RETURN_ADDRESS_MISSING` is unchanged, and still released by `RETURN`.

## Decisions

1. **"Late" means the move has started.** An address is held in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and the `HOLDING_POSTING_*` Stages.
   - Why: in all of them the refund goes from the holding wallet, and the Exchange has passed the holding-move delay. The issue keys "late" on the move.
   - The in-flight move goes to the hold, as the conservative side. The decision is made in `Exchange.giveRefundAddress`, on the Exchange the handler re-read inside its transaction. A move starting during a Guest's request is therefore settled by the row's version, not by the Activity's earlier read.
   - Alternative: hold only from `HOLDING_MOVE_COMPLETED`. Rejected: the refund of an address given while the move is in flight is equally from the holding wallet.

2. **Reuse `heldRefundAddress`.** In the holding Stages a Guest's address goes there, with its key in `refundAddressKey`, and no `RefundAddressGiven` is published.
   - `awaitsRefundAddress()` reads false while one is held. That predicate gates the Guest route, the "Refund Address needed" notice and the action-link reissue (#43), so none of them offer another address while one waits.
   - `refundAddressGivenWith` already compares a replay against the held address.
   - Alternative: a separate pending-claim field. Rejected: it would duplicate the guest read, the replay rule and the status-page state that already exist.

3. **An operator's address is never held, and still tells the Workflow when it replaces a held one.**
   - `setRefundAddress` emits `RefundAddressGiven` from its own predicate, so narrowing `awaitsRefundAddress()` would drop the signal (learnings, #34). The signal condition becomes "awaits an address, or one is held in a holding Stage, or `VENUE_RETURN_ADDRESS_MISSING`".
   - A test covers each holding Stage with a held address.

4. **One route with an outcome.** The route is `POST /ops/v1/exchanges/{exchangeId}/held-refund-address`, with body `{outcome, refundAddress, reason}`, following `review-decision`.
   - The body names the address being decided. A release meant for a refused address therefore cannot pay the one the Guest gave next (409 `CSW-EXC-0039`).
   - `RELEASE` reuses `releaseHeldRefundAddress` and publishes `RefundAddressGiven`. The Workflow's `awaitClaim`, or the move's later steps, then go on exactly as for a Guest's address today, so there is no Workflow change and no replay-test change.
   - `REFUSE` clears the held address and `refundAddressKey`. A kept key would answer 422 to the Guest's identical retry for good.

5. **Every decision is kept on the Exchange row.** `HeldRefundAddressOrder(idempotencyKey, outcome, refundAddress, reason)` is a list in a JSON column `held_refund_address_orders` (V22), as V14 keeps the operator's Refund Address orders.
   - It sits on the row, so the row's version settles a race with the Workflow or the Guest.
   - A replay compares the whole order: equal answers 200 as it stands, another body answers 422.
   - The operator is recorded only in the audit action, as for the other orders (`OperatorAction.keyed`).

6. **Error code.** `CSW-EXC-0039` `HELD_REFUND_ADDRESS_NOT_OPEN`, 409.
   - It covers both "nothing held in a holding Stage" and "another address held". A `HOLDING_MOVE_FAILED` Exchange with a held address is in the first case: no Workflow waits there, as for #42's 409.

7. **Visibility.**
   - The hold logs an ERROR "waits for an operator" line with the Exchange ID, never the address.
   - `OpsExchangeResponse` gains `heldRefundAddress`.

## Risks / Trade-offs

- **The Guest may never learn of a refusal.** No email is sent, and the guest read shows the form again. → This is a Non-Goal. The operator can reissue a link (#43), which is offered again after the refusal.
- **A held address in `HOLDING_MOVE_FAILED` cannot be decided.** → 409, as #42 does there. The move's retry (#167) leads back to a holding Stage where it can be decided. A test covers the 409.
- **A Guest's identical retry after a refusal holds the address again.** → It waits for the operator again, and no refund is sent. A test covers it.
- **A late address was paid before this change.** Existing tests and the business test asserted that. → They are rewritten to the hold, and the refund from the holding wallet is kept through the release and the operator's address.

## Migration Plan

Flyway `V22` adds a nullable JSON column; null reads as no decisions.
- **Rollout:** an address held before a rollback is ignored by the previous image. It would then accept a new Guest address, because it reads only `refundAddress`. That is the old behaviour, so nothing is lost.
- **Rollback:** the previous image does not read the column.
