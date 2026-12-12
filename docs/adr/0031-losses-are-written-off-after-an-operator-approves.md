# Losses are written off after an operator approves

Some coins leave our books without a Guest or a sender to owe them to: a deposit an operator dropped after its return was sent, a fee custody charged twice, a shortfall custody reports. Until now the Ledger had no account to record them, so such a loss stayed in `CUSTODY` or `OWED_TO_UNKNOWN_SENDERS` and those balances stopped matching what custody holds (#186). We record each loss in a ninth account, `LOSSES`, and only after a person has looked at it. The user decided this on 2026-12-12.

## What this means

- **The account.** `LOSSES` is a debit-normal account in ledger-service: its balance is what we have lost, per Asset. A write-off debits `LOSSES` and credits the account the coins left (`CUSTODY`, `OWED_TO_UNKNOWN_SENDERS` or another), so the Posting balances like any other.
- **A person approves each entry.** Nothing posts to `LOSSES` on its own. exchange-service records a pending write-off with its amount, Asset, reason, subject (an Exchange ID or a Deposit Address) and the entries it would post, and logs it at ERROR. An operator approves or rejects it on the Ops Console (`/ops/v1/write-offs/{writeOffId}/approval` or `/rejection`), with an `Idempotency-Key` and a reason, and the decision is recorded in the operator audit trail in the same transaction (ADR-0026). A rejected write-off cannot be approved afterwards.
- **Posted once.** An approval posts under the fixed reference `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`, so ledger-service's idempotency records it once however often it arrives. A refused Posting waits for an operator's retry (`/posting-retry`), sent under `…:{n}` as every refused Posting is (#121).
- **Who records a write-off.** The code that finds a loss calls `WriteOffCommandHandler.record` with an origin unique to that loss, so finding it again records nothing new. #186 adds the account and the approval; the first caller comes with #188.

## Considered options

- **Post losses at once and let operators reverse mistakes.** Rejected: a wrong write-off hides a real balance until someone notices, and a reversal is a second Posting to audit.
- **Reuse `NETWORK_FEES` or a negative `MARGIN`.** Rejected: both mean something else in reports, and a loss must be visible as one.
