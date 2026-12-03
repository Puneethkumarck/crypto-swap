## MODIFIED Requirements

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
