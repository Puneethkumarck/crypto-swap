## Why

#26 converts the swept deposit with Venue Orders and stops there: the last fill Posting is recorded, the unsellable leftover is booked as Margin, and the Exchange Workflow completes with the proceeds still on the Venue, owed to the Guest. #28 finishes the path from Estimate to payout: the proceeds less our Margin and the fees we pay are withdrawn from the Venue to the Guest's Recipient Address (ADR-0002), and the Exchange reaches Finished. venue-service's withdrawals (#27) are merged, so the request and result contracts exist.

## What Changes

- Once the conversion ends (the last Venue Order leaves no tradable remainder and its Posting is recorded), an Activity moves the Exchange to Sending and publishes a `WithdrawCommand` through the outbox to the Recipient Address, under the reference `{exchangeId}:PAYOUT_TRIGGERED`, for the net proceeds (gross proceeds less the Venue fees of every order) less our Margin at the configured rate, rounded down. Binance takes its network fee out of the amount withdrawn, so the Guest receives that amount less the fee, as the Estimate's formula already assumes.
- A payout whose amount would not be positive is not requested: the Exchange stops for an operator in Sending.
- exchange-service consumes venue-service's withdrawal results (`venue-withdrawal-status-notifications`) and signals the Workflow, with bounded retries and a dead-letter topic. The wait has a configurable timeout (`EXCHANGE_PAYOUT_TIMEOUT`), past which the Exchange stops for an operator (ADR-0024) and a late result is still applied.
- A confirmed withdrawal moves the Exchange to Finished and publishes the Status change. A failed one stops it for an operator in Sending with `delayed` true; it is never retried automatically (#40).
- The Exchange keeps its own copy of the payout transfer: the reference, the amount requested, the Recipient Address, its state, and once reported the Venue's withdrawal reference, the transaction hash, the network fee and the amount paid out (the amount less the fee), or the failure reason.
- After confirmation, one Posting request `{exchangeId}:PAYOUT_POSTING_TRIGGERED` records the payout (`OWED_TO_GUESTS` to `VENUE`), the network fee (`NETWORK_FEES` to `VENUE`) and the Margin (`OWED_TO_GUESTS` to `MARGIN`: everything owed to the Guest in the receive Asset that the Guest did not receive), so what is owed to the Guest for the Exchange returns to zero. Its result is waited for with the Posting timeout, as every Posting is.
- The guest read answers the payout once confirmed: its transaction hash and the amount paid out. The status page shows them in Finished, the hash linked to a block explorer for the receive Asset's network and the final amount beside the Estimate.
- Six new Stages (`PAYOUT_TRIGGERED/_COMPLETED/_FAILED`, `PAYOUT_POSTING_TRIGGERED/_COMPLETED/_FAILED`) in the Stage table and in `exchange-service-api`'s `ExchangeStage`.
- A business test plays the whole path from creation to Finished as events, asserting on the public API, the Status topic and every request published.

The payout sends funds out of the Venue, so under step 8.3 of `/issue-to-pr` the pull request waits for a human review and is not merged by the agent.

## Capabilities

### New Capabilities
- `exchange-payout`: how exchange-service withdraws an Exchange's proceeds to the Recipient Address through venue-service, waits for the result, keeps the payout transfer, moves the Exchange to Sending and Finished, and records the payout, network fee and Margin in the Ledger.

### Modified Capabilities
- `exchange-workflow`: six new Stages, their Statuses (Sending and Finished) and their changes in the Stage table; the Workflow goes on from the end of the conversion to the payout and completes once its Posting result is applied or a payout step stops for an operator.
- `exchange-conversion`: the conversion's end no longer completes the Workflow; the payout follows.
- `exchange-creation`: the guest read answers the confirmed payout's transaction hash and amount paid out.
- `exchange-status-page`: Finished shows the payout hash linked to a block explorer and the final amount beside the Estimate.

## Impact

- exchange-service: the Exchange aggregate (Stages, payout transfer, payout steps), `ExchangeCommandHandler`, two new Activity interfaces and the Workflow, a withdrawal result consumer with its dead-letter topic, the outbox publisher and event mapper (the `WithdrawCommand` and the payout Posting request), a `payout` JSON column (Flyway `V8`), `EXCHANGE_PAYOUT_TIMEOUT`, the guest mapper.
- exchange-service-api: `ExchangeStage` gains six values; `ExchangeResponse` gains an optional `payout` (`PayoutResponse`). Both are additive, checked by japicmp; the OpenAPI document and the website's generated types follow.
- website: the status page's payout section and its tests.
- No change to venue-service or ledger-service: the withdrawal contracts (#27) and the accounts (`NETWORK_FEES`, `MARGIN`, `VENUE`, `OWED_TO_GUESTS`) exist.
- The pull request waits for a human at step 8.3 (a payout sends funds out).
