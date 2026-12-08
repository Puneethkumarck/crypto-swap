# Proposal

## Why

An Exchange in Refund Pending with no Refund Address waits for the Guest with no deadline, so its Deposit Address never goes back to the pool (#34). ADR-0004 bounds that: after 7 days the deposit moves to the single holding wallet, the Ledger records it there as owed to the Guest, and the address is released into its cooldown. The claim does not expire. The decisions in #34's comment of 2026-12-08 govern where the issue is silent.

## What Changes

- The Workflow's wait for a Refund Address gets a durable timer: the configured holding-move delay (`EXCHANGE_HOLDING_MOVE_DELAY`, 7 days) from when the Exchange entered `REFUND_ADDRESS_MISSING`.
- When it fires with no Refund Address on file, an Activity reads custody-service's network-fee estimate for BTC and ETH, as the refund's request does, and publishes custody-service's `MOVE_TO_HOLDING` transfer request (reference `{exchangeId}:HOLDING_MOVE_TRIGGERED`) for the deposit less the fee; USDT and USDC move whole. A deposit no larger than twice the fee estimate (the move's and the refund's) moves nothing: the Exchange goes to `REFUND_UNAVAILABLE` and the Guest is told there is nothing to refund. A Refund Address on file when the timer fires is refunded as today.
- New Stages, each reading Refund Pending: `HOLDING_MOVE_TRIGGERED/_COMPLETED/_FAILED`, `HOLDING_POSTING_TRIGGERED/_COMPLETED/_FAILED` and `HOLDING_REFUND_TRIGGERED`. The move is a request and a result with a timeout and an operator stop (ADR-0024). Its Posting (`HOLDING_WALLET` debit and `CUSTODY` credit of the amount moved, the fee withheld from the Guest, the network fee) is the same.
- Once the move's Posting result is applied, or nothing could be moved, the Deposit Address cooldown starts and the address is released (#33), while the Workflow goes on waiting with no deadline for the Refund Address.
- A Refund Address given after the move, by the Guest or by an operator (#42), is refunded from the holding wallet: `REFUND_FROM_HOLDING` for the amount moved less the fee, in `HOLDING_REFUND_TRIGGERED` (Refund Pending), then Refunded as any refund, and its Posting credits `HOLDING_WALLET` instead of `CUSTODY`.
- ADR-0024 is amended to admit the fee-estimate read for the Activity that requests the move.

## Capabilities

### New Capabilities

- `unclaimed-funds`: the move of an unclaimed deposit to the holding wallet after Refund Pending's delay, its Posting, the release of the address, and the later refund from the holding wallet.

### Modified Capabilities

- `exchange-refund`: the wait for a Refund Address has a deadline, the address is wanted in the holding Stages too, and a refund after the move goes out from the holding wallet.
- `exchange-workflow`: new Stages, their Status, and their transitions.
- `deposit-address-cooldown`: the cooldown also starts after the move's Posting result, or when the deposit was too small to move.

## Impact

- exchange-service only: domain (`Exchange`, a new move transfer copy, new Stages), the Workflow and its Activities, the event mapper (custody-service transfer request, ledger-service Posting request), persistence (one JSON column, a Flyway migration), configuration (`EXCHANGE_HOLDING_MOVE_DELAY`), and business tests. custody-service already accepts `MOVE_TO_HOLDING` and `REFUND_FROM_HOLDING`, and ledger-service's `HOLDING_WALLET` account exists, so no other service changes.
- No change to the guest API or the website: the holding Stages read Refund Pending with refund state `NO_REFUND_ADDRESS`, and a deposit too small to move reads Failed with `NOTHING_TO_REFUND`, as today.
- Open Workflows that reached the refund (waiting for an address, or with a refund, its Posting or its cooldown under way) fail replay, as an Activity of `refund()` changed; as for #33, the pull request carries a deploy note (Workflow versioning is #132).
- The move and the refund send funds out, so the pull request waits for a human (step 8.3 of `/issue-to-pr`).
