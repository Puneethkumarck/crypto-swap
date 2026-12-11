## Context

#39 built the per-deposit record (`ExtraDeposit`, `exchange_extra_deposit`), its Workflow (`ExtraDepositWorkflow`), its Postings and the operator's return, close and retry. #168 reuses all of it for a deposit sent after the Exchange is done with its own deposit. The decisions are #33's comment (points 2 to 4), #140's split (2026-12-10) and #39's decision F. What is out: the review of a held deposit (#169), Refund Pending and the holding move for a deposit with no Refund Address (#170), and the status page's listing (#170).

## Goals / Non-Goals

**Goals:** every same-Asset deposit after the Exchange is done gets a record, a Posting, a screening and a refund to the Refund Address on file, with the Status unchanged and the address kept until it settles, and the cooldown restarted from each settlement.

**Non-Goals:** a decision on a held deposit, a Refund Pending overlay, a holding move per deposit, any Guest-facing change.

## Decisions

### 1. A kind on the record, fixed at first sight
`ExtraDeposit.kind` is `IRREGULAR` or `COOLDOWN` (column `kind`, default `IRREGULAR` for #39's rows). It is set when the record is opened and never changes, so a transfer #39 already holds open when the cooldown starts stays irregular.

### 2. Classification
`Exchange.fitOf` keeps its order: a transfer with a record, or in another Asset, is an extra deposit of its existing or `IRREGULAR` kind. A same-Asset transfer other than the Exchange's deposit is `COOLDOWN_DEPOSIT` when the Stage's own Status is Finished or Refunded, or Expired with its cooldown started (the row's `depositAddressCooldown` is set once the late-deposit window ends). This replaces `KEEPS_THE_ADDRESS`. `DepositNotifiedHandler` records both kinds through `recordLaterDeposit`, so the Exchange Workflow is not involved, and its version-1 follower records the same way. `DepositNotifiedHandler` opens the record before any signal, so the Exchange Workflow never hears of a cooldown deposit and no Workflow code changes. The Workflow's own hold remains only for a report read between the late-deposit window's end and the cooldown's start.

### 3. Keeping the address is not opening the overlay
`countsAsOpen()` now means "opens the Verifying overlay" and is true only for an open `IRREGULAR` record. A new `keepsTheAddress()` is true for any open record, cooldown or irregular. The overlay, `verifyingReason`, the `open_extra_deposits` search column and the Status events use the first. The cooldown's hold, the held-address release and `firstOpenExtraDeposit` use the second. A cooldown record keeps the address from its creation until it is settled, dropped before posting, or below the minimum.

### 4. The cooldown record's states
After `DEPOSIT_POSTING_COMPLETED`, a cooldown record that is not below the minimum goes to `SCREENING_TRIGGERED`. Its Workflow requests a screening (`DepositScreeningRequested`, reference `{exchangeId}:X{hash}:SCREENING:{n}`) and waits `EXCHANGE_SCREENING_TIMEOUT` for the decision. Then:

- `PROCEED` or `REFUSE` → `SCREENING_COMPLETED`. Refusal also refunds, as for an Exchange's own refused deposit.
- `HOLD` → `SCREENING_HELD`, logged at ERROR (#169 decides it).

From `SCREENING_COMPLETED` the next step reads the fee and orders the refund:

- with no Refund Address on the Exchange, `REFUND_ADDRESS_MISSING`, logged at ERROR (#170);
- when the fee estimate is at least the amount or cannot be read, `REFUND_UNAVAILABLE`, logged at ERROR;
- otherwise `RETURN_TRIGGERED`, with the Refund Address as destination and the fee estimate as the amount withheld.

From there #39's return, Postings, timeouts and retries apply unchanged.

A below-minimum cooldown record is posted and stays as #39's below-minimum record does: not screened, not refunded, not keeping the address, returnable by an operator.

### 5. Drops and operator orders
- **Drops:** a drop in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `REFUND_ADDRESS_MISSING` or `REFUND_UNAVAILABLE` reverses the deposit Posting (`DROP_POSTING_TRIGGERED`), as from `DEPOSIT_POSTING_COMPLETED`.
- **Return and close:** an operator may order these in `REFUND_ADDRESS_MISSING` and `REFUND_UNAVAILABLE` (screening has let the deposit proceed), and in #39's posted states. A record still screening, or held by screening, refuses every order but retry with 409 `CSW-EXC-0040`, so the review cannot be bypassed.
- **Retry:** a screening past its timeout may be retried. It re-enters `SCREENING_TRIGGERED` and asks again under the next number, since compliance-service answers a repeated reference with nothing.

### 6. The fee read
The Activity that moves a record out of `SCREENING_COMPLETED` reads custody-service's fee estimate for BTC and ETH through `RefundFeeProvider`. The read happens outside the transaction, as `RefundRequester` does, and the step is then written in one transaction. USDT and USDC are refunded whole. ADR-0024 already admits this read for the Exchange's refund and #34's move; ADR-0024 gets a refinement line for this third use.

### 7. The restarted cooldown and who releases
When a cooldown record settles (its refund posted, or closed, or its drop posted), the cooldown's end moves to `max(endsAt, settledAt + cooldown)`, unless the address is released or the cooldown has not started. The step answer carries `releaseAt`. The record's Workflow sleeps until then and runs `releaseAddressAfterCooldown`, which acts once:

| At `releaseAt` | Result |
|---|---|
| address released already | nothing |
| the end moved later again | nothing: the later record's Workflow owns the timer |
| a record still keeps the address | the address is held for it, if not held yet; that record's close releases it (#39's rule, now counting both kinds) |
| otherwise | the address is released and the release is requested in the same transaction |

`ExchangeCommandHandler.releaseAddress`, called by the Exchange Workflow at the cooldown's original end, writes nothing and logs at INFO when the end has moved later. This holds the invariant: once the Exchange Workflow has closed, the address is released, held for an open record, or waited for by a running record Workflow.

### 8. Workflow compatibility (ADR-0030)
`ExtraDepositWorkflowImpl` gains a `screeningResult` signal and a sleep-then-Activity after a settled step that carries `releaseAt`. Neither is reachable from the recorded histories: their step answers have no `releaseAt` and no screening wait. Both replay tests stay green, and a new history records a cooldown refund. The wait's timeout is picked by a switch over `POSTING`, `TRANSFER` and `SCREENING`.

## Risks / Trade-offs

- **Held, or no Refund Address:** this differs from #33 point 3 and point 4. Until #169 and #170 a held deposit, or one with no Refund Address, reads the Exchange's own Status, with an ERROR for an operator, not Verifying or Refund Pending. #168's body says so.
- **The late-window gap** (Decision 2) leaves the old ERROR hold for a report inside one Workflow task.
