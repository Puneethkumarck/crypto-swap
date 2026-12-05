## Why

An Exchange that cannot complete before the sweep must be refunded to the Refund Address the Guest gave at creation, with no action from them (#3, stories 51, 52, 56, 57, 59, 60 and 89). Today a screened deposit is always swept, whatever its amount: a Guest who sent less than the pair's minimum or more than its maximum is exchanged anyway. #30 adds the refund path and its first cause, an amount received outside the pair's limits. The decisions on the issue (comment of 2026-12-05) settle how the Workflow reads the pair's limits and the network fee, and what happens without a Refund Address or with a deposit too small to return.

## What Changes

- **ADR-0024 amended: "a fresh Estimate before the sweep".** Two more synchronous reads are admitted, each by one Activity: the pair's terms from venue-service (the read the Estimate API makes), by the Activity that checks the amount received, and custody-service's network-fee estimate for a BTC or ETH refund, by the Activity that requests the refund. Each keeps #24's conditions: a 4xx or an unusable answer is not retried, other failures are retried a bounded number of times, and then the Exchange stops for an operator. #32's drift check will reuse the same read. ADR-0008's refinement note, the harness and the funding-address port's comment are brought in line.
- **The amount received is checked before the sweep.** After a proceed decision, an Activity reads the pair's current minimum and maximum. An amount within them, bounds included, goes on to the sweep on the amount received, as today. One outside them is refunded. A read that fails for good stops the Exchange for an operator in `SWEEP_FAILED`, as an unreadable funding address does.
- **The refund.** One `REFUND` transfer request to custody-service, keyed by the Exchange ID, reference `{exchangeId}:REFUND_TRIGGERED`, to the Refund Address. custody-service sends it from the Asset's deposit wallet, where the Deposit Address is. For BTC and ETH the amount is the deposit less custody-service's fee estimate. USDT and USDC are refunded whole, since their fee is paid in ETH. No Margin is taken.
- **Statuses.** While the refund is in flight the Status is Failed with the reason `AMOUNT_OUTSIDE_LIMITS`. When custody-service confirms the transfer it is Refunded, with the refund's hash. A failed transfer, a wait past `EXCHANGE_REFUND_TIMEOUT` (2 hours), or a fee estimate that cannot be read stops the Exchange for an operator in `REFUND_FAILED` (Failed, `delayed` true), logged at ERROR. A late confirmation is still applied.
- **Deposit too small to return.** A BTC or ETH deposit no larger than the fee estimate is not sent. The Exchange ends in `REFUND_UNAVAILABLE` (Failed) and the Guest is told nothing can be refunded. No Posting is made, so the deposit stays in `OWED_TO_GUESTS`.
- **No Refund Address on file.** No refund is requested. The Exchange stops in `REFUND_ADDRESS_MISSING` (Failed, `delayed` true), logged at ERROR, so #31 can find it and move it to Refund Pending. #30 does not add Refund Pending.
- **The refund Posting.** Once the refund is confirmed, one Posting request `{exchangeId}:REFUND_POSTING_TRIGGERED` mirrors #119's return. It debits `OWED_TO_GUESTS` the deposit, credits `CUSTODY` the amount sent and credits `NETWORK_FEES` the amount withheld. For the fee reported, in the fee's Asset (ETH for a token), it debits `NETWORK_FEES` and credits `CUSTODY`. There is no `MARGIN` entry. Its result is waited for with the Posting timeout.
- **Eight new Stages** in the Stage table and in `exchange-service-api`'s `ExchangeStage`:
  - `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `REFUND_FAILED`;
  - `REFUND_POSTING_TRIGGERED`, `REFUND_POSTING_COMPLETED`, `REFUND_POSTING_FAILED`;
  - `REFUND_UNAVAILABLE`, `REFUND_ADDRESS_MISSING`.
- **The guest read.** It answers `failedReason` and a `refund`: its state (refunding, refunded, nothing to refund, no Refund Address), the amount sent once requested, and the hash once confirmed.
- **The status page.**
  - Failed shows the reason, what happens next, and a note that network fees are deducted and no Margin is taken.
  - Refunded shows the amount refunded and the hash, linked to the block explorer for the deposit Asset's network.
- **Tests.**
  - The Stage-to-Status and transition tests are extended.
  - Redelivered results change state once.
  - Business tests play a refund through to Refunded, a deposit too small to return, and an Exchange with no Refund Address.

The refund sends funds out of custody, so under step 8.3 of `/issue-to-pr` the pull request waits for a human review and is not merged by the agent.

## Capabilities

### New Capabilities
- `exchange-refund`: how exchange-service checks the amount received against the pair's fresh limits before the sweep, and refunds a deposit outside them to the Refund Address through custody-service. It covers:
  - the fee estimate and the deposit too small to return;
  - the missing Refund Address;
  - the wait for the result, the refund transfer the Exchange keeps, and the refund Posting.

### Modified Capabilities
- `exchange-workflow`: the eight Stages, their Statuses (Failed and Refunded) and their changes in the Stage table. The Workflow checks the amount received between the screening and the sweep, and completes after the refund Posting or at an operator stop.
- `exchange-sweep`: the sweep follows a proceed decision only when the amount received is within the pair's limits. A limits read that fails for good stops the Exchange in `SWEEP_FAILED`, as a funding-address read does.
- `exchange-deposit-screening`: a proceed decision is followed by the check of the amount received, then the sweep or the refund.
- `exchange-creation`: the guest read answers `failedReason` and `refund`.
- `exchange-status-page`: Failed shows the reason, what happens next and the fee note; Refunded shows the refund's amount and hash, linked to a block explorer.

## Impact

- **exchange-service.** The changes are:
  - the Exchange aggregate (Stages, refund reason and refund transfer, refund steps) and `ExchangeCommandHandler`;
  - a domain service that checks the amount received through the `Estimator`, and one that requests the refund;
  - a new port and custody-service adapter for the refund's fee estimate, which never retries by itself;
  - two Activity interfaces, a new method on `SweepActivities`, and the Workflow;
  - the outbox mapping of the `REFUND` transfer request and the refund Posting;
  - a `refund_reason` column and a `refund` JSON column (Flyway `V9`), `EXCHANGE_REFUND_TIMEOUT`, and the guest mapper.
- **exchange-service-api.** `ExchangeStage` gains eight values. `ExchangeResponse` gains the optional `failedReason` (`FailedReason`) and `refund` (`RefundResponse`, `RefundState`), added last with the earlier constructors kept. All changes are additive and checked by japicmp; the OpenAPI document and the website's generated client follow.
- **website.** The status page's Failed and Refunded sections, and their tests.
- **docs.**
  - ADR-0024 is amended, and ADR-0008's note follows.
  - The `docs/agents/harness.md` exchange-service row is updated.
- **Other services.** No change to custody-service or ledger-service. custody-service already takes `REFUND` requests (an Exchange ID and a destination, no deposit fields) and answers on the transfer result topic, and the ledger accounts exist. The payout Posting is not touched (#126 edits it in parallel).
- **Merge.** The pull request waits for a human at step 8.3, because a refund sends funds out.
