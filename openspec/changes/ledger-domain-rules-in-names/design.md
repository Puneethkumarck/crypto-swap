## Context

The same approach as #157, #158 and #159. The deleted comments are read from `git show dd0dc69c -- ledger-service` and matched to today's code by content.

## Decisions

1. A private nested enum `Account.Counts` names what each account counts (`WHAT_WE_HOLD`, `WHAT_WE_PAY`, `WHAT_WE_EARN`, `WHAT_WE_OWE`) and the side on which such a balance is positive (`balancePositiveOn`). Each `Account` constant is declared with what it counts. Its normal side follows from that, so the four kinds, and not the eight accounts, carry the debit or credit choice. `Account.normalSide()` keeps its signature.
2. The one-line comments on each constant described what the account holds rather than a rule: they named the same kind as the constant, as "Coins in our account on the Venue" does for `VENUE`. Two said more than the name: `HOLDING_WALLET` holds unclaimed funds, and `OWED_TO_GUESTS` is made of deposits in transit, refunds pending and unclaimed funds. Those are descriptions of a balance, not rules, so under #151 ("act only where a comment stated a rule") they are left to git history; each account still sits in the kind its comment gave it.
3. ledger-service-api's `Account` lost only "The accounts of the Ledger", which repeated its name.

## Risks / Trade-offs

- [A constant gets the wrong side.] → Every constant keeps its side: `CUSTODY`, `VENUE`, `HOLDING_WALLET`, `NETWORK_FEES` and `VENUE_FEES` debit, `MARGIN`, `OWED_TO_GUESTS` and `OWED_TO_UNKNOWN_SENDERS` credit. `AccountTest` pins every account's side in declaration order, and `LedgerProperties` reads `normalSide()` for every account; both run unchanged.
