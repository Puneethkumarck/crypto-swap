# Design

## Context

See proposal.md for why. Today the Exchange Workflow ends after applying a screening decision (`TODO(#24)` in `ExchangeWorkflowImpl.run`). The deposit Posting and the screening are each a triplet: an Activity calls `ExchangeCommandHandler.request*`, which moves the Stage and writes the request to the outbox in one transaction and returns a `ResultWait` (reference, timeout); a consumer turns the other service's result into a signal; the Workflow waits on the reference, calls `*TimedOut` past the timeout and keeps waiting, then calls `apply*`. This change adds three more triplets in that shape.

The contracts already exist: `RequestTransferCommand`/`TransferSettledEvent` and `CustodyTopics` in `custody-service-api`, `WatchDepositCommand`/`DepositCreditedEvent` and `VenueTopics` in `venue-service-api`, `PostingRequestedEvent` in `ledger-service-api`, and `VenueServiceClient.fundingAddress(Asset)` in `venue-service-client`. exchange-service already depends on all four modules and on their test fixtures.

## Goals / Non-Goals

**Goals:**
- Sweep, Venue credit and sweep Posting as three triplets, each with a timed wait and an operator stop (ADR-0024, learning from #21).
- One Status change, to Exchanging, published with the sweep request.
- A copy of the sweep transfer on the Exchange record.

**Non-Goals:**
- The 2% drift check and the limits check, which a later issue inserts before the sweep (#24's body).
- The operator's retry of a failed or timed-out step, and the return of a deposit from the Venue (#40). A failed sweep or refused sweep Posting ends the Workflow with a `TODO(#40)`, as a refused deposit Posting does today.
- The Venue Order after the credit (a later issue); the Workflow completes once the sweep Posting is recorded.
- Showing the sweep (hash, fee) on the guest read or the status page; `ExchangeResponse` and `guest-api.json` stay as they are.
- Any change in custody-service, venue-service or ledger-service.

## Decisions

### Order: sweep, then the Venue's credit, then the sweep Posting

The issue asks that "on the sweep result" exchange-service asks venue-service for the credit, so the watch request is the step right after a completed sweep. The Posting that moves the amount from `CUSTODY` to `VENUE` is requested once the Venue has credited it: only then are the coins on the Venue, and the sweep's result has given the network fee the Posting also records. Alternative: post at the sweep result and watch after; rejected because it puts a step between the sweep result and the credit request that the issue names, and a refused Posting would then leave the swept coins unwatched.

### The funding address is read synchronously, before the transaction (ADR-0024 amended)

The funding address is read from venue-service's internal route (venue-funding-address, #23) by the Activity that requests the sweep. ADR-0024 lists the synchronous calls left after it, and this read was not among them; the decision recorded on #24 (option a) amends ADR-0024 to admit it, and ADR-0008's refinement note to match: it has no side effects and must be fresh, since venue-service asks Binance on every call and a stale address would lose a sweep, and venue-service answers it within its budget or with 503 (ADR-0019). A Kafka request and result pair (a topic pair, a Stage and a timeout for a read) and an address per Asset in exchange-service's configuration (a copy that goes stale) were rejected.

A domain port `FundingAddressProvider` (adapter `VenueServiceFundingAddressAdapter` in `infrastructure.client.venue`, translating failures as `VenueServiceTermsAdapter` does) is called by a non-transactional domain service, `SweepRequester`, which reads the Exchange, returns the wait at once when it has already been in `SWEEP_TRIGGERED` (so a rerun asks venue-service nothing), and otherwise reads the address and then calls the `@Transactional` `ExchangeCommandHandler.requestSweep(exchangeId, fundingAddress)`, which checks again before changing anything. No HTTP call runs inside a database transaction.

### The read's failures are bounded, then the Exchange stops for an operator

A wait for a result has a timeout (ADR-0024), but this read fails before any Stage changes, so it has none, and the Workflow's Activity options retry without limit. The `requestSweep` Activity therefore runs on a stub of its own, `SWEEP_REQUEST`, whose retry options differ from the shared ones in two ways:

- **Refusals are not retried**: `VenueServiceClientException` (venue-service answered 4xx: our configuration, which no retry fixes, ADR-0019) and `VenueServiceResponseException` (an answer that is not a funding address, or one for another Asset) are listed as `doNotRetry`, so the first such failure ends the Activity.
- **Everything else is retried at most `SWEEP_REQUEST_ATTEMPTS` (10) times**: venue-service unavailable or answering 5xx, the Venue unavailable, or a database failure. With the shared backoff (1 s doubling to at most a minute), ten attempts span about five minutes, past a restart of venue-service and venue-service's own three tries at Binance, and short of the sweep timeout's two hours, so a Guest is told the Exchange is delayed within minutes of an outage that needs a person.

When the Activity fails for good, the Workflow runs `sweepUnrequested(exchangeId, cause)` on the shared, unbounded options. Its command, `ExchangeCommandHandler.sweepUnrequested`, reads the Stage:

- **The sweep was requested** (an attempt committed `SWEEP_TRIGGERED` and a later one failed, for instance on the database): it changes nothing and returns the sweep's wait, and the Workflow goes on to the usual wait for custody-service's result. Ending the Workflow here would leave a requested sweep with no one to apply its result.
- **Still `DEPOSIT_SCREENING_COMPLETED`**: it moves the Exchange to `SWEEP_FAILED` (a new listed change, `DEPOSIT_SCREENING_COMPLETED` to `SWEEP_FAILED`, which moves the Status to Exchanging and publishes it, as entering the sweep does), with no sweep transfer, logs at ERROR with the cause that it waits for an operator, and returns no wait; the Workflow ends there (`TODO(#40)`), as after a failed sweep. The guest read answers Exchanging with `delayed` true, as every other operator stop does.
- **Already stopped** (`SWEEP_FAILED` with no sweep transfer, the Activity run again): it changes nothing and returns no wait.

`SWEEP_FAILED` is reused rather than a Stage of its own because the operator's action is the same as after a sweep that failed or was never reported: request it again or return the deposit (#40). Nothing reads a sweep transfer in `SWEEP_FAILED` without checking it is there: `awaitsSweep` is false without one, so a stray transfer result changes nothing.

### Entering the sweep is two steps through the state updater

A transition's action builds one event, and entering the sweep publishes two: the Status change and the transfer request. `Exchange.sweepSteps(fundingAddress, clock)` returns two steps for `ExchangeStateUpdater`: `changeStage(SWEEP_TRIGGERED)`, whose table action is `statusChanged` (Confirming to Exchanging), and `recordSweep(fundingAddress)`, which sets the sweep transfer on the Exchange and returns `SweepRequested` as its event (as `raiseConfirmations` changes the deposit without a Stage change). The command handler saves once and publishes both in order. Alternative: a composite event mapped to two outbox entries; rejected because each change result carries one event (Architecture standard).

The two later triggers have one event each: `SWEEP_COMPLETED -> VENUE_CREDIT_TRIGGERED` publishes `VenueCreditRequested` and `VENUE_CREDIT_COMPLETED -> SWEEP_POSTING_TRIGGERED` publishes `SweepPostingRequested`, both as table actions as the screening trigger does.

### The sweep transfer is a JSON value on the Exchange

`SweepTransfer(reference, amount, destination, state, transactionHash?, networkFee?)` in `domain.exchange.model.core`, with `TransferState { REQUESTED, COMPLETED, FAILED }`, stored in a new nullable JSON column `sweep` (`V5__24_add_exchange_sweep.sql`) as `SweepJson` with amounts as decimal strings, as `DepositJson` is. It has no identity of its own (the reference is derived from the Exchange ID), so it is not an aggregate. Its state is not the Stage: after a timeout the Stage is `SWEEP_FAILED` while the transfer is still `REQUESTED`, and a late failed result then makes it `FAILED` without a Stage change. `networkFee` is a `CryptoAmount` in its own Asset (ETH for an ERC-20 sweep).

### Results and signals

- `TransferResultConsumer` (binding `transferResult`, topic `custody.transfer-results.v1`) maps `TransferSettledEvent` to `TransferSettled(exchangeId, reference, outcome, transactionHash?, networkFee?)`. A record with no Exchange ID (a returned deposit no Exchange holds) is logged and acknowledged before mapping. A completed result without a hash, or a fee without its Asset or the reverse, is a contract breach and is dead-lettered at once. The handler signals `transferSettled(TransferSignal)`; every transfer of the Exchange reaches the same signal and the Workflow matches the reference, so the refunds of later issues reuse it.
- `VenueCreditConsumer` (binding `venueCredit`, topic `${RESOURCE_NAME_PREFIX:}venue-deposit-watch-status-notifications`, venue-service's variable and default) maps `DepositCreditedEvent` to `VenueCredited(exchangeId, reference)` and signals `venueCredited(CreditSignal)`.
- The sweep Posting's result comes through the existing `postingResult` binding and `depositPosted` signal: both carry any Posting result of the Exchange, matched by reference, so no second consumer reads the Posting result topic. Their comments are updated to say so; the names stay, to keep the change small.
- Both new bindings copy the existing result bindings: one record per poll, five attempts with 1, 3, 9 and 27 s waits, a `-dlq` topic, and the dead-letter consumer listens to both new dead-letter topics.
- Outbound routes: `RequestTransferCommand` to `custody.transfer-requests.v1` (custody-service's own name), `WatchDepositCommand` to `${RESOURCE_NAME_PREFIX:}venue-watch-deposit-commands`. Both keyed by the Exchange ID through the outbox.

### Workflow

After `applyScreening` with proceed, `run` calls `sweep(exchangeId)`: `requestSweep` (Activity on `SweepActivities`, through the bounded stub; on its final failure `sweepUnrequested`, which either returns the sweep's wait or stops the Exchange, and then the Workflow returns with `TODO(#40)`), wait on the reference for a `TransferSignal` up to the returned timeout, `sweepTimedOut` past it, then `applySweep(outcome, hash, fee)`. A failed outcome returns (`TODO(#40)`). Then `requestVenueCredit`, wait, `venueCreditTimedOut`, `applyVenueCredit`; then `requestSweepPosting`, wait on the Posting results list, `sweepPostingTimedOut`, `applySweepPosting(outcome)`. The three waits share one private helper over a signal list and a reference. `screen` now returns the decision so `run` continues only on proceed.

### Timeouts

`EXCHANGE_SWEEP_TIMEOUT` and `EXCHANGE_VENUE_CREDIT_TIMEOUT`, both `PT2H` by default and validated positive as `ScreeningTimeout` is (`SweepTimeout`, `VenueCreditTimeout` value types built in `ExchangeCreationConfiguration`). custody-service reports a sweep only once it is confirmed on chain and itself alerts after `TRANSFER_CONFIRMATION_DEADLINE` (2 hours), and a Venue credit has no deadline in venue-service, so 30 minutes would mark normal Exchanges delayed. The sweep Posting reuses `EXCHANGE_POSTING_TIMEOUT`.

### Delayed and Stage switches

`isDelayed()` is true in `SWEEP_FAILED`, `VENUE_CREDIT_FAILED` and `SWEEP_POSTING_FAILED`. `fitOf` treats every new Stage as `ALREADY_CONFIRMED` and `depositProgress` as `CONFIRMED`.

## Risks / Trade-offs

- [A sweep result arrives before the Workflow waits on it (the Activity committed, the outbox relayed, custody-service answered before the Workflow's next task)] → signals are kept in a list and matched by reference when the wait starts, as for screening; a Workflow test signals the result before the request.
- [A redelivered result after the step completed] → the Workflow applies only the first result per reference, and each `apply*` command changes nothing once the Exchange has left that step (unit tests per command, Workflow test with the signal twice).
- [venue-service is down when the sweep is due] → the Activity fails and Temporal retries it up to the bound; no Stage change happens until the address is read (requester test with a failing provider, adapter tests for 503, 500, 4xx and an answer for another Asset), and past the bound the Exchange stops for an operator (Workflow test with a 503 on every attempt).
- [venue-service refuses the read, or answers for another Asset] → not retried; the Exchange stops for an operator at once (Workflow tests with a 4xx and with an answer for another Asset, each asserting one attempt; business test with a 400 from the stub).
- [Every attempt fails after one committed the sweep request] → `sweepUnrequested` finds `SWEEP_TRIGGERED` and returns its wait, and the Workflow waits for the result as usual (command handler and Workflow tests).
- [The funding address changes between a failed and a retried Activity] → nothing was committed by the failed attempt, and once committed the request is never rebuilt: a rerun finds `SWEEP_TRIGGERED` and publishes nothing.
- [A transfer result of a returned deposit has no Exchange ID] → dropped before mapping, proved by a consumer integration test that checks nothing reaches the dead-letter topic.
- [New required properties break tests that build `ExchangeProperties` from a partial set] → every properties integration test that sets the result timeouts also sets the two new ones.

## Migration Plan

`V5__24_add_exchange_sweep.sql` adds a nullable `sweep` JSON column; existing rows stay null. No backfill. Rollback: the column is unused by the previous version.
