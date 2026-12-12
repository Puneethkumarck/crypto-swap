## Context

An Exchange that converted and then stopped at the payout holds the receive Asset on the Venue. `ExchangeWorkflowImpl.payOut` discards how the payout stop ended, so only a `RETRY` can move it. #40's return (`VENUE_RETURN_*`) withdraws the swept amount in the send Asset and posts it with the payout's legs. A write-off (ADR-0031, #186) is recorded through `WriteOffDue` and the outbox (#188), approved by an operator, and posted under `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`.

## Goals / Non-Goals

**Goals:** the issue's acceptance criteria, end to end, behind a Workflow version.

**Non-Goals:** a part-converted deposit (`VENUE_ORDER_FAILED` after a part fill or at the cap): #210. Reading the Venue's balance before the withdrawal (ADR-0024's closed list).

## Decisions

1. **Own Stages, shared order list and references.** The sell-back has its own twelve Stages rather than reusing `VENUE_ORDER_*`, whose code reprices toward a cap and maps to Exchanging. Each new Stage maps to Failed, as the spec's "every Stage maps to exactly one Status" requires. The sell-back orders join `venueOrders` (a `VenueOrder` already carries the Asset it sells and the Asset it receives), so they number after the forward orders and use `referenceOf(VENUE_ORDER_TRIGGERED, n)` and `venueOrderPostingReference(n)`. A sell-back is told from a forward order by its amount's Asset being the pair's receive Asset. The existing `RETURN` guard (every order failed) therefore never admits a second return mid-sell-back.
2. **No Refund Address waits before the sell-back.** One Stage, one Status means the sell-back Stages cannot read Refund Pending when no address is on file. So a `RETURN` with no Refund Address moves to #40's `VENUE_RETURN_ADDRESS_MISSING`, which already holds a Guest's address for the operator and resumes on an operator's address or `RETURN`. From there a converted Exchange starts the sell-back instead of the screening. The receive Asset waits on the Venue meanwhile, as #40's coins do. Alternative: sell back first and wait for the address afterwards, rejected because the sell-back Stages would read Failed with no address on file, against the issue.
3. **The guard uses the recorded cause.** `returnOffered()` in `PAYOUT_FAILED` checks the payout transfer: absent (nothing to pay out) or `FAILED`. A timed-out payout stays `REQUESTED` until a late result, so a late failure makes the return offered.
4. **Shortfall through the outbox, its result back as a signal.** Applying the last sell-back Posting moves the Exchange to `VENUE_RETURN_SHORTFALL_TRIGGERED` and publishes `WriteOffDue` (one aggregate per transaction, as #188 learned). `WriteOff` publishes `ShortfallWriteOffSettled` when an approved write-off's Posting is recorded or a write-off is rejected, only when its origin is a shortfall's; the outbox signals the Exchange's Workflow, which buffers it like Posting results and applies it in an Activity checked against the current origin. The origin's number is how often the Exchange entered `VENUE_RETURN_SHORTFALL_TRIGGERED`. A refused write-off Posting is retried on the write-off (`/posting-retry`), so the Exchange keeps waiting.
5. **Surplus as its own Posting.** It mirrors the sell-back Posting's stop and retry (the issue is silent on its failure). Assumption recorded here and in the pull request.
6. **Withdrawal reuses #40.** `VENUE_SELL_BACK_POSTING_COMPLETED`, `VENUE_RETURN_SHORTFALL_COMPLETED` and `VENUE_RETURN_SURPLUS_POSTING_COMPLETED` go to `REFUND_SCREENING_TRIGGERED`; from there #40's screening, `VENUE_RETURN_*` withdrawal, retry and Posting run unchanged, for the swept amount.
7. **Workflow version.** `payOut` returns whether a `RETURN` ended it, from both the failed-payout path and the nothing-to-pay-out path. The return branch calls `Workflow.getVersion("converted-returns", DEFAULT_VERSION, 1)` lazily and caches it, as `screensVenueReturns` does. No recorded history reaches a `RETURN` at the payout, so the old branch is never taken; it keeps today's behaviour.
8. **Guest read.** In the new Stages `failedReason` is `EXCHANGE_FAILED` and the refund is `REFUNDING` with the swept amount until a `venueReturn` exists. `isDelayed` adds the four new `_FAILED` Stages.

9. **Decided at apply (2026-12-12).** A sell-back that completes having sold nothing (so it has no Posting) stops in `VENUE_SELL_BACK_FAILED` like a remainder after a Posting, so the table adds `VENUE_SELL_BACK_COMPLETED` → `VENUE_SELL_BACK_FAILED`. The forward orders' Venue fees are withheld on the first sell-back Posting requested, whatever its number. `RETURN` from `PAYOUT_FAILED` is offered only while the forward proceeds less their fees are positive: a `VenueOrder` needs a positive amount, and no decision covers a return with nothing to sell. The twelve new Stages read Failed; the Refund Address's screening reads Refund Pending as #40's does, while the refund amount stays the swept amount throughout. A converted return is told by a forward order (one whose amount is in the send Asset) having completed; every sum over `venueOrders` filters by direction.

## Risks / Trade-offs

- [The Venue may hold less of the send Asset than the swept amount after a shortfall] → the withdrawal's balance refusal is a failed return; the operator funds the Venue and retries (decision 3 of 2026-12-12).
- [The receive Asset's price moves while waiting for an address] → accepted, as for #40's waiting coins.
- [Large change] → tasks are in vertical groups, each committed and pushed.
