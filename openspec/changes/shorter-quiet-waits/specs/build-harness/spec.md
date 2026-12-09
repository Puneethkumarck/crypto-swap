# Spec Delta

## ADDED Requirements

### Requirement: A business test proves silence from a settled Exchange
An exchange-service business test that asserts no further record reaches a topic, or no further email is sent, SHALL wait for the Exchange to be settled and then read the topic to its end, not wait a fixed period. An Exchange is settled when, in two passes in a row with nothing moved between them, every record sent to the service has been consumed, its Workflow has no work pending and no timer due within 5 s, and its outbox holds no record still to relay.

#### Scenario: A late record from an Activity is caught
- **WHEN** the service publishes an extra record from an Activity 2 to 3 s after the end state the test awaited
- **THEN** the test that asserts no such record fails

#### Scenario: A record from a timer due within 5 s is caught
- **WHEN** the Exchange's Workflow holds a timer due within 5 s whose firing publishes a record
- **THEN** the test does not read the topic before that record is published, and a test that asserts no such record fails

#### Scenario: A redelivered inbound record is consumed before the read
- **WHEN** a test sends an inbound record again and asserts the service acted on it once
- **THEN** the topic is read only after the service has consumed the redelivered record and relayed what it caused

#### Scenario: A slow outbox relay is caught
- **WHEN** a record waits in the outbox longer than usual before it is relayed
- **THEN** the test does not read the topic before the record is relayed, and a test that asserts no such record fails

#### Scenario: An Exchange that does not settle fails the test
- **WHEN** an Exchange is not settled within the test's patience
- **THEN** the test fails and says which condition did not hold, rather than reading the topic

#### Scenario: One wait for several topics
- **WHEN** a test asserts on two or more topics after the same action
- **THEN** it waits for the Exchange to settle once and reads each topic to its end
