# Design

## Context

The payout Posting is built in two places in exchange-service. `Exchange.payoutPostingRequested`, the action of the `PAYOUT_COMPLETED` to `PAYOUT_POSTING_TRIGGERED` transition, computes its figures into a `PayoutPostingRequested` event: the amount paid out, the network fee and the Margin (today `grossProceeds() - paidOut`). `ExchangeEventMapper.toPostingRequest(PayoutPostingRequested)` turns those figures into debit and credit pairs, leaving out a pair whose figure is zero. The event is mapped to the Posting request in the transaction that publishes it, so nothing persisted holds its shape.

Each completed `VenueOrder` keeps its Venue fee in the receive Asset (the order result consumer dead-letters a fee in another Asset), and its fill Posting already debits `VENUE_FEES` and credits `VENUE` with it.

## Goals / Non-Goals

**Goals:**
- The payout Posting's legs and order as in the issue's table (see specs).
- Every figure is computed in the aggregate; the mapper only lays out pairs.

**Non-Goals:**
- Restating Postings already recorded for Exchanges paid out before this change.

## Decisions

- **The event carries the Venue fees as a figure of its own.** `PayoutPostingRequested` gains `venueFees`, the sum of the Venue fees of every completed Venue Order (`Exchange.venueFees()`, beside `grossProceeds()`). The withheld network fee is the same figure as the network fee paid, so it needs no second field; the mapper adds both `NETWORK_FEES` pairs from `networkFee`. Alternative: let the mapper derive the Margin from the other figures. Rejected: the Margin is a domain figure and the aggregate already computes it.
- **The Margin is what is left owed to the Guest.** `margin = grossProceeds - paidOut - networkFee - venueFees`. Since the payout amount is `(gross - venueFees) x (1 - rate)` rounded down and `paidOut = payout - networkFee`, this is the Margin plus the rounding, never negative. A payout that is not positive never reaches this step (`PAYOUT_FAILED`).
- **The legs follow the issue's order**: paid out, network fee paid, network fee withheld, Venue fees withheld, Margin. Tests compare entry lists in order.
- **The fee-account netting is tested from the aggregate's own events.** A mapper test maps the fixtures' fill Posting and payout Posting events, each as the state machine publishes them, and sums each account's debits less credits in the receive Asset: `OWED_TO_GUESTS`, `VENUE_FEES` and `NETWORK_FEES` net to zero.

## Risks / Trade-offs

- [The fee accounts' balances read differently before and after the change] → Only Postings recorded from now on use the new legs; no balance is restated, as the proposal's Impact says. No production Exchange has been paid out yet.
- [Ten entries in one Posting, `NETWORK_FEES` on both sides] → Every leg is a debit and a credit of one figure, so the Posting balances in the receive Asset, and ledger-service accepts any balanced list of two or more entries (ledger-postings spec). No ledger-service change is needed.
