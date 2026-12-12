## Context

See proposal.md. #209 built the return of a converted deposit from `PAYOUT_FAILED`: twelve `VENUE_SELL_BACK_*`, `VENUE_RETURN_SHORTFALL_*` and `VENUE_RETURN_SURPLUS_POSTING_*` Stages, sell-backs numbered after the forward orders in `venueOrders`, a shortfall write-off signalled back to the Workflow, then #40's screened withdrawal. In `VENUE_ORDER_FAILED`, `returnOffered()` admits only an Exchange whose every order failed, and a `RETURN` there always runs #40's return, which would withdraw the swept amount with the proceeds still unsold.

## Goals / Non-Goals

**Goals:** the issue's acceptance criteria, reusing #209's Stages and Activities unchanged.

**Non-Goals:** a return from `VENUE_ORDER_POSTING_FAILED` or after a forward order timed out with no result (both still 409). A return when the forward orders sold something but their proceeds are no more than their Venue fees: there is nothing to sell back, as for #209's "Nothing to sell back", so it answers 409 and the operator retries the conversion instead.

## Decisions

1. **What counts as part converted.** A forward order (amount in the send Asset) that completed with `sold` positive. `VENUE_ORDER_FAILED` offers `RETURN` when the sweep Posting was recorded, no forward order is still `REQUESTED`, and either every order failed (#40's return) or one sold something and `sellBackAmount()` is positive (the sell-back). Orders that completed having sold nothing, with none failed or none sold, are neither: 409 as today.
2. **`returnsConvertedDeposit()` reads the forward orders.** It is true once a `RETURN` set the refund reason and the Exchange either stopped at the payout or a forward order sold something. It must be true in `VENUE_RETURN_ADDRESS_MISSING` before any sell-back exists, since it routes that Stage to the sell-back and drives the guest read's `REFUNDING` amount.
3. **One new Stage change**: `VENUE_ORDER_FAILED` → `VENUE_SELL_BACK_TRIGGERED`. `VENUE_ORDER_FAILED` → `VENUE_RETURN_ADDRESS_MISSING` exists already. `awaitsSellBackRequest()` gains `VENUE_ORDER_FAILED`; `awaitsVenueReturnRequest()` there is false for a part-converted Exchange.
4. **Yield.** `sellBackYield()` adds the unsold send Asset: swept − Σ(`sold` + `leftover()`) over completed forward orders, floored at zero. The last order's `tradableRemainder` is not read (a failed order has none). For a fully converted deposit the term is zero (each order is placed for the previous one's tradable remainder), so #209's figures and histories do not move.
5. **Routing in the Workflow from a recorded result.** `carryOutRecovery` answers a new `RecoveryKind.SELL_BACK` for a `RETURN` in `VENUE_ORDER_FAILED` on a part-converted Exchange (also when the order was already carried out). `convert()` returns how it ended (converted, returned, sold back) and handles the kind at both places a recovery ends it (the wait at the cap and the end of `untilApplied`). `run()` sends the sell-back end to #209's `returnConvertedDeposit`. Old histories recorded `RETURN`, so they replay into #40's return unchanged; the enum value is new, so no old payload carries it. The sell-back branch from here records the marker `Workflow.getVersion("part-converted-returns", DEFAULT_VERSION, 1)` and does not branch on it, as #209 did. Context7 was out of quota, so Temporal's no-marker behaviour was not read from the docs; the replay test with the old every-order-failed histories covers it.
6. **Ledger, worked through BTC→ETH with 0.5 BTC swept.** Order 1 sold 0.3 BTC for 4.8 ETH (fee 0.0048 ETH), leaving 0.19 BTC tradable and 0.01 BTC posted to `MARGIN`; Order 2 for 0.19 BTC was rejected. Sell-back 3 sells 4.7952 ETH for 0.29 BTC (fee 0.00029 BTC). `OWED_TO_GUESTS` in BTC: 0.5 − 0.3 − 0.01 + 0.29 = 0.48; the yield is 0.29 + 0.19 = 0.48, so the write-off is 0.02 and `OWED_TO_GUESTS` is 0.5 again, zero after the withdrawal. In ETH: +4.8 − 4.7952 − 0.0048 (withheld fees) = 0. `VENUE` in BTC reads 0.48971, what Binance holds; the withdrawal of 0.5 is refused for balance until an operator funds the Venue (#166 decision 3).

## Risks / Trade-offs

- [The 409 for "sold something, nothing to sell back" leaves only a conversion retry] → named in the pull request for the human to confirm.
- [Recorded histories of #40's return] → replayed unchanged; a mutation check forces the new branch to confirm they would fail.
