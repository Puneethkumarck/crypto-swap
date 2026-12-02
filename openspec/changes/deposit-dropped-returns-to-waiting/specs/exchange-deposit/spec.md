# Spec Delta

## ADDED Requirements

### Requirement: Deposit-dropped notifications reach the Exchange's Workflow as signals
exchange-service SHALL consume custody-service's deposit-dropped notifications from `custody.deposit-dropped-notifications.v1` and SHALL signal the Workflow whose ID is the notification's Exchange ID with the dropped transfer, on the same terms as deposit notifications: no Exchange ID is skipped, a Workflow not started yet or a Temporal that cannot be reached has it delivered again, and the consumer changes no record itself.

#### Scenario: Dropped notification for an Exchange
- **WHEN** a deposit-dropped notification carrying an Exchange's ID is consumed while that Exchange's Workflow runs
- **THEN** that Workflow receives the dropped transfer's ID

#### Scenario: No Exchange ID
- **WHEN** a deposit-dropped notification carries no Exchange ID
- **THEN** no Workflow is signalled, nothing is recorded and the record is not dead-lettered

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

## MODIFIED Requirements

### Requirement: Deposits that do not fit the Exchange change nothing yet
A deposit in an Asset other than the one the Exchange expects, or a second transfer to an Exchange that has recorded a deposit, SHALL be logged and SHALL change nothing. Moving such an Exchange to Verifying is #39. A second transfer seen while the recorded deposit gains confirmations is applied, with its latest confirmations, once a drop of the recorded deposit returns the Exchange to Waiting.

#### Scenario: Wrong Asset
- **WHEN** a Waiting Exchange that sends USDT receives a deposit notification in USDC
- **THEN** the Exchange stays Waiting and records no deposit

#### Scenario: Second transfer
- **WHEN** an Exchange in Confirming receives a notification for another transfer
- **THEN** its recorded deposit and Status do not change
