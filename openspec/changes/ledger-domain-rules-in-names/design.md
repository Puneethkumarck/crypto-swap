## Context

The same approach as #157, #158 and #159. The deleted comments are read from `git show dd0dc69c -- ledger-service` and matched to today's code by content.

## Decisions

1. A private nested enum `Account.Counts` names what each account counts (`WHAT_WE_HOLD`, `WHAT_WE_PAY`, `WHAT_WE_EARN`, `WHAT_WE_OWE`) and the side on which such a balance is positive (`balancePositiveOn`). Each `Account` constant is declared with what it counts. Its normal side follows from that, so the four kinds, and not the eight accounts, carry the debit or credit choice. `Account.normalSide()` keeps its signature.
2. The one-line descriptions of each account ("Coins in our account on the Venue") only repeated the constants' names; the Ledger entry in `CONTEXT.md` says what the Ledger records. They need nothing.
3. ledger-service-api's `Account` lost only "The accounts of the Ledger", which repeated its name.

## Risks / Trade-offs

- [A constant gets the wrong side.] → Every constant keeps its side: `CUSTODY`, `VENUE`, `HOLDING_WALLET`, `NETWORK_FEES` and `VENUE_FEES` debit, `MARGIN`, `OWED_TO_GUESTS` and `OWED_TO_UNKNOWN_SENDERS` credit. `LedgerProperties` and `PostingQueryHandlerTest` read `normalSide()` for every account and run unchanged.
