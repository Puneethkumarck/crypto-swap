# Spec Delta

## MODIFIED Requirements

### Requirement: The Exchange stays in Confirming until the confirmations are reached
A later notification for the recorded transfer with more confirmations SHALL update the confirmations reached. While they are below the required count the Exchange SHALL stay in Confirming. Once they reach it, the Exchange SHALL record that its deposit is confirmed, still in Status Confirming until it is recorded in the Ledger and screened (exchange-deposit-screening), and its Workflow SHALL wait for no more deposit notifications.

#### Scenario: Confirmations rise
- **WHEN** an Exchange in Confirming with 0 of 12 confirmations receives a notification of the same transfer with 5
- **THEN** it reads as Confirming with 5 of 12 confirmations and publishes no Status change

#### Scenario: Confirmations reached
- **WHEN** an Exchange in Confirming with 5 of 12 confirmations receives a notification of the same transfer with 12
- **THEN** it reads as Confirming with 12 of 12 confirmations, its deposit is confirmed, and no Status change is published

#### Scenario: Reached at first sight
- **WHEN** a Waiting Exchange's first deposit notification already has the required confirmations
- **THEN** the Exchange moves to Confirming with its deposit confirmed, and one Status change to Confirming is published

#### Scenario: Notification after confirmation
- **WHEN** a notification with more confirmations arrives after the deposit is confirmed, whether it is being recorded in the Ledger, screened or held
- **THEN** nothing changes

## ADDED Requirements

### Requirement: A confirmed deposit is recorded in the Ledger as owed to the Guest
Once an Exchange's deposit has the confirmations its Asset needs, an Activity of its Workflow SHALL move the Exchange to `DEPOSIT_POSTING_TRIGGERED` and SHALL publish a Posting request to ledger-service, in one transaction through the outbox, keyed by the Exchange ID, with the reference `{exchangeId}:DEPOSIT_POSTING_TRIGGERED`, the description `Deposit received`, and two entries in the deposit's Asset for the amount received: a debit of `CUSTODY` and a credit of `OWED_TO_GUESTS`. Running the Activity again SHALL change nothing.

#### Scenario: Deposit-received Posting
- **WHEN** a BTC Exchange's deposit of 0.5 BTC reaches its confirmations
- **THEN** one Posting request is published on ledger-service's request topic, keyed by the Exchange ID, with the reference `{exchangeId}:DEPOSIT_POSTING_TRIGGERED`, a debit of `CUSTODY` 0.5 BTC and a credit of `OWED_TO_GUESTS` 0.5 BTC, and no screening request is published yet

#### Scenario: No Posting before confirmation
- **WHEN** an Exchange's deposit has fewer confirmations than it needs
- **THEN** no Posting request is published

#### Scenario: Redelivered notification posts once
- **WHEN** the deposit notification that confirmed a deposit is consumed again
- **THEN** no second Posting request is published

### Requirement: ledger-service's Posting results reach the Exchange's Workflow as signals
exchange-service SHALL consume ledger-service's Posting results from its result topic (`ledger-posting-results`, behind ledger-service's `RESOURCE_NAME_PREFIX`) and SHALL signal the Workflow whose ID is the result's Exchange ID with the reference and the outcome, on the same terms as screening results: a closed Workflow has the result logged and dropped, a Workflow not started yet or a Temporal that cannot be reached has it delivered again, a bounded number of tries is followed by the dead-letter topic `{topic}-dlq`, and a record that is not the contract's JSON, or lacks its Exchange ID, reference or outcome, goes there at once and is counted on `messaging.dlq.messages`.

#### Scenario: Result for a running Workflow
- **WHEN** a Posting result for an Exchange whose Workflow waits for it is consumed
- **THEN** that Workflow receives the result's reference and outcome

#### Scenario: Result without an outcome
- **WHEN** a Posting result has no outcome
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

### Requirement: A recorded Posting completes the step; a refused or missing one stops the Exchange for an operator
The Workflow SHALL apply the first Posting result for the reference it is waiting on, once, through an Activity. `POSTED` SHALL move the Exchange to `DEPOSIT_POSTING_COMPLETED`, and the Workflow SHALL then have the deposit screened (exchange-deposit-screening). `REFUSED` SHALL move it to `DEPOSIT_POSTING_FAILED`, log at ERROR that it waits for an operator, and the deposit SHALL NOT be screened; the operator's retry is #40. While in `DEPOSIT_POSTING_FAILED` the guest read SHALL answer `delayed` true. Every Posting Stage SHALL read as Confirming.

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `DEPOSIT_POSTING_TRIGGERED` receives `POSTED` for its reference
- **THEN** the Exchange moves to `DEPOSIT_POSTING_COMPLETED` and then to `DEPOSIT_SCREENING_TRIGGERED`, and reads as Confirming

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its reference
- **THEN** the Exchange is in `DEPOSIT_POSTING_FAILED`, reads as Confirming with `delayed` true, and no screening request is published

#### Scenario: Same result twice
- **WHEN** the Workflow receives the same Posting result twice
- **THEN** its Activity runs once for it, and one screening request is published

### Requirement: The wait for a Posting result has a timeout, then an operator
The wait SHALL end after `application.exchange.posting-timeout` (`EXCHANGE_POSTING_TIMEOUT`, 30 minutes by default) with no result. An Activity SHALL then move the Exchange to `DEPOSIT_POSTING_FAILED` and log at ERROR that it waits for an operator, and the Workflow SHALL keep waiting, so a later `POSTED` still completes the step.

#### Scenario: No result in time
- **WHEN** no Posting result arrives within the timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `DEPOSIT_POSTING_FAILED` and the Workflow is still running

#### Scenario: Late result
- **WHEN** `POSTED` for the reference arrives after the timeout
- **THEN** the Exchange moves to `DEPOSIT_POSTING_COMPLETED` and its deposit is screened

#### Scenario: Invalid timeout
- **WHEN** `EXCHANGE_POSTING_TIMEOUT` is zero or negative
- **THEN** the service does not start
