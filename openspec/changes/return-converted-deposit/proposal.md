## Why

#40's return from the Venue works only while nothing has been converted. When the payout fails, or nothing could be paid out, a fully converted deposit sits on the Venue in the receive Asset and the Exchange waits in `PAYOUT_FAILED` with only a payout retry on offer (#209, slice 1 of #166). The decisions are in #166's comments of 2026-12-11 and 2026-12-12: we sell the proceeds back, carry the round-trip loss as a write-off an operator approves (ADR-0031), and return the swept deposit less the network fee.

## What Changes

- `RETURN` is offered from `PAYOUT_FAILED` when the payout failed or was never requested, not after a timeout with no result.
- From the order the Exchange reads Failed with refund `REFUNDING` of the swept amount; with no Refund Address it waits in `VENUE_RETURN_ADDRESS_MISSING` (Refund Pending) as #40's return does, and the sell-back starts once an address is set.
- A sell-back Venue Order sells the receive Asset back, numbered after the forward orders; its Posting also withholds the forward orders' Venue fees. A rejected sell-back, a tradable remainder, a timeout or a refused Posting stops for an operator's `RETRY`.
- The shortfall is recorded as a pending write-off (`LOSSES`/`OWED_TO_GUESTS`) through the outbox and the return waits for it; its posted or rejected result signals the Workflow. A surplus is posted to `MARGIN`.
- Then #40's screened withdrawal and Posting return the swept amount.
- Twelve new Stages, all Failed: `VENUE_SELL_BACK_*`, `VENUE_SELL_BACK_POSTING_*`, `VENUE_RETURN_SHORTFALL_*`, `VENUE_RETURN_SURPLUS_POSTING_*`.
- The Workflow change is behind `Workflow.getVersion`; three new histories.

## Capabilities

### New Capabilities

### Modified Capabilities

- `exchange-operator-recovery`: the return after the payout, the sell-back, the shortfall and surplus, and the withdrawal.
- `exchange-workflow`: the new Stages, their Status and their Stage changes.
- `write-offs`: a converted return's shortfall write-off signals its Exchange.

## Impact

- exchange-service only: `Exchange`, `ExchangeCommandHandler`, `ExchangeOperatorCommandHandler`, `WriteOff`, the write-off handlers, the outbox publisher and handler, `ExchangeEventMapper`, `ExchangeWorkflowImpl` and its Activities, the ops API's `ExchangeStage`, the guest mapper.
- No change to venue-service (`PlaceVenueOrderCommand` takes either direction) or ledger-service (`LOSSES` takes any credited account but itself).
- Sends funds out (a withdrawal), so the pull request waits for a human (issue-to-pr step 8.3).
