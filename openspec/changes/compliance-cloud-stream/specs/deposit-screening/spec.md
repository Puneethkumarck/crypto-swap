## ADDED Requirements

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
