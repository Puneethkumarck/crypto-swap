## Why

ADR-0014 now names Spring Cloud Stream's Kafka binder for every service's messaging. compliance-service's deposit screening consumer and outbox sender (#20) were built directly on Spring Kafka (`@KafkaListener`, `DefaultErrorHandler`, `KafkaTemplate`), so it is the one exception `docs/agents/harness.md` lists. Issue #73 moves it to the binder with no change in behaviour.

## What Changes

- The deposit screening request consumer becomes a functional binding (`depositScreeningRequest`) on the Kafka binder, in the same consumer group (`compliance-service`), so committed offsets carry over.
- Retries stay three attempts in all, a second apart; non-retryable failures (unreadable, invalid, reused reference, Didit refusal) go to `<topic>-dlt` at once.
- The dead-letter topic is written by the record's key, not the original partition, through a binder partition function.
- A dead-letter binding reads `<topic>-dlt` in its own group, logs each record at ERROR and counts it on `messaging.dlq.messages` with tag `queue` = the dead-letter topic, a counter that exists at zero from start-up.
- The outbox handler publishes through `StreamBridge` with the service's own JSON and the Exchange ID as key; producer sends are synchronous, so a send counts only once the broker acknowledges it.
- Spring Kafka's configuration class (error handler, converter, `NewTopics`) is removed; the binder provisions topics without growing an existing one.
- Tests and fixtures drop `KafkaTemplate` and Spring Kafka's consumer factory for plain Kafka clients; the binder's brokers come from the Kafka container.
- `docs/agents/harness.md` no longer names compliance-service as the Spring Kafka exception; the #20 Spring Kafka learning is reduced to what still applies.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `deposit-screening`: the dead-letter requirement now states that the dead-letter topic is partitioned by key and that the result is sent only once the broker acknowledges it; behaviour is otherwise unchanged.

## Impact

- `compliance-service/compliance-service`: build file (Spring Cloud Stream and its Kafka binder replace the Spring Boot Kafka starter), `application.yml`, `application/config`, `application/stream`, `infrastructure/stream`, test fixtures and the Kafka tests.
- `docs/agents/harness.md`, `docs/agents/learnings.md`.
- No contract, topic name, consumer group or wire format changes.
