## Why

A cooldown deposit whose Exchange has no Refund Address stops in `REFUND_ADDRESS_MISSING` with an ERROR line and keeps the Deposit Address for ever. The Guest is not asked for an address, and nothing ever moves the funds. #140's split (decision 2026-12-10, points 2 and 4) and #33's decision 4 call for the Exchange's own treatment (#31, #34, #135) for each such deposit: wait in Refund Pending, move to the holding wallet, and accept the claim at any time (#170, 140c). The three decisions recorded on #170 on 2026-12-11 settle what the issue leaves open.

## What Changes

- **Refund Pending overlay.** A cooldown deposit waiting for a Refund Address makes the Exchange read Refund Pending on top of its Stage's Status. A Verifying overlay (an open irregular deposit, or a cooldown deposit under review) wins over it. The overlay publishes a Status change when the first such deposit starts waiting and when the last stops, so the Guest is notified. The Status then returns to the Stage's own.
- **One Refund Address serves every waiting deposit.** The Guest's address (`POST /v1/guest/exchanges/{exchangeId}/refund-address`) and an operator's (`POST /ops/v1/exchanges/{exchangeId}/refund-address`) are wanted while any cooldown deposit waits for one, whatever the Stage, Finished and Expired included. Once given, the address is the Exchange's one Refund Address. Each waiting deposit's Workflow is told, and each deposit is refunded: from the Deposit Address if not moved, from the holding wallet if moved.
- **A holding move for each deposit.** Each waiting cooldown deposit gets its own holding-move timer (`EXCHANGE_HOLDING_MOVE_DELAY`, 7 days by default), fee read, move, Posting and claim, as #34 does for the Exchange's own deposit. The references follow the extra-deposit form with new steps `HOLD`, `HELD`, `CLAIM` and `CLAIMED`. Accounts and amounts are as #34's.
  - A deposit too small to move, or too small to refund after the move, settles as nothing to refund.
  - The deposit keeps the Deposit Address until its move Posting's result is applied. From then the cooldown restarts, and the address can be released while the claim stays open.
- **When an address counts as late** (decision 1 on #170). Once a move has been requested for any deposit of the Exchange, a Guest's Refund Address is held for an operator, as #135 does. That covers the Exchange's own `HOLDING_*` move and any cooldown deposit's move, failed moves included. `POST /ops/v1/exchanges/{exchangeId}/held-refund-address` then releases or refuses it for the Exchange. A release serves every waiting deposit.
- **A failed move stops that deposit only** (decision 3 on #170). The other waiting deposits still take an address. Only when no waiting deposit's Workflow could be told is the address refused, as #34 refuses in `HOLDING_MOVE_FAILED`.
- **Timeouts and operator stops.**
  - Each new wait has a timeout:
    - the move and the claim: `EXCHANGE_REFUND_TIMEOUT`
    - the Postings: the Posting timeout
  - Each new stop is offered for an operator's retry or close (#39's actions), as for the other steps of a cooldown deposit.
- **Rows already stopped at deploy** (decision 2 on #170). A cooldown deposit #168 left in `REFUND_ADDRESS_MISSING` joins the wait, with its holding-move delay counted from when the migration runs.
- **Status page.** The guest read gains `laterDeposits`, the Exchange's cooldown deposits past their Posting, each with its amount, received time and refund state. The website lists them, so the Guest sees a later deposit returned. The page's Refund Address form shows while a later deposit waits for one, under a Finished or Expired Exchange too. A deposit under review reads only as "being checked", never why.
- **Ops Console.**
  - The extra-deposit view shows each deposit's holding move and claim.
  - A search by Refund Pending finds Exchanges under the overlay.
- **Workflow.** The extra deposit's Workflow gains a timed wait for the holding move and for the address release after the move. It is guarded by a Workflow version, so histories in flight replay unchanged.

## Capabilities

### New Capabilities

- `cooldown-deposit-refund-pending`: a cooldown deposit with no Refund Address. It covers the wait, its overlay, the holding move with its Posting, timeouts and operator stops, the claim from the holding wallet, the Refund Address serving every waiting deposit, the late hold, the rows at deploy, and the business tests.

### Modified Capabilities

- `extra-deposits`:
  - A cooldown deposit with no Refund Address now waits instead of stopping at ERROR.
  - The overlay requirement gains Refund Pending.
  - The reference steps gain `HOLD`, `HELD`, `CLAIM` and `CLAIMED`.
  - Operator orders and drops on the new states.
  - The address is released after a move.
- `exchange-refund`: the Guest's and the operator's Refund Address are wanted while a cooldown deposit waits, including on a Finished or Expired Exchange.
- `exchange-status-page`: the later-deposit list and the Refund Address form under a Refund Pending overlay.
- `ops-console-exchanges`: the extra-deposit view's holding fields, and the search by Refund Pending.

## Impact

- **exchange-service:**
  - Domain:
    - `ExtraDeposit`: the holding statuses, steps, references, `awaitingAddressSince`, the move and claim, and nothing to refund.
    - `Exchange`: the overlay, the address wanted, the late hold, telling the waiting deposits, and the release after a move.
    - The extra-deposit stepper and activities.
  - `ExtraDepositWorkflowImpl`: a versioned timed wait.
  - Persistence: a migration (V26) adding `awaiting_address_since` and holding-transfer columns to `exchange_extra_deposit`, and `refund_pending_extra_deposits` to `exchange`, backfilled for the rows already waiting.
  - `-api`:
    - the guest `laterDeposits`
    - `ExtraDepositStatus` values
    - the Ops `OpsExtraDepositResponse` holding fields
  - The OpenAPI documents.
- **custody-service and ledger-service:** no change. Their transfer purposes `MOVE_TO_HOLDING` and `REFUND_FROM_HOLDING`, and their accounts `HOLDING_WALLET`, `OWED_TO_GUESTS` and `NETWORK_FEES`, are used as they are, under per-deposit references.
- **website:** the regenerated API types, the later-deposit list, and the Refund Address form under the overlay.
