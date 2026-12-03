# exchange-deposit Specification

## Purpose

How exchange-service takes custody-service's deposit notifications to an Exchange's Workflow, records the deposit, and holds the Exchange in Confirming until the deposit has the confirmations its Asset needs (ADR-0014, ADR-0024).

## Requirements

### Requirement: Deposit notifications reach the Exchange's Workflow as signals
exchange-service SHALL consume custody-service's deposit notifications from `custody.deposit-notifications.v1` and SHALL signal the Workflow whose ID is the notification's Exchange ID with the deposit it reports. The consumer SHALL change no Exchange record itself; the Workflow's Activity does (ADR-0024). A notification with no Exchange ID SHALL be kept as an unassigned deposit (unassigned-deposits).

#### Scenario: Notification for an Exchange
- **WHEN** a deposit notification carrying an Exchange's ID is consumed while that Exchange's Workflow runs
- **THEN** that Workflow receives the deposit's transfer ID, transaction hash, amount, Asset and confirmations

#### Scenario: Notification with no Exchange ID
- **WHEN** a deposit notification carries no Exchange ID, because no Exchange held the Deposit Address
- **THEN** no Workflow is signalled, the deposit is kept as an unassigned deposit (unassigned-deposits) and the record is not dead-lettered

#### Scenario: Workflow already closed
- **WHEN** a deposit notification names an Exchange whose Workflow has closed
- **THEN** the notification is logged and dropped, changes nothing and is not dead-lettered

#### Scenario: Workflow not started yet
- **WHEN** a deposit notification names an Exchange whose Workflow has not started yet, because its start lags creation
- **THEN** the notification is delivered again, and is applied once the Workflow has started

#### Scenario: Workflow started while its signal was refused
- **WHEN** Temporal refuses a deposit's signal because the Exchange's Workflow has not started, and the Workflow is running by the time exchange-service asks Temporal about it
- **THEN** the notification is delivered again rather than dropped, and is applied

#### Scenario: Temporal cannot be reached
- **WHEN** a deposit notification is consumed while Temporal does not answer or refuses the call
- **THEN** the notification is delivered again rather than dead-lettered at once

### Requirement: The consumer has bounded retries and a dead-letter topic
The deposit notification consumer SHALL try a record a bounded number of times and then send it to the dead-letter topic `custody.deposit-notifications.v1-dlq`, keyed as it was read. A record no redelivery can fix, such as one that is not the contract's JSON, that lacks a field the deposit needs, or whose amount is not positive, SHALL go there at once. Every record on the dead-letter topic SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged with the topic, which the alert watches.

#### Scenario: Unreadable record
- **WHEN** a record on the deposit notification topic is not JSON
- **THEN** it is sent to `custody.deposit-notifications.v1-dlq` without being retried, and `messaging.dlq.messages` for that topic rises by one

#### Scenario: Record missing its transaction hash
- **WHEN** a deposit notification for an Exchange has no transaction hash
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

#### Scenario: Record of nothing received
- **WHEN** a deposit notification for an Exchange has an amount of zero or less
- **THEN** it is sent to the dead-letter topic without being retried, no Workflow is signalled, and the Exchange stays as it was

#### Scenario: Retries spent
- **WHEN** a deposit notification keeps failing for a reason another delivery could fix, such as a Workflow that never starts or a Temporal that cannot be reached
- **THEN** it is tried a bounded number of times and then sent to the dead-letter topic

### Requirement: The first deposit moves the Exchange to Confirming
When the Workflow of a Waiting Exchange, or of an Expired Exchange within its late-deposit window, receives a deposit in the Asset the Exchange expects, an Activity SHALL record the deposit on the Exchange (transfer ID, transaction hash, amount received, confirmations reached and required) and SHALL move the Exchange to Status Confirming, in one transaction with the Status change's outbox entry. From there a late deposit is processed like any other.

#### Scenario: Deposit seen
- **WHEN** a deposit notification reports 0.5 BTC with 0 confirmations for a Waiting Exchange that sends BTC
- **THEN** the Exchange reads as Confirming, with the deposit's transaction hash, 0.5 BTC received, 0 confirmations reached and 2 needed

#### Scenario: Amount differs from the amount to send
- **WHEN** the deposit's amount differs from the Exchange's amount to send
- **THEN** the Exchange records the amount actually received and moves to Confirming

#### Scenario: Deposit after the deadline
- **WHEN** a deposit notification arrives after the Exchange's deposit deadline has passed and the Exchange reads as Expired, within its late-deposit window
- **THEN** the Exchange reads as Confirming with the deposit, and one Status change to Confirming is published after the one to Expired

#### Scenario: Late deposit in another Asset
- **WHEN** an Expired Exchange that sends BTC receives a deposit notification in ETH within its late-deposit window
- **THEN** the Exchange stays Expired and records no deposit

### Requirement: Required confirmations are configuration per Asset
The confirmations each Asset's deposit needs SHALL be read from `DEPOSIT_CONFIRMATIONS_BTC`, `DEPOSIT_CONFIRMATIONS_ETH`, `DEPOSIT_CONFIRMATIONS_USDT_ERC20` and `DEPOSIT_CONFIRMATIONS_USDC_ERC20`, the variables custody-service reads, with the same defaults: 2, 12, 12 and 12. The service SHALL refuse to start when an Asset has no count or a count below 1. The count is fixed on the deposit when it is first recorded.

#### Scenario: Defaults
- **WHEN** none of the variables is set
- **THEN** a BTC deposit needs 2 confirmations and an ETH, USDT or USDC deposit needs 12

#### Scenario: Set by the environment
- **WHEN** `DEPOSIT_CONFIRMATIONS_ETH` is 20
- **THEN** an ETH deposit needs 20 confirmations

#### Scenario: Invalid count
- **WHEN** `DEPOSIT_CONFIRMATIONS_BTC` is 0
- **THEN** the service does not start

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

### Requirement: A redelivered notification changes state once
A notification for the recorded transfer whose confirmations are not above those recorded SHALL change nothing and publish nothing, whether the consumer, the signal or the Activity runs again.

#### Scenario: Same notification twice
- **WHEN** the same deposit notification is consumed twice
- **THEN** the Exchange moves to Confirming once, its Stage history holds one Confirming Stage, and one Status change is published

#### Scenario: Stale notification
- **WHEN** a notification with 3 confirmations arrives after one with 5 was applied
- **THEN** the Exchange keeps 5 confirmations

#### Scenario: Activity run twice
- **WHEN** the Activity that records a deposit runs again with the same deposit
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: Deposits that do not fit the Exchange change nothing yet
A deposit in an Asset other than the one the Exchange expects, or a second transfer to an Exchange that has recorded a deposit, SHALL be logged and SHALL change nothing. Moving such an Exchange to Verifying is #39. A second transfer seen while the recorded deposit gains confirmations is applied, with its latest confirmations, once a drop of the recorded deposit returns the Exchange to Waiting.

#### Scenario: Wrong Asset
- **WHEN** a Waiting Exchange that sends USDT receives a deposit notification in USDC
- **THEN** the Exchange stays Waiting and records no deposit

#### Scenario: Second transfer
- **WHEN** an Exchange in Confirming receives a notification for another transfer
- **THEN** its recorded deposit and Status do not change

### Requirement: Business tests play deposit notifications as events
The business tests SHALL publish deposit notifications on the deposit notification topic as custody-service would, and SHALL assert on what exchange-service's public API answers and on the records on the Status topic.

#### Scenario: Waiting to Confirming end to end
- **WHEN** a business test creates an Exchange and publishes a deposit notification for it
- **THEN** the public API answers Confirming with the deposit, and the Status topic carries a Confirming record keyed by the Exchange ID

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
exchange-service SHALL consume ledger-service's Posting results from its result topic (`ledger-posting-results`, behind ledger-service's `RESOURCE_NAME_PREFIX`) and SHALL signal the Workflow whose ID is the result's Exchange ID with the reference and the outcome, on the same terms as screening results: a closed Workflow has the result logged and dropped, a Workflow not started yet or a Temporal that cannot be reached has it delivered again, a bounded number of tries is followed by the dead-letter topic `{topic}-dlq`, and a record that is not the contract's JSON, or lacks its reference or outcome, goes there at once and is counted on `messaging.dlq.messages`. A result with no Exchange ID SHALL go to the unassigned deposit it names by its Deposit Address and reference (unassigned-deposits); one with neither an Exchange ID nor a Deposit Address goes to the dead-letter topic at once.

#### Scenario: Result for a running Workflow
- **WHEN** a Posting result for an Exchange whose Workflow waits for it is consumed
- **THEN** that Workflow receives the result's reference and outcome

#### Scenario: Result without an outcome
- **WHEN** a Posting result has no outcome
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

#### Scenario: Result with no Exchange ID
- **WHEN** a Posting result carries a Deposit Address and no Exchange ID
- **THEN** no Workflow is signalled and the result is applied to the unassigned deposit it names (unassigned-deposits)

#### Scenario: Result with neither an Exchange ID nor a Deposit Address
- **WHEN** a Posting result carries neither an Exchange ID nor a Deposit Address
- **THEN** it is sent to the dead-letter topic without being retried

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

### Requirement: Deposit-dropped notifications reach the Exchange's Workflow as signals
exchange-service SHALL consume custody-service's deposit-dropped notifications from `custody.deposit-dropped-notifications.v1` and SHALL signal the Workflow whose ID is the notification's Exchange ID with the dropped transfer, on the same terms as deposit notifications: a drop with no Exchange ID is applied to the unassigned deposits (unassigned-deposits), a Workflow not started yet or a Temporal that cannot be reached has it delivered again, and the consumer changes no record itself.

#### Scenario: Dropped notification for an Exchange
- **WHEN** a deposit-dropped notification carrying an Exchange's ID is consumed while that Exchange's Workflow runs
- **THEN** that Workflow receives the dropped transfer's ID

#### Scenario: No Exchange ID
- **WHEN** a deposit-dropped notification carries no Exchange ID
- **THEN** no Workflow is signalled, the drop is applied to the unassigned deposit of that transfer and address (unassigned-deposits) and the record is not dead-lettered

#### Scenario: Workflow not started yet
- **WHEN** a deposit-dropped notification names an Exchange whose Workflow has not started yet
- **THEN** the notification is delivered again

### Requirement: The dropped-notification consumer has bounded retries and a dead-letter topic
The consumer SHALL try a record a bounded number of times and then send it to `custody.deposit-dropped-notifications.v1-dlq`, keyed as it was read. A record that is not the contract's JSON, or that lacks its transfer ID, SHALL go there at once. Every record on that dead-letter topic SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged with the topic, which the alert watches (ADR-0014).

#### Scenario: Unreadable record
- **WHEN** a record on the deposit-dropped topic is not JSON
- **THEN** it is sent to `custody.deposit-dropped-notifications.v1-dlq` without being retried, and `messaging.dlq.messages` for that topic rises by one

#### Scenario: Record missing its transfer ID
- **WHEN** a deposit-dropped notification for an Exchange has no transfer ID
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

#### Scenario: Retries spent
- **WHEN** a deposit-dropped notification keeps failing because the Exchange's Workflow never starts
- **THEN** it is tried a bounded number of times and then sent to the dead-letter topic

### Requirement: A dropped deposit returns a Confirming Exchange to Waiting
When the Workflow of an Exchange in Stage `DEPOSIT_CONFIRMING` receives the drop of its recorded deposit's transfer, an Activity SHALL move the Exchange to `AWAITING_DEPOSIT` and forget the deposit, in one transaction with the Status change's outbox entry. The Exchange SHALL keep its Deposit Address and deposit deadline. Run again, the Activity SHALL change nothing.

#### Scenario: Drop before the deadline
- **WHEN** an Exchange in Confirming with 1 of 12 confirmations receives the drop of its deposit's transfer before its deadline
- **THEN** it reads as Waiting with no deposit and the same Deposit Address, its Stage history ends with `DEPOSIT_CONFIRMING` and `AWAITING_DEPOSIT`, and one Status change to Waiting is published

#### Scenario: Drop Activity run twice
- **WHEN** the Activity that applies a drop runs again for the same transfer
- **THEN** the Exchange and the outbox are as after its first run

#### Scenario: Drop of another transfer
- **WHEN** an Exchange in Confirming receives the drop of a transfer other than its recorded deposit's
- **THEN** nothing changes and nothing is published

#### Scenario: Waiting end to end
- **WHEN** a business test publishes a deposit notification and then a deposit-dropped notification of the same transfer for a new Exchange
- **THEN** the public API answers Waiting with no deposit, and the Status topic carries a Confirming record and then a Waiting record keyed by the Exchange ID

### Requirement: The expiry applies again after a drop
Once a drop returns an Exchange to Waiting, its Workflow SHALL wait for a deposit until the Exchange's original deposit deadline, and SHALL then expire it as any Waiting Exchange, with its late-deposit window measured from that deadline.

#### Scenario: Drop before the deadline, no new deposit
- **WHEN** a deposit is dropped 2 hours after the start of a Workflow whose deadline is 24 hours away, on Temporal's time-skipping test environment, and no other deposit comes
- **THEN** the Exchange is Waiting 23 hours after the start and Expired 24 hours after it

#### Scenario: Drop after the deadline
- **WHEN** a deposit made before the deadline is dropped after the deadline has passed
- **THEN** the Exchange moves to Waiting and at once to Expired, and the Status changes to Waiting and then Expired are published

#### Scenario: Drop of a late deposit
- **WHEN** an Expired Exchange's late deposit, received 3 days after its deadline, is dropped a day later
- **THEN** the Exchange is Expired again, its Stage history ends with `EXPIRED`, `DEPOSIT_CONFIRMING`, `AWAITING_DEPOSIT` and `EXPIRED`, and the Workflow completes 7 days after the deadline if no other deposit comes

#### Scenario: New deposit after the drop
- **WHEN** a deposit of another transfer arrives after a drop returned the Exchange to Waiting
- **THEN** it is recorded as the Exchange's deposit and the Exchange moves to Confirming

### Requirement: The Workflow keeps the order of a drop and its reports
The Workflow SHALL apply deposit and drop signals in the order received and SHALL remember every dropped transfer: a deposit signal for a dropped transfer, received before or after its drop, SHALL NOT be recorded. A deposit of another transfer received while the Exchange was Confirming SHALL be applied, with its latest confirmations, once a drop returns the Exchange to Waiting.

#### Scenario: Report after its drop
- **WHEN** the drop of a transfer is signalled before a deposit signal of that transfer, as the two topics are not ordered with each other
- **THEN** the deposit is not recorded and the Exchange stays Waiting

#### Scenario: Replacement seen before the drop
- **WHEN** an Exchange in Confirming with transfer A receives a deposit of transfer B, and then the drop of A
- **THEN** after the drop the Exchange records B's deposit and is in Confirming, and the Status changes to Waiting and then Confirming are published

### Requirement: A drop after the confirmations changes nothing and alerts an operator
A drop of an Exchange's recorded deposit once it has its confirmations (any Stage from `DEPOSIT_CONFIRMED` on, Status Confirming or Verifying), whether its Workflow is running or closed, SHALL change no state, publish nothing and be logged at ERROR, naming the Exchange and the transfer, as waiting for an operator.

#### Scenario: Drop of a confirmed deposit
- **WHEN** the drop of the recorded deposit's transfer arrives for an Exchange whose deposit is confirmed and whose Posting is requested
- **THEN** the Exchange's Stage, deposit and Status do not change, nothing is published, and an ERROR is logged for an operator

#### Scenario: Drop after the Workflow closed
- **WHEN** the drop of the recorded deposit's transfer arrives for an Exchange held in Verifying, whose Workflow has completed
- **THEN** nothing changes, the notification is not dead-lettered, and an ERROR is logged for an operator
