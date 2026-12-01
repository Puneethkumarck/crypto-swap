## 1. Build and test plumbing

- [x] 1.1 Replace `spring-boot-starter-kafka` with `spring-cloud-stream` and `spring-cloud-stream-binder-kafka`; test fixtures take `kafka-clients` instead of `spring-kafka`
- [x] 1.2 Register `spring.cloud.stream.kafka.binder.brokers` from the Kafka container in `TestcontainersConfiguration`
- [x] 1.3 Rewrite `KafkaTestTopic` on a plain `KafkaConsumer` and add a `KafkaTestProducer` fixture; move the Kafka tests off `KafkaTemplate` and `KafkaAdmin`

## 2. Consumer, retries and dead letters

- [x] 2.1 Turn the listener into the `depositScreeningRequest` functional binding in group `compliance-service`, with three attempts a second apart and the non-retryable exceptions listed
- [x] 2.2 Dead-letter to `<topic>-dlt`, partitioned by key through a `DlqPartitionFunction` bean; test it with a record sent to the partition its key does not select
- [x] 2.3 Replace `DeadLetterAlertingRecoverer` with a `DeadLetterConsumer` binding that logs at ERROR and counts `messaging.dlq.messages` (tag `queue` = dead-letter topic, registered at zero); unit test it
- [x] 2.4 Remove `KafkaConfiguration`

## 3. Outbox

- [x] 3.1 Send through `StreamBridge` with the service's JSON and the key as UTF-8 bytes; unit test the message, a refused and a thrown send
- [x] 3.2 Make producer sends synchronous and check it through the binder in an integration test

## 4. Checks and docs

- [x] 4.1 ArchUnit test: no production class uses `@KafkaListener`, Spring Kafka's listener package or `KafkaTemplate`
- [x] 4.2 `docs/agents/harness.md` drops compliance-service as the Spring Kafka exception; the #20 learning keeps only what still applies
- [x] 4.3 `make check` passes
