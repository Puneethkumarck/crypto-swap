# exchange-sweep Specification

## Purpose

How exchange-service moves a screened deposit to our account on the Venue (ADR-0002): it asks custody-service to sweep it, asks venue-service to report the Venue's credit, and asks ledger-service to record the move, each a request through the outbox whose result reaches the Exchange Workflow as a signal (ADR-0014, ADR-0024).

## Requirements

### Requirement: A clear deposit is swept to the Venue's funding address
After a proceed decision, once the amount received is found within the pair's limits (exchange-refund), an Activity SHALL read the Venue's funding address for the deposit's Asset from venue-service, then in one transaction through the outbox move the Exchange to `SWEEP_TRIGGERED`, record its sweep transfer and publish a sweep request to custody-service, keyed by the Exchange ID: purpose `SWEEP_TO_VENUE`, the Asset, the amount received, the funding address and the reference `{exchangeId}:SWEEP_TRIGGERED`. An amount received outside the pair's limits SHALL NOT be swept.

#### Scenario: Sweep requested
- **WHEN** the Workflow of a BTC Exchange whose 0.5 BTC deposit was screened receives proceed for its screening reference, the pair's limits are 0.0001 to 100 BTC, and venue-service gives the funding address `F` for BTC
- **THEN** one transfer request is published on custody-service's transfer request topic, keyed by the Exchange ID, with purpose `SWEEP_TO_VENUE`, the Exchange ID, BTC, 0.5, destination `F` and the reference `{exchangeId}:SWEEP_TRIGGERED`

#### Scenario: Amount received other than the amount to send, within the limits
- **WHEN** a BTC Exchange created to send 0.5 BTC receives 0.49 BTC, within the pair's limits, and screening lets it proceed
- **THEN** the sweep request is for 0.49 BTC, the amount received

#### Scenario: Amount outside the limits not swept
- **WHEN** the amount received is above the pair's maximum
- **THEN** no sweep request is published and venue-service is not asked for the funding address

#### Scenario: Funding address read for the deposit's Asset
- **WHEN** the sweep of a USDT Exchange is requested
- **THEN** venue-service is asked for the funding address of USDT, and the request names that address

#### Scenario: Venue unavailable for a while
- **WHEN** venue-service cannot give the funding address (it answers 503, or does not answer) and then gives it on a later attempt
- **THEN** no Stage changes and nothing is published until it answers, and the sweep is then requested as above

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the sweep runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, one transfer request was published, and venue-service is not asked again

### Requirement: The funding-address read is retried within a bound
The Activity that requests the sweep SHALL NOT be retried when venue-service refuses the funding-address read (a 4xx) or answers with something that is not a funding address for the Asset asked for (another Asset, or an unreadable body). Any other failure (venue-service answering 5xx or not answering, the Venue unavailable, a database failure) SHALL be retried at most 10 times in all, at most a minute apart. Either way, once it has failed for good the Exchange stops for an operator (next requirement).

#### Scenario: venue-service refuses the read
- **WHEN** venue-service answers the funding-address read for the deposit's Asset with a 4xx
- **THEN** the read is tried once and the Exchange stops for an operator

#### Scenario: Funding address for another Asset
- **WHEN** venue-service answers the funding-address read for BTC with an address for ETH
- **THEN** the read is tried once and the Exchange stops for an operator

#### Scenario: venue-service unavailable past the bound
- **WHEN** venue-service answers 503 to every funding-address read, on Temporal's time-skipping test environment
- **THEN** the Activity is tried 10 times, then the Exchange stops for an operator

### Requirement: A funding address that cannot be read stops the Exchange for an operator
When the Activity that requests the sweep has failed for good and the sweep was not requested, an Activity SHALL move the Exchange to `SWEEP_FAILED` with no sweep transfer, publish the Status change to Exchanging, and log at ERROR, with the failure, that it waits for an operator. The guest read SHALL answer `delayed` true, and the Workflow SHALL wait for an operator's order (exchange-operator-recovery). When the Exchange is already in `SWEEP_FAILED` with no sweep transfer, because an operator's retry failed the same way, it SHALL stay there, logged at ERROR, and wait for the next order. When an earlier attempt did request the sweep, that Activity SHALL change nothing and the Workflow SHALL wait for the sweep's result as usual.

#### Scenario: Exchange stopped
- **WHEN** venue-service refuses the funding-address read of an Exchange whose deposit screening let it proceed
- **THEN** the Exchange is in `SWEEP_FAILED` with no sweep transfer, reads as Exchanging with `delayed` true, one Status change to Exchanging is published, no transfer request is published, and the Workflow is still running

#### Scenario: Retry fails the same way
- **WHEN** an operator's retry of that Exchange meets the same refusal
- **THEN** the Exchange stays in `SWEEP_FAILED` with no sweep transfer, an ERROR line names it, and the Workflow waits for the next order

#### Scenario: Sweep requested by an attempt that then failed
- **WHEN** the Activity has failed for good but an earlier attempt moved the Exchange to `SWEEP_TRIGGERED`
- **THEN** the Exchange is unchanged, and the Workflow waits for the sweep's result and applies it

#### Scenario: Stop run twice
- **WHEN** the Activity that stops the Exchange runs again
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: The Status is Exchanging from the sweep onwards
The move to `SWEEP_TRIGGERED` SHALL change the Status from Confirming to Exchanging and SHALL publish that Status change once, in the same transaction as the sweep request. Every later sweep, Venue credit and sweep Posting Stage SHALL read as Exchanging and SHALL publish no Status change.

#### Scenario: Exchanging published
- **WHEN** the sweep is requested
- **THEN** the guest read answers Exchanging and one Status change to Exchanging, keyed by the Exchange ID, is published

#### Scenario: Later Stages publish no Status
- **WHEN** the Exchange moves on from `SWEEP_TRIGGERED` through `SWEEP_POSTING_COMPLETED`
- **THEN** it reads as Exchanging throughout and no further Status change is published

### Requirement: exchange-service keeps its own copy of the sweep transfer
The Exchange SHALL keep its sweep transfer: the reference, the amount, the destination, its state (`REQUESTED`, `COMPLETED` or `FAILED`), and, once custody-service reports them, the transaction hash and the network fee with its Asset. The copy SHALL be written in the transaction that changes it.

#### Scenario: Requested
- **WHEN** the sweep is requested
- **THEN** the stored sweep transfer holds the reference `{exchangeId}:SWEEP_TRIGGERED`, the amount received, the funding address and state `REQUESTED`, with no hash

#### Scenario: Completed
- **WHEN** custody-service reports the sweep completed with hash `H` and a network fee of 0.0001 BTC
- **THEN** the stored sweep transfer is in state `COMPLETED` with hash `H` and the fee 0.0001 BTC

#### Scenario: ERC-20 fee
- **WHEN** custody-service reports a USDT sweep completed with a network fee in ETH
- **THEN** the stored fee is in ETH

#### Scenario: Failed
- **WHEN** custody-service reports the sweep failed
- **THEN** the stored sweep transfer is in state `FAILED`, with the hash if the result carries one

### Requirement: custody-service's transfer results reach the Workflow as signals
exchange-service SHALL consume custody-service's transfer results from `custody.transfer-results.v1` and SHALL signal the Workflow whose ID is the result's Exchange ID with the reference, outcome, hash and network fee. A closed Workflow SHALL have the result logged and dropped; one not started yet, or an unreachable Temporal, SHALL have it delivered again. A result with no Exchange ID SHALL be logged and dropped.

#### Scenario: Result for a running Workflow
- **WHEN** a transfer result for an Exchange whose Workflow is running is consumed
- **THEN** that Workflow receives the result's reference, outcome, hash and fee

#### Scenario: Returned deposit with no Exchange
- **WHEN** a transfer result with no Exchange ID is consumed
- **THEN** no Workflow is signalled, nothing is dead-lettered, and the record is acknowledged

#### Scenario: Workflow closed
- **WHEN** a transfer result names an Exchange whose Workflow has closed
- **THEN** it is logged and dropped, changes nothing and is not dead-lettered

### Requirement: The transfer result consumer has bounded retries and a dead-letter topic
The consumer SHALL try a record a bounded number of times and then send it to `custody.transfer-results.v1-dlq`. A record that is not the contract's JSON, that lacks its reference or outcome, that is completed without a transaction hash, or that gives a network fee without its Asset (or the reverse) SHALL go there at once. Every record there SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged with the topic.

#### Scenario: Unreadable result
- **WHEN** a record on the transfer result topic is not JSON
- **THEN** it is sent to the dead-letter topic without being retried, and `messaging.dlq.messages` for that topic rises by one

#### Scenario: Completed without a hash
- **WHEN** a completed transfer result has no transaction hash
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

### Requirement: A completed sweep asks venue-service to report the credit
When the Workflow receives a completed result for the sweep's reference, an Activity SHALL move the Exchange to `SWEEP_COMPLETED` and record the hash and fee. The next Activity SHALL move it to `VENUE_CREDIT_TRIGGERED` and publish, in one transaction through the outbox, keyed by the Exchange ID, a deposit watch request to venue-service with the Exchange ID, the reference `{exchangeId}:VENUE_CREDIT_TRIGGERED`, the Asset and the sweep's transaction hash.

#### Scenario: Watch requested
- **WHEN** the Workflow of an Exchange in `SWEEP_TRIGGERED` receives a completed result for its sweep reference with hash `H`
- **THEN** the Exchange passes `SWEEP_COMPLETED` and is in `VENUE_CREDIT_TRIGGERED`, and one deposit watch request is published on venue-service's watch topic with the reference `{exchangeId}:VENUE_CREDIT_TRIGGERED`, the Asset and `H`

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the watch runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one watch request was published

### Requirement: A failed sweep stops the Exchange for an operator
When the Workflow receives a failed result for the sweep's reference, an Activity SHALL move the Exchange to `SWEEP_FAILED`, record the transfer as failed, and log at ERROR that it waits for an operator. The Exchange SHALL read as Exchanging with `delayed` true and SHALL ask for no Venue credit; the operator's retry or refund is #40.

#### Scenario: Sweep refused
- **WHEN** the Workflow of an Exchange in `SWEEP_TRIGGERED` receives a failed result for its sweep reference
- **THEN** the Exchange is in `SWEEP_FAILED`, reads as Exchanging with `delayed` true, and no watch request is published

### Requirement: venue-service's credit reports reach the Workflow as signals
exchange-service SHALL consume venue-service's credit reports from `venue-deposit-watch-status-notifications` (behind `RESOURCE_NAME_PREFIX`) and signal the report's Exchange's Workflow with the reference, as the transfer results are, with bounded retries and the dead-letter topic `{topic}-dlq`. A record that is not the contract's JSON, or lacks its Exchange ID or reference, SHALL go there at once and be counted.

#### Scenario: Credit for a running Workflow
- **WHEN** a credit report for an Exchange whose Workflow is running is consumed
- **THEN** that Workflow receives the report's reference

#### Scenario: Report without a reference
- **WHEN** a credit report has no reference
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

### Requirement: A credited sweep is recorded in the Ledger
On the credit for the watch's reference, an Activity SHALL move the Exchange to `VENUE_CREDIT_COMPLETED`; the next SHALL move it to `SWEEP_POSTING_TRIGGERED` and publish through the outbox, keyed by the Exchange ID, a Posting request `{exchangeId}:SWEEP_POSTING_TRIGGERED`, `Sweep to the Venue`: `VENUE` debit and `CUSTODY` credit of the swept amount, and for a reported fee `NETWORK_FEES` debit and `CUSTODY` credit in the fee's Asset.

#### Scenario: Sweep Posting with a fee
- **WHEN** a BTC Exchange's sweep of 0.5 BTC with a fee of 0.0001 BTC is credited
- **THEN** one Posting request is published with the reference `{exchangeId}:SWEEP_POSTING_TRIGGERED`, a debit of `VENUE` 0.5 BTC, a credit of `CUSTODY` 0.5 BTC, a debit of `NETWORK_FEES` 0.0001 BTC and a credit of `CUSTODY` 0.0001 BTC

#### Scenario: ERC-20 fee in ETH
- **WHEN** a USDT Exchange's sweep of 100 USDT with a fee of 0.002 ETH is credited
- **THEN** the Posting request debits `VENUE` and credits `CUSTODY` 100 USDT, and debits `NETWORK_FEES` and credits `CUSTODY` 0.002 ETH, so it balances per Asset

#### Scenario: No fee reported
- **WHEN** the sweep's result carried no network fee
- **THEN** the Posting request holds only the `VENUE` and `CUSTODY` entries

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the sweep Posting runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one Posting request was published

### Requirement: The sweep Posting's result completes the step or stops the Exchange
ledger-service's result for the sweep Posting SHALL reach the Workflow through the Posting result consumer, matched by its reference. `POSTED` SHALL move the Exchange to `SWEEP_POSTING_COMPLETED`, and the conversion on the Venue follows (exchange-conversion). `REFUSED` SHALL move it to `SWEEP_POSTING_FAILED`, log at ERROR that it waits for an operator, and the guest read SHALL answer `delayed` true; no Venue Order SHALL be requested and the Workflow SHALL go no further (#40).

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `SWEEP_POSTING_TRIGGERED` receives `POSTED` for its sweep Posting reference
- **THEN** the Exchange passes `SWEEP_POSTING_COMPLETED`, reads as Exchanging with `delayed` false, and its first Venue Order is requested

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its sweep Posting reference
- **THEN** the Exchange is in `SWEEP_POSTING_FAILED`, reads as Exchanging with `delayed` true, no Venue Order is requested, and the Workflow completes

#### Scenario: Deposit Posting result does not answer the sweep Posting
- **WHEN** the Workflow waiting on its sweep Posting receives a Posting result for the deposit Posting's reference
- **THEN** it changes nothing and the Workflow keeps waiting

### Requirement: Each wait has a timeout, then an operator
The waits SHALL end after `EXCHANGE_SWEEP_TIMEOUT` (sweep), `EXCHANGE_VENUE_CREDIT_TIMEOUT` (credit), both 2 hours by default, and `EXCHANGE_POSTING_TIMEOUT` (sweep Posting). Past one, an Activity SHALL move the Exchange to that step's `_FAILED` Stage and log at ERROR that it waits for an operator; the guest read SHALL answer `delayed` true. The Workflow SHALL keep waiting and apply a later result as before it.

#### Scenario: No sweep result in time
- **WHEN** no transfer result arrives within the sweep timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `SWEEP_FAILED`, reads as Exchanging with `delayed` true, its sweep transfer is still `REQUESTED`, and the Workflow is still running

#### Scenario: Late completed sweep
- **WHEN** a completed result for the sweep reference arrives after the timeout
- **THEN** the Exchange moves to `SWEEP_COMPLETED` and on to `VENUE_CREDIT_TRIGGERED`, and `delayed` is false

#### Scenario: Late failed sweep
- **WHEN** a failed result for the sweep reference arrives after the timeout
- **THEN** the Exchange stays in `SWEEP_FAILED`, its sweep transfer becomes `FAILED`, and no watch request is published

#### Scenario: No credit in time
- **WHEN** no credit report arrives within the credit timeout
- **THEN** the Exchange is in `VENUE_CREDIT_FAILED` with `delayed` true, and a later credit moves it to `VENUE_CREDIT_COMPLETED` and requests the sweep Posting

#### Scenario: No sweep Posting result in time
- **WHEN** no Posting result for the sweep Posting arrives within the Posting timeout
- **THEN** the Exchange is in `SWEEP_POSTING_FAILED` with `delayed` true, and a later `POSTED` moves it to `SWEEP_POSTING_COMPLETED`

#### Scenario: Invalid timeout
- **WHEN** `EXCHANGE_SWEEP_TIMEOUT` or `EXCHANGE_VENUE_CREDIT_TIMEOUT` is zero or negative
- **THEN** the service does not start

### Requirement: Results are applied once
The Workflow SHALL apply only the first result whose reference is the one it is waiting on; a result for another reference, a redelivered result, or a result after one was applied SHALL change nothing. A result that arrives before the Workflow waits on its reference SHALL be kept and applied when it does. The Activity that applies a result SHALL change nothing when the Exchange has already left that step.

#### Scenario: Same transfer result consumed twice
- **WHEN** the same completed sweep result is consumed twice
- **THEN** the Exchange passes `SWEEP_COMPLETED` once and one watch request is published

#### Scenario: Same credit consumed twice
- **WHEN** the same credit report is consumed twice
- **THEN** the Exchange passes `VENUE_CREDIT_COMPLETED` once and one sweep Posting request is published

#### Scenario: Result for another reference
- **WHEN** the Workflow waiting on its sweep receives a transfer result with another reference
- **THEN** it changes nothing and keeps waiting

#### Scenario: Apply Activity run twice
- **WHEN** the Activity that applies a completed sweep, a credit or a sweep Posting result runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: Business tests play the sweep as events
The business tests SHALL take an Exchange through deposit, Posting and a proceed decision, read the sweep request exchange-service publishes, publish custody-service's completed result, read the watch request, publish venue-service's credit report, read the sweep Posting request and publish ledger-service's result, each as the acting service would, with venue-service's funding address answered by a stub, and assert on what the public API answers and on the Status topic.

#### Scenario: Swept and credited end to end
- **WHEN** a business test plays a clear deposit through the sweep, the credit and the sweep Posting
- **THEN** the public API answers Exchanging with `delayed` false, and the Status topic carries an Exchanging record keyed by the Exchange ID after the Confirming one

#### Scenario: Failed sweep end to end
- **WHEN** a business test publishes a failed result for the sweep request
- **THEN** the public API answers Exchanging with `delayed` true and no watch request is published
