## Why

#209 returns a deposit that was fully converted before its payout stopped. A deposit whose conversion stopped part way, after a part-filled forward order that was then rejected or at the order cap, waits in `VENUE_ORDER_FAILED` with both Assets on the Venue and only a `RETRY` on offer: #40's return is refused once anything was sold (#210, slice 2 of #166). The decisions are #166's: sell the proceeds back, carry the round-trip loss as a write-off an operator approves (ADR-0031), and return the swept deposit less the network fee.

## What Changes

- `RETURN` is offered from `VENUE_ORDER_FAILED` when the sweep's Posting was recorded, every forward order has a result, at least one sold something, and the completed orders' proceeds less their Venue fees are positive. #40's return still applies when every order failed.
- The order then runs #209's return: the sell-back of the proceeds, the shortfall write-off or surplus Posting, the Refund Address's screening and the withdrawal of the swept amount, with the same Stages, references, stops and retries.
- The yield is the sell-backs' proceeds plus the send Asset still owed to the Guest: the swept amount less what the forward orders sold and less any leftover they posted to `MARGIN`. That leftover stays in `MARGIN` and is part of the shortfall.
- The refused, retried, then posted shortfall write-off moves the return on (decided on #166, 2026-12-12).
- The Workflow routes the order to the sell-back from a recorded Activity result, and marks the branch with `Workflow.getVersion`; two new histories.

## Capabilities

### New Capabilities

### Modified Capabilities

- `exchange-operator-recovery`: the return offered after a part conversion, the yield with the unsold send Asset, the histories and business tests.
- `exchange-workflow`: `VENUE_ORDER_FAILED` goes to `VENUE_SELL_BACK_TRIGGERED`.
- `write-offs`: a converted return's shortfall write-off signals its Exchange also after a refused Posting is retried.

## Impact

- exchange-service only: `Exchange`, `ExchangeCommandHandler` (`carryOutRecovery`), `RecoveryKind`, `ExchangeWorkflowImpl`, workflow histories, and tests.
- No change to venue-service, ledger-service, the Stages or the database; one new Stage change.
- Sends funds out (a withdrawal), so the pull request waits for a human (issue-to-pr step 8.3).
