# Proposal

## Why

An Exchange whose deposit screening lets it proceed stops today in `DEPOSIT_SCREENING_COMPLETED` (`TODO(#24)` in the Workflow). Under ADR-0002 each deposit is moved to our account on the Venue before it is traded, so the next step is to sweep it there and wait until the Venue has credited it (#24, parent #3). custody-service (#22) already sends transfers, and venue-service (#23) already gives the funding address and reports credited deposits; exchange-service has to ask them.

## What Changes

- After a proceed decision, an Activity of the Exchange Workflow reads the Venue's funding address for the deposit's Asset from venue-service, moves the Exchange to `SWEEP_TRIGGERED` (Status Exchanging, published once) and, in the same transaction through the outbox, records its own copy of the sweep transfer and publishes custody-service's `RequestTransferCommand` (purpose `SWEEP_TO_VENUE`, the amount received, the funding address, reference `{exchangeId}:SWEEP_TRIGGERED`).
- The funding-address read is a synchronous call from an Activity, which ADR-0024 did not admit; the decision on #24 amends ADR-0024 (and ADR-0008's refinement note) to list it. A 4xx or an answer for another Asset is not retried, other failures are retried at most 10 times, and then the Exchange stops for an operator in `SWEEP_FAILED` (`delayed` true) unless an earlier attempt already requested the sweep.
- custody-service's transfer results are consumed from `custody.transfer-results.v1` and signalled to the Workflow. A completed sweep records its hash and network fee and moves to `SWEEP_COMPLETED`; a failed one moves to `SWEEP_FAILED` and stops the Exchange for an operator. Results with no Exchange ID (a returned deposit) are dropped, not dead-lettered.
- On the completed sweep, an Activity moves the Exchange to `VENUE_CREDIT_TRIGGERED` and publishes venue-service's `WatchDepositCommand` for the sweep's transaction hash (reference `{exchangeId}:VENUE_CREDIT_TRIGGERED`). venue-service's `DepositCreditedEvent` is consumed and signalled; it moves the Exchange to `VENUE_CREDIT_COMPLETED`.
- Once credited, an Activity moves the Exchange to `SWEEP_POSTING_TRIGGERED` and publishes a Posting request recording the move from `CUSTODY` to `VENUE` and the network fee (`NETWORK_FEES` against `CUSTODY`, in the fee's Asset). ledger-service's result arrives through the existing Posting result consumer, matched by reference, and moves the Exchange to `SWEEP_POSTING_COMPLETED`, or to `SWEEP_POSTING_FAILED` on a refusal.
- Each of the three steps is a triplet with a configurable timeout (`EXCHANGE_SWEEP_TIMEOUT`, `EXCHANGE_VENUE_CREDIT_TIMEOUT`, the existing `EXCHANGE_POSTING_TIMEOUT`), past which the Exchange stops for an operator (`delayed` true) and the Workflow keeps waiting, so a late result is still applied once (ADR-0024).
- Every new Stage reads as Exchanging; the Stage-to-Status and transition tests are extended. The guest read is unchanged apart from the Status and `delayed`.

## Capabilities

### New Capabilities
- `exchange-sweep`: how exchange-service sweeps a screened deposit to the Venue, waits for the Venue's credit and records the move in the Ledger, each step a request through the outbox and a result signalled to the Exchange Workflow.

### Modified Capabilities
- `exchange-workflow`: the Stage-to-Status map and the transition table gain the nine sweep, credit and sweep-Posting Stages; the Workflow continues from a proceed decision into the sweep instead of completing.
- `exchange-deposit-screening`: a proceed decision is followed by the sweep, which moves the Exchange to Exchanging, instead of leaving it in Confirming.

## Impact

- exchange-service only: domain (Exchange Stages, the sweep transfer value, command handling, a funding-address port), Workflow and Activities, two new consumers (custody-service's transfer results, venue-service's deposit credits), outbox routing for `RequestTransferCommand` and `WatchDepositCommand`, a Flyway migration for the sweep column, two new timeout properties, business tests.
- Uses existing contracts from `custody-service-api` and `venue-service-api` (dependencies exchange-service already has through their `-client` modules); test fixtures for those contracts may be added to the `-api` modules' `testFixtures`. No contract changes, no change to custody-service, venue-service or ledger-service code. `exchange-service-api`'s Ops Console `ExchangeStage` gains the nine new Stages.
- ADR-0024's list of synchronous calls and ADR-0008's refinement note gain the funding-address read.
- The pull request waits for a human (step 8.3 of `/issue-to-pr`): it sweeps funds and the diff touches `custody-service/` (test fixtures in `custody-service-api`).
- `exchange-service/openapi/guest-api.json` is unchanged.
