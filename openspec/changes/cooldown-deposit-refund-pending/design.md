## Context

This change is built on #169's branch (PR #184), because the Refund Pending overlay ranks below #169's `DEPOSIT_REVIEW` Verifying overlay. It merges after #184.

#168 stops a cooldown deposit with no Refund Address in `REFUND_ADDRESS_MISSING` at ERROR. Its Workflow then waits on a `changed` signal with no result wait (`ExtraDepositWorkflowImpl`: `awaited == null`). The Exchange's own path for the same situation is built by three earlier changes:
- the Refund Address form and route (#31)
- the timer, move, Posting and claim (#34, unclaimed-funds)
- the hold of a late address (#135)

That path works on the Exchange's single `HoldingMove` and its `HOLDING_*` Stages. The three decisions recorded on #170 (2026-12-11) govern what the issue leaves open.

## Goals / Non-Goals

**Goals:**
- Each waiting cooldown deposit gets #34's behaviour on its own record.
- One Refund Address serves every waiting deposit, with #135's hold applied Exchange-wide.
- Histories in flight replay unchanged.

**Non-Goals:**
- No change to custody-service or ledger-service.
- No change to the Exchange's own holding path.
- No new operator action: retry and close (#39) cover the new stops, and the held-address route (#135) covers the late address.

## Decisions

### 1. States on the extra-deposit record, not a second Exchange-level move

`ExtraDeposit.Status` gains these states:
- `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, `HOLDING_MOVE_FAILED`
- `HOLDING_POSTING_TRIGGERED`, `HOLDING_POSTING_COMPLETED`, `HOLDING_POSTING_FAILED`
- `HOLDING_REFUND_TRIGGERED`, `HOLDING_REFUND_COMPLETED`, `HOLDING_REFUND_FAILED`
- `HOLDING_REFUND_POSTING_TRIGGERED`, `HOLDING_REFUND_POSTING_COMPLETED` (settled), `HOLDING_REFUND_POSTING_FAILED`
- `NOTHING_TO_REFUND` (settled)

`Step` gains four values:

| Step | Entered in | Waits for |
|---|---|---|
| `HOLD` | `HOLDING_MOVE_TRIGGERED` | a transfer |
| `HELD` | `HOLDING_POSTING_TRIGGERED` | a Posting |
| `CLAIM` | `HOLDING_REFUND_TRIGGERED` | a transfer |
| `CLAIMED` | `HOLDING_REFUND_POSTING_TRIGGERED` | a Posting |

They reuse `referenceOf`, `awaitedStep`, the result appliers, the timeouts and `offersRetry`, which #39 already drives generically.
- The step names stay within 11 characters, so `{36}:X{10}:{STEP}:{999}` fits 64.
- The amounts and fees of the move and the claim are kept as two transfer copies on the record. They are stored as JSON columns, as the return transfer is.
- *Alternative:* a list of `HoldingMove`s on the Exchange. Rejected: it would duplicate the record's result routing, and the reference would no longer name its record.

### 2. The timer lives in the record's Workflow, guarded by a version

When the record waits for an address and has no move requested, `next()` returns a step whose `wakeAt` is `awaitingAddressSince + holdingMoveDelay`. After the move Posting, if the address is not yet released, `wakeAt` is the cooldown's end instead.

The Workflow, behind `Workflow.getVersion("cooldown-refund-pending", DEFAULT_VERSION, 1)`, runs `Workflow.await(until wakeAt, changes > seen)`. On a timeout it calls a new Activity, `wakeUp(exchangeId, transferId)`, which decides from the record and does one of two things:
- it requests the move (or a refund, if an address arrived unsignalled), as unclaimed-funds does;
- it runs the existing release Activity's logic.

It never compares clocks, so time-skipping tests hold.

At `DEFAULT_VERSION`, the old untimed wait runs. That is how the 4 recorded histories, and rows stopped before deploy, replay (decision 2 on #170). Such a Workflow takes the timed wait on its next loop after a change, because `getVersion` is evaluated on each loop iteration. Temporal records the first value for the change ID, so the version is read once per execution. Rows from before deploy therefore keep the untimed wait until an address or an operator acts. That is what the spec says.

*Alternative:* a separate timer Workflow per record. Rejected: two Workflows would race on the record.

### 3. "Waiting for an address" and the overlays

`ExtraDeposit.awaitsRefundAddress()`: `COOLDOWN`, not below the minimum, no Refund Address on file, and the status is one of these:
- `REFUND_ADDRESS_MISSING`
- `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, `HOLDING_MOVE_FAILED`
- `HOLDING_POSTING_*`

The Exchange's address is passed in, since the record does not hold it.

`Exchange.status()`:
1. Verifying, if `overlaidExtraDeposits() > 0`, as #169 has it.
2. Otherwise Refund Pending, if any record awaits an address.
3. Otherwise the Stage's own Status.

`ownStatus` is set whenever an overlay applies. The Status change is published by the existing before/after comparison in `onExtraDeposit` and in the Refund Address changes.

A new column, `exchange.refund_pending_extra_deposits`, is written from the waiting count, as `open_extra_deposits` is. `ExchangeSummary.status()` and the search specification apply the same order.

### 4. The Refund Address across records

`Exchange.awaitsRefundAddress()` widens: the Stage's own rule, or any record that awaits an address and could be told (that is, not in `HOLDING_MOVE_FAILED`), with none on file and none held.

`Exchange.lateClaim()`: the Stage is in `LATE_CLAIM_STAGES`, or any record has entered `HOLDING_MOVE_TRIGGERED` or `HOLDING_MOVE_FAILED` at least once.

`giveRefundAddress`:
- holds the address when `lateClaim()`;
- otherwise puts it on file and publishes one `ExtraDepositChanged` for each waiting record, plus `RefundAddressGiven` only when the Stage's own rule wanted it.

`setRefundAddress` (operator) and `decideHeldRefundAddress(RELEASE)` publish the same set.

`ExchangeChangeResult` carries a single event today. It gains a list form so one transaction can publish several. The handler publishes each through the outbox.

`refundAddressSettable()` admits Finished and Expired while a record awaits an address. `holdsALateRefundAddress()` is true whenever a held address exists and `lateClaim()`, so the existing `/held-refund-address` route works unchanged.

### 5. The refund picks its source from the record's state

`dueSteps` for a record that has an address on file:
- `REFUND_ADDRESS_MISSING`: as `REFUND_DUE` today, a fee read, then `RETURN_DEPOSIT`.
- `HOLDING_POSTING_COMPLETED` or `_FAILED`: a fee read, then `REFUND_FROM_HOLDING` (`CLAIM`).
- Earlier holding states: wait, and claim once the move Posting's result is applied, as unclaimed-funds does for a release during the move.

`needsRefundFee` covers both cases.

### 6. Address release after the move

Today `keepsTheAddress()` is `!isSettled()`. It becomes false once the move Posting's result is applied. `restartsTheCooldown()` is true at that moment, and the cooldown end moves in that transaction, as on settlement.

At the cooldown's end, the record's Workflow wakes up (decision 2) and runs the release Activity's existing logic, which:
- does nothing once the address is released or the end has moved;
- holds the address for a record that keeps it;
- otherwise releases it.

A later claim does not restart the cooldown.

### 7. Guest read

`ExchangeResponse` gains `@Nullable List<LaterDepositResponse> laterDeposits`, which is NON_EMPTY-included. Each entry has an amount, `receivedAt`, and a `LaterDepositRefundState`, an enum of its own that adds `CHECKING`, with `RefundResponse`-like fields. A separate enum stops the website from ever showing a review reason.

The guest mapper derives the state from the record and the Exchange (address on file or held).

### 8. Migration V26

V26 adds these columns to `exchange_extra_deposit`:
- `awaiting_address_since TIMESTAMP(6) NULL`
- `holding_move JSON NULL`
- `holding_refund JSON NULL`

It adds `refund_pending_extra_deposits INT NOT NULL DEFAULT 0` to `exchange`. It then backfills:
- `awaiting_address_since = CURRENT_TIMESTAMP(6)` for `COOLDOWN` rows in `REFUND_ADDRESS_MISSING`;
- the count for their Exchanges, when no Verifying overlay applies, as V25 did for `open_extra_deposits`.

## Risks / Trade-offs

- **[A Workflow at the old version never moves a deposit stopped before deploy until something changes it]** → The spec says so. Operators see the record waiting, and #168 merged on the same day, so few such rows can exist.
- **[Several events in one transaction]** → `ExchangeChangeResult` with a list: each is an outbox row in the same transaction. Consumers are idempotent per Workflow.
- **[custody-service accepts a second `MOVE_TO_HOLDING` from one Deposit Address]** → Its dedupe is on the reference only (`uq_transfer_reference`). A business test plays two deposits.
- **[Size]** → This is #34 again per record. Tasks are grouped so each group's tests run alone.

## Migration Plan

V26 deploys with the code. Rollback leaves the new columns unused. Records already moved would need an operator, as for any holding move.
