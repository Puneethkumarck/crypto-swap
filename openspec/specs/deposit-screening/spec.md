# deposit-screening Specification

## Purpose

compliance-service screens each deposit an Exchange receives when exchange-service asks for it on Kafka, and answers with one decision on a result topic, once per request, through its outbox.

## Requirements

### Requirement: A deposit screening request is answered with one decision
compliance-service SHALL consume deposit screening requests from its request topic, each carrying an Exchange ID, an idempotent reference, an Asset, the Deposit Address, the transaction hash and the amount received. It SHALL screen the deposit transaction, decide proceed, hold or refuse under the Compliance policy's deposit rules, and publish on its result topic the Exchange ID, the reference and the decision, with no vendor result, score or name.

#### Scenario: Clean deposit
- **WHEN** a deposit screening request arrives for a transaction the vendor reports clean
- **THEN** a result with the request's Exchange ID and reference and the decision proceed is published

#### Scenario: Flagged deposit
- **WHEN** a deposit screening request arrives for a transaction the vendor flags
- **THEN** a result with the decision hold is published, under the default Compliance policy

#### Scenario: Vendor unavailable
- **WHEN** a deposit screening request arrives and the vendor does not answer usably, or has not finished screening the transaction
- **THEN** a result with the decision hold is published, under the default Compliance policy, and never proceed unless the policy is configured so

### Requirement: A redelivered request is screened once
A deposit screening request whose idempotent reference is already in the compliance record SHALL NOT be screened, recorded or published again, whatever its result was. Of two deliveries of one reference processed at the same time, only one SHALL be recorded and published.

#### Scenario: Request delivered twice
- **WHEN** the same deposit screening request is delivered twice
- **THEN** the vendor is called once, the compliance record holds one deposit screening for the reference, and one result is published

#### Scenario: Reference reused for another deposit
- **WHEN** a request names a reference already on record for another Exchange ID, Deposit Address, transaction hash or amount
- **THEN** it is not screened, nothing is recorded or published for it, and it is sent to the dead-letter topic

#### Scenario: Redelivery after an unavailable result
- **WHEN** a request was answered hold because the vendor was unavailable and the same request is delivered again
- **THEN** it is not screened again and no second result is published

### Requirement: The result is published through the outbox, keyed by the Exchange ID
The deposit screening record and its result SHALL be committed together: the result is published only after the record is committed, and a record is never committed without its result. Every result SHALL be keyed by the Exchange ID.

#### Scenario: Result keyed by Exchange ID
- **WHEN** a result is published
- **THEN** its Kafka key is the request's Exchange ID

#### Scenario: Record write fails
- **WHEN** the deposit screening cannot be recorded
- **THEN** no result is published for it

### Requirement: Failed requests end in a dead-letter topic that raises an alert
A request that fails SHALL be sent to the request topic's dead-letter topic: at once when it is unreadable, invalid, reuses a reference for another deposit, or is refused by the vendor for our configuration, and after at most three attempts in all when the failure is retryable. Each record sent there SHALL be logged at ERROR and counted on the `messaging.dlq.messages` metric, tagged with the dead-letter topic, on which an alert fires.

#### Scenario: Unreadable request
- **WHEN** a record on the request topic is not a readable deposit screening request
- **THEN** it is sent to the dead-letter topic once, without retry, nothing is recorded or published, and the metric counts it

#### Scenario: Invalid request
- **WHEN** a request has no Exchange ID, no reference, a blank Deposit Address or transaction hash, an amount that is not positive, more than 20 whole digits, or more decimal places than its Asset has
- **THEN** it is sent to the dead-letter topic without retry, and the vendor is not called

#### Scenario: Database unreachable
- **WHEN** processing a request fails because the database cannot be reached or a connection is lost
- **THEN** the failure is treated as retryable

#### Scenario: Retryable failure that persists
- **WHEN** processing a request fails with a retryable error on every attempt
- **THEN** it is attempted three times and then sent to the dead-letter topic

#### Scenario: Retryable failure that clears
- **WHEN** processing a request fails with a retryable error once and then succeeds
- **THEN** one result is published and nothing is sent to the dead-letter topic

#### Scenario: Vendor refuses our configuration
- **WHEN** the vendor answers a 4xx other than 429 or 418 to a deposit screening
- **THEN** nothing is recorded or published and the request is sent to the dead-letter topic

### Requirement: The contracts are versioned in the api module
The request and result contracts SHALL be types in `compliance-service-api`, checked for binary compatibility by japicmp against the published baseline (ADR-0014). The request and result topic names SHALL be configuration.

#### Scenario: Contracts in the api module
- **WHEN** another service builds against `compliance-service-api`
- **THEN** it can publish a deposit screening request and read a deposit screening result with the types the service itself uses

### Requirement: Messaging goes through the platform's Kafka binder
compliance-service SHALL consume deposit screening requests and publish results through Spring Cloud Stream's Kafka binder, as ADR-0014 requires of every service, with no Spring Kafka listener, listener error handler or Kafka template of its own. The consumer group, topic names and wire format SHALL stay what they were.

#### Scenario: No Spring Kafka messaging in the service
- **WHEN** the service's production classes are checked
- **THEN** none uses a Spring Kafka listener annotation, listener container error handler or `KafkaTemplate`

#### Scenario: Consumer group kept
- **WHEN** the service consumes the request topic
- **THEN** it does so in the consumer group named after the service, so offsets committed before the move still apply

### Requirement: A result counts as sent only once the broker has it
A result SHALL leave the outbox as sent only after the broker has acknowledged it; a send the broker does not acknowledge SHALL fail, so the outbox tries the record again.

#### Scenario: Broker acknowledgement awaited
- **WHEN** the outbox sends a result
- **THEN** the send waits for the broker's acknowledgement before it returns

#### Scenario: Failed send retried
- **WHEN** a send fails or is refused
- **THEN** the outbox handler throws, and the record is not marked sent

### Requirement: Dead letters keep each Exchange's records together
A record sent to the dead-letter topic SHALL keep its key and value, and SHALL be placed on the dead-letter topic's partition chosen by its key, whatever partition it was read from, so one Exchange's dead letters stay in order and the dead-letter topic needs no particular partition count.

#### Scenario: Dead letter partitioned by key
- **WHEN** a request read from a partition other than its key's is sent to the dead-letter topic
- **THEN** it lands on the dead-letter partition its key selects, with its key and value unchanged
