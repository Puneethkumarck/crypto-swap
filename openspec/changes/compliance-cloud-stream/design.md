## Context

compliance-service (#20) consumes deposit screening requests with `@KafkaListener` and Spring Kafka's `DefaultErrorHandler` plus a `DeadLetterPublishingRecoverer`, and sends outbox records with `KafkaTemplate`. ADR-0014 requires Spring Cloud Stream's Kafka binder in every service. venue-service (#23) and ledger-service (#19) already use the binder; their setup is the model, with the differences below where copying them would change compliance-service's behaviour.

## Goals / Non-Goals

**Goals:** the binder for consuming, dead-lettering and publishing; the same group, topics, dead-letter topic name, retry count and spacing, metric name and tag, keys and JSON; the #20 tests asserting what they assert today.

**Non-Goals:** renaming topics to `-dlq`, a topic name prefix, the standard's `DlqMetrics` gauge, any domain change.

## Decisions

1. **Consumer binding.** `DepositScreeningRequestListener` becomes the `depositScreeningRequest` bean (a `Consumer<DepositScreeningRequest>` through `PayloadValidatingConsumer`). Binding `depositScreeningRequest-in-0`: destination `${application.event-routing.inbound.deposit-screening-request}`, group `${spring.application.name}` (the binder ignores `spring.kafka.consumer.group-id`, and a new group would lose committed offsets).
2. **Retries.** `max-attempts: 3`, `back-off-initial-interval: 1000`, `back-off-multiplier: 1.0` (the binder's default multiplier is 2; today's back-off is a fixed second). `retryable-exceptions` lists `NonRetryableMessageException`, `MessageConversionException` and `tools.jackson.core.JacksonException` as `false`, as plain YAML keys (learning #23).
3. **Dead-letter topic.** `enable-dlq: true`, `dlq-name: <topic>-dlt` (`EventRouting.DEAD_LETTER_SUFFIX` stays). The binder sends to the original partition by default; a `DlqPartitionFunction` bean returning `null` lets the producer choose the partition by key, as #20's resolver with partition `-1` did. The binder sends the raw key and value bytes, so an unreadable record lands unchanged.
4. **Alert.** A `depositScreeningRequestDeadLetters` binding reads `<topic>-dlt` in group `${spring.application.name}-dead-letters`. `DeadLetterConsumer` logs each record at ERROR with the binder's `x-original-topic`, `x-exception-fqcn` and `x-exception-message` headers and increments `messaging.dlq.messages` with `queue` = the topic it was received from (the dead-letter topic, as today; venue-service tags the original topic). The counter for every consumed topic's dead-letter topic is registered at zero when the bean is built. Counting is now a moment after the dead letter is written rather than in the same call; the tests that compare against a baseline let the counter catch up with the records already on the dead-letter topic before they read it.
5. **Outbox.** `ComplianceOutboxHandler` sends `MessageBuilder.withPayload(jsonMapper.writeValueAsBytes(payload))` with `KafkaHeaders.KEY` = the key's UTF-8 bytes and content type `application/json` through `StreamBridge.send(destination, message)`. The service's own `JsonMapper` keeps the wire format. `spring.cloud.stream.kafka.default.producer.sync: true` makes the send wait for the acknowledgement; the binder waits `delivery.timeout.ms` + 5 s, and `delivery.timeout.ms: 8000` from `spring.kafka.producer.properties` reaches the binder's producer (it merges Spring Boot's producer properties). A `false` return or a thrown send becomes `IllegalStateException("Send failed to <topic>")`.
6. **Topics.** `KafkaConfiguration` (converter, error handler, `NewTopics`) is removed. The binder creates the request and dead-letter topics at start-up and the result topic on the first send, never growing an existing topic (`auto-add-partitions` stays false).
7. **Build.** `spring-cloud-stream` and `spring-cloud-stream-binder-kafka` replace `spring-boot-starter-kafka` (the binder brings `spring-boot-kafka`, so `spring.kafka.*` still binds). Test fixtures depend on `kafka-clients`, not `spring-kafka`.
8. **Tests.** `TestcontainersConfiguration` registers `spring.cloud.stream.kafka.binder.brokers` from the container (learning #19). `KafkaTestTopic` uses a plain `KafkaConsumer`; a `KafkaTestProducer` fixture replaces `KafkaTemplate` in tests. The listener integration test runs with `min-partition-count=2`, so the request and dead-letter topics have two partitions and a record sent to the partition its key does not select proves the dead letter is placed by key. A binder check (as custody-service's) proves the producer is synchronous. An ArchUnit test proves no production class uses `@KafkaListener`, `org.springframework.kafka.listener` or `KafkaTemplate`.

## Risks / Trade-offs

- [The alert counter lags the dead letter by one poll] → the same as venue-service and ledger-service; the record is on the topic either way.
- [The binder's own admin creates the result topic only on first send] → a missing topic is created then; nothing reads it before a result exists.
