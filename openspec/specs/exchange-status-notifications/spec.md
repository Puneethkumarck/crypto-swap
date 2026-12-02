# exchange-status-notifications Specification

## Purpose

The Status topic: every change of an Exchange's Guest-facing Status, published by exchange-service through its outbox so that later consumers, such as the Notifier and Delegate webhooks, can follow an Exchange (ADR-0006, ADR-0014).

## Requirements

### Requirement: Every Status change is published
Whenever an Exchange's Stage changes to one whose Status differs from the Status before, exchange-service SHALL publish an Exchange Status changed event carrying the Exchange ID, the new Status and the time of the change. A Stage change that keeps the Status SHALL publish none. Creating an Exchange in Waiting is not a change and SHALL publish none.

#### Scenario: Waiting to Confirming
- **WHEN** an Exchange's first deposit moves it from Waiting to Confirming
- **THEN** one event with that Exchange ID, Status `CONFIRMING` and the time of the change is published

#### Scenario: Stage change within a Status
- **WHEN** an Exchange in Confirming has its deposit confirmed
- **THEN** no event is published

#### Scenario: Creation
- **WHEN** an Exchange is created
- **THEN** no Status event is published

### Requirement: Status changes go through the outbox, keyed by the Exchange ID
The event SHALL be written to exchange-service's outbox in the transaction that records the Stage change, and sent to `exchange-exchange-status-notifications` only after that transaction commits, keyed by the Exchange ID (ADR-0014). A send the broker does not acknowledge SHALL fail and be tried again. The contract and the topic name SHALL live in `exchange-service-api`.

#### Scenario: Published to Kafka
- **WHEN** an Exchange's Status changes
- **THEN** a record keyed by its Exchange ID, with the contract's fields, arrives on `exchange-exchange-status-notifications`

#### Scenario: Change rolled back
- **WHEN** the transaction that records a Stage change does not commit
- **THEN** no Status event is sent

#### Scenario: Broker does not take the record
- **WHEN** the broker does not acknowledge a Status event the outbox sends
- **THEN** the send fails and the outbox tries it again, rather than counting it as sent
