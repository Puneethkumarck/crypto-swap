# exchange-deposit-screening Specification

## Purpose

How exchange-service has an Exchange's confirmed deposit, once recorded in the Ledger (exchange-deposit), screened by compliance-service before any coin moves, waits for the decision as a signal to the Exchange Workflow, and moves the Exchange on or holds it in Verifying (ADR-0014, ADR-0024).

## Requirements

### Requirement: A recorded deposit is sent for screening
Once ledger-service has recorded an Exchange's confirmed deposit (exchange-deposit), an Activity of its Workflow SHALL move the Exchange to `DEPOSIT_SCREENING_TRIGGERED` and SHALL publish a deposit screening request, in one transaction through the outbox, keyed by the Exchange ID. The request SHALL carry the Exchange ID, the reference `{exchangeId}:DEPOSIT_SCREENING_TRIGGERED`, the Asset, the Deposit Address, the transaction hash and the amount received.

#### Scenario: Screening requested
- **WHEN** a BTC Exchange's deposit of 0.5 BTC reaches its 2 confirmations and ledger-service records its Posting
- **THEN** one deposit screening request is published on compliance-service's request topic, keyed by the Exchange ID, with the reference `{exchangeId}:DEPOSIT_SCREENING_TRIGGERED`, BTC, the Deposit Address, the deposit's transaction hash and 0.5, and the Exchange reads as Confirming

#### Scenario: Not yet confirmed
- **WHEN** an Exchange's deposit has 1 of 2 confirmations
- **THEN** no deposit screening request is published

#### Scenario: Not yet recorded
- **WHEN** an Exchange's deposit is confirmed and its Posting result has not arrived, or was refused
- **THEN** no deposit screening request is published

#### Scenario: Activity run twice
- **WHEN** the Activity that requests screening runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one request was published

### Requirement: Screening results reach the Exchange's Workflow as signals
exchange-service SHALL consume compliance-service's deposit screening results from its result topic and SHALL signal the Workflow whose ID is the result's Exchange ID with the reference and the decision. The consumer SHALL change no record itself. A Workflow that has closed SHALL have the result logged and dropped; one not started yet, or a Temporal that cannot be reached, SHALL have the result delivered again.

#### Scenario: Result for a running Workflow
- **WHEN** a screening result for an Exchange whose Workflow is running is consumed
- **THEN** that Workflow receives the result's reference and decision

#### Scenario: Workflow closed
- **WHEN** a screening result names an Exchange whose Workflow has closed
- **THEN** it is logged and dropped, changes nothing and is not dead-lettered

#### Scenario: Temporal cannot be reached
- **WHEN** a screening result is consumed while Temporal does not answer
- **THEN** the result is delivered again rather than dead-lettered at once

### Requirement: The result consumer has bounded retries and a dead-letter topic
The screening result consumer SHALL try a record a bounded number of times and then send it to the result topic's dead-letter topic, `{topic}-dlq`, keyed as it was read. A record that is not the contract's JSON, or that lacks its Exchange ID, reference or decision, SHALL go there at once. Every record on that dead-letter topic SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged with the topic.

#### Scenario: Unreadable result
- **WHEN** a record on the screening result topic is not JSON
- **THEN** it is sent to the dead-letter topic without being retried, and `messaging.dlq.messages` for that topic rises by one

#### Scenario: Result without a decision
- **WHEN** a screening result has no decision
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

### Requirement: A proceed result completes screening
When the Workflow receives a proceed decision for the reference it is waiting on, an Activity SHALL move the Exchange to `DEPOSIT_SCREENING_COMPLETED`. Its Status SHALL stay Confirming, and that Activity SHALL publish no Status change. The Workflow SHALL then check the amount received against the pair's limits (exchange-refund): within them it SHALL sweep the deposit to the Venue (exchange-sweep), which moves the Exchange to Exchanging; outside them it SHALL refund the deposit (exchange-refund), which moves the Exchange to Failed.

#### Scenario: Clear deposit
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` whose amount received is within the pair's limits receives proceed for its reference
- **THEN** the Exchange passes `DEPOSIT_SCREENING_COMPLETED`, the Activity that applies the decision publishes no Status change, and the Workflow requests the sweep

#### Scenario: Clear deposit outside the limits
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` whose amount received is above the pair's maximum receives proceed for its reference
- **THEN** the Exchange passes `DEPOSIT_SCREENING_COMPLETED` and the Workflow requests the refund, not the sweep

### Requirement: A hold result holds the Exchange in Verifying
When the Workflow receives a hold decision for the reference it is waiting on, an Activity SHALL move the Exchange to `DEPOSIT_SCREENING_COMPLETED` and then to `DEPOSIT_HELD`, whose Status is Verifying, and SHALL publish one Status change to Verifying. A refuse decision SHALL be applied as a hold: nothing moves without an operator's review. The Workflow SHALL then wait for that review (exchange-review) rather than end.

#### Scenario: Flagged deposit
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` receives hold for its reference
- **THEN** the Exchange reads as Verifying with the reason `DEPOSIT_SCREENING`, its Stage history ends with `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_HELD`, and one Status change to Verifying is published

#### Scenario: Refuse decision
- **WHEN** the Workflow receives refuse for its reference
- **THEN** the Exchange reads as Verifying, as for hold

#### Scenario: Held Exchange's Workflow keeps running
- **WHEN** the Exchange has moved to `DEPOSIT_HELD`
- **THEN** its Workflow is still running, waiting for the operator's review, and requests no sweep or refund

### Requirement: A result is applied once
The Workflow SHALL apply only a result whose reference is the one it is waiting on, and only the first such result; a result for another reference, a redelivered result, or a result after one was applied SHALL change nothing. A result that arrives before the Workflow starts waiting SHALL be kept and applied when it does. The Activity that applies a result SHALL change nothing when the Exchange has already left the screening step.

#### Scenario: Same result consumed twice
- **WHEN** the same hold result is consumed twice
- **THEN** the Exchange moves to Verifying once, its Stage history holds one `DEPOSIT_HELD`, and one Status change is published

#### Scenario: Same signal twice
- **WHEN** the Workflow receives the same result signal twice
- **THEN** its Activity runs once for it

#### Scenario: Result for another reference
- **WHEN** the Workflow receives a result whose reference is not the one it is waiting on
- **THEN** it changes nothing and the Workflow keeps waiting

#### Scenario: Activity run twice
- **WHEN** the Activity that applies a hold runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run

#### Scenario: Result before the wait
- **WHEN** a result signal for the Workflow's reference arrives before the Workflow requested screening
- **THEN** the Workflow applies it once it is waiting on that reference

### Requirement: The wait for a result has a timeout, then an operator
The wait for a screening result SHALL end after `application.exchange.screening-timeout` (`EXCHANGE_SCREENING_TIMEOUT`, 30 minutes by default) with no result. An Activity SHALL then move the Exchange to `DEPOSIT_SCREENING_FAILED`, still Confirming, log at ERROR that it waits for an operator, and the guest read SHALL answer `delayed` true. The Workflow SHALL keep waiting, and a result that arrives later SHALL be applied as before it.

#### Scenario: No result in time
- **WHEN** no result arrives within the timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `DEPOSIT_SCREENING_FAILED`, reads as Confirming with `delayed` true, and the Workflow is still running

#### Scenario: Late proceed
- **WHEN** a proceed result for the reference arrives after the timeout
- **THEN** the Exchange moves to `DEPOSIT_SCREENING_COMPLETED` and `delayed` is false

#### Scenario: Late hold
- **WHEN** a hold result for the reference arrives after the timeout
- **THEN** the Exchange moves to Verifying and `delayed` is false

#### Scenario: Result in time
- **WHEN** a result arrives before the timeout
- **THEN** the Exchange never enters `DEPOSIT_SCREENING_FAILED`

#### Scenario: Invalid timeout
- **WHEN** `EXCHANGE_SCREENING_TIMEOUT` is zero or negative
- **THEN** the service does not start

### Requirement: Business tests play screening results as events
The business tests SHALL read the deposit screening request exchange-service publishes, publish compliance-service's result on its result topic as compliance-service would, and assert on what the public API answers and on the records on the Status topic.

#### Scenario: Clear deposit end to end
- **WHEN** a business test confirms an Exchange's deposit, publishes ledger-service's recorded result, reads its screening request and publishes proceed for its reference
- **THEN** a sweep request for the Exchange is published, the public API answers Exchanging, and the Status topic carries no Verifying record

#### Scenario: Flagged deposit end to end
- **WHEN** a business test confirms an Exchange's deposit, publishes ledger-service's recorded result, reads its screening request and publishes hold for its reference
- **THEN** the public API answers Verifying with the reason `DEPOSIT_SCREENING`, and the Status topic carries a Verifying record keyed by the Exchange ID
