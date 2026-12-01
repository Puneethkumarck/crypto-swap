# Design

## Context

compliance-service (#11) screens a Recipient Address on a synchronous internal route, records each result in `address_screening`, and has `spring-boot-starter-kafka` on its classpath and a Kafka container in its tests, but no producer, consumer or outbox yet. No service in the repo has one; this is the first. The Architecture standard prescribes Namastack Outbox, `EventPublisher<T>`/`EventHandler<T>` ports, a `PayloadValidatingConsumer<T>`, `RetryableException`, `NonRetryableMessageException` and `EventRouting`, and sends Kafka through Spring Cloud Stream. ADR-0014 says consumers use *Spring Kafka's error handler* with bounded retries and a dead-letter topic per consumed topic.

## Goals / Non-Goals

**Goals:**
- One consumer, one outbox and one dead-letter topic in compliance-service, shaped as the standard's building blocks so the next services can copy them.
- Exactly one recorded screening and one published result per idempotent reference.

**Non-Goals:**
- exchange-service publishing the request or consuming the result (its own ticket).
- Operator review decisions and KYC document links in the record (#35 and later).
- Checking that a redelivered reference carries the same payload; a second payload under a known reference is logged and dropped.
- Topic provisioning in a real cluster; the service declares its topics, the deployment may pre-create them.

## Decisions

### Spring Kafka, not Spring Cloud Stream
ADR-0014 names Spring Kafka's error handler for consumers, and where a standard and an ADR disagree the ADR wins. The listener is a `@KafkaListener` method on a class that extends the standard's `PayloadValidatingConsumer<T>`; the container uses a `DefaultErrorHandler` with a `FixedBackOff` of 1 s and 2 retries (3 attempts, the standard's `max-attempts: 3`) and a `DeadLetterPublishingRecoverer` to `<topic>-dlt`, partitioned by key. The outbox handler sends with a `KafkaTemplate<String, String>`, not `StreamBridge`. Alternative: Spring Cloud Stream's Kafka binder, which also wraps Spring Kafka, but adds a dependency the build deferred, a second configuration model, and a compatibility risk on Spring Boot 4.2 for no behaviour we need. Recorded in `harness.md`.

### JSON as strings on the wire
Producer and consumer use `StringSerializer`/`StringDeserializer`; the listener converts the JSON into the contract with Spring Kafka's Jackson 3 message converter, and the outbox handler writes the contract with the application's `JsonMapper`. A record that cannot be read fails conversion, which the error handler treats as not retryable, so the original bytes land on the dead-letter topic unchanged and can be replayed. No type headers are written or read, so exchange-service's classes never leak into ours.

### Retry classification
`PayloadValidatingConsumer` validates the contract with the Jakarta `Validator` and throws `NonRetryableMessageException` on a violation. It rethrows exceptions that implement the domain marker `RetryableException`, extend `OptimisticLockingFailureException`, or say the database cannot be reached for the moment (`TransientDataAccessException`, `RecoverableDataAccessException`, `DataAccessResourceFailureException`, `CannotCreateTransactionException`, `TransactionSystemException`, JDBC's transient and recoverable exceptions), as the failure or any of its causes, and wraps everything else, `ScreeningProviderClientException` included, in `NonRetryableMessageException`, which the error handler lists as not retryable. A bad credential therefore reaches the dead-letter topic at once, with nothing recorded.

### The alert is a counter on dead-lettered records
The recoverer is wrapped so that the counter of every dead-letter topic exists at zero from start-up, and each record it publishes is logged at ERROR (topic, partition, offset, key, cause) and counted on `messaging.dlq.messages` with tag `queue=<dead-letter topic>`. The standard describes a gauge of dead-letter depth refreshed every minute; a counter needs no admin-client polling and lets the alert fire on `increase(...) > 0`. Departure noted in `harness.md`.

### Idempotency by a unique reference, vendor call outside the transaction
`deposit_screening.reference` is unique. `DepositScreeningRequestedEventHandler.handle` (not transactional, unlike the standard's event handlers) returns at once when the reference is on record; otherwise it calls the vendor, then `DepositScreeningCommandHandler.record` saves the screening and publishes the domain event in one transaction. The repository adapter flushes and turns a breach of `uk_deposit_screening_reference`, and only that, into the domain's `DuplicateScreeningReferenceException`; the service catches it and returns, so the losing delivery commits nothing and publishes nothing. A request under a reference on record for another deposit (another Exchange ID, address, hash or amount) is refused with `ReusedScreeningReferenceException`, so it reaches the dead-letter topic and alerts; the loser of a race on the unique key checks the winner the same way. Unlike the Recipient Address rule, an unavailable result is final for its reference, because a result has already been published for it; exchange-service asks again under a new reference if it wants another screening. Kafka keys by Exchange ID, so redeliveries of one request normally go to one consumer in order; the unique key covers rebalances.

### Outbox
Namastack Outbox 2.0.0 (`io.namastack:namastack-outbox-starter-jdbc`, built for Spring Boot 4.2 and Jackson 3) on compliance-service's MySQL schema, tables `compliance_service_outbox_record`, `_instance`, `_partition` from the jar's `schema/mysql/outbox-tables.sql` with the prefix, created by Flyway; `schema-initialization.enabled: false`; the standard's `namastack.outbox` block. `OutboxEventPublisher` (in `infrastructure.stream`) implements the domain `EventPublisher<DepositScreenedEvent>` under `@Transactional(propagation = MANDATORY)`, maps to the `DepositScreeningDecision` contract and calls `outbox.schedule(contract, exchangeId)`. `ComplianceOutboxHandler` has the one `@OutboxHandler`, finds the route in `EventRouting` and sends synchronously, throwing on failure, and the `@OutboxFallbackHandler(disposition = FAIL)` logs and counts `outbox.records.failed`. JPA and Namastack's `JdbcClient` share the transaction because `JpaTransactionManager` exposes its connection to JDBC.

### Contracts and topics
In `compliance-service-api` (`api.model`): `DepositScreeningRequest(UUID exchangeId, String reference, Asset asset, String depositAddress, String transactionHash, BigDecimal amount)` with Bean Validation (reference 1 to 128 characters, the limit of Didit's transaction id; address and hash non-blank, at most 128 characters, no surrounding spaces; amount positive), `DepositScreeningDecision(UUID exchangeId, String reference, Decision decision)` and `ComplianceRecordResponse`. The amount is a `BigDecimal` in the contract and a `CryptoAmount` in the domain (ADR-0013), so too many decimals fail when mapping and go to the dead-letter topic. The amount also has at most 20 whole digits and 18 decimals, the `DECIMAL(38, 18)` column. Topic names are `application.event-routing` properties, validated non-blank: inbound `deposit-screening-request: compliance-deposit-screening-requests`, outbound `DepositScreeningDecision: {channel: KAFKA, destination: compliance-deposit-screening-results}`. The service declares the request, dead-letter and result topics as `NewTopic` beans without a partition count, so a missing topic gets the broker's default and an existing one is never grown (growing would move keys between partitions). The dead-letter recoverer partitions by key, so the dead-letter topic needs no particular partition count. The producer's delivery timeout (8 s) is below the outbox handler's 10 s wait, so a send the handler gave up on never lands beside the retry's. Every listener consumes in `spring.kafka.consumer.group-id`, not a group named after its id, and takes at most 10 records per poll, so ten 4 s vendor calls stay far inside `max.poll.interval.ms`.

### Compliance policy per kind
`CompliancePolicy` becomes `CompliancePolicy(ScreeningPolicy recipientAddress, ScreeningPolicy deposit)`, and the existing three-rule record is renamed `ScreeningPolicy`. Configuration moves to `application.compliance-policy.recipient-address.on-*` and `.deposit.on-*`. A flagged deposit holds, because #3 sends a flagged deposit to Verifying for an operator; an unavailable vendor holds too, never proceeds, because the coins are already ours and an operator can release or refund. Alternative: one policy for both, which would refuse a flagged deposit with no review.

### Didit transaction screening
`POST /v3/transactions/` with `transaction_id` a new UUID per call (Didit answers 400 to a reused id, which our rule would treat as our own fault, and a later redelivery never reaches the vendor anyway), `transaction_category: finance`, `include_crypto_screening: true`, `transaction_details` `{direction: INBOUND, amount: "<plain decimal>", currency: <coin>, currency_kind: crypto, action_type: deposit, payment_reference_id: <hash>, crypto_params.crypto_chain: BTC|ETH}`, and `subject` `{entity_type: individual, vendor_data: <Exchange ID>, full_name: "Guest", payment_method: {method_type: crypto_wallet, account_id: <Deposit Address>}}`. Didit requires a subject name and a Guest has none, so the adapter sends the fixed word "Guest" and the Exchange ID as our identifier. The answer is mapped from every `provider_results[]` entry with `result_type` `TRANSACTION_SCREENING`. A flag Didit has given wins first: a `DECLINED` transaction, or any completed screening whose severity is in `flagged-severities`, is flagged. Otherwise none, any with a status other than `COMPLETED` or a severity outside Didit's list, or no transaction `status`, gives unavailable; then a transaction left `APPROVED` is clear and any other status flagged. Didit may finish a screening later and say so by webhook; v1 does not take that webhook, so a pending screening is unavailable and the deposit rules hold it.

### Compliance record read
`GET /internal/v1/compliance-records/{exchangeId}` reads both tables through `ComplianceRecordQueryHandler` and answers `ComplianceRecordResponse(exchangeId, recipientAddressScreenings, depositScreenings)`, each list oldest first. A path that is not a UUID is a `MethodArgumentTypeMismatchException`, answered 400 `CSW-CMP-0001`. The client method is `getComplianceRecord(UUID)`.

## Risks / Trade-offs

- [Didit's transaction response is documented by example only] → fail closed on anything but a completed transaction screening with a listed severity; the WireMock stubs pin the shape we read.
- [A pending Didit screening holds every such deposit] → operators release it; taking Didit's `transaction.status.updated` webhook is a later ticket.
- [Same reference, different payload is dropped silently] → logged at WARN with both references; exchange-service derives the reference from the Exchange ID and Stage, so a clash means a bug there.
- [Counter instead of the standard's gauge] → the alert rule fires on any increase; noted in `harness.md`.

## Migration Plan

Nothing is deployed. The Flyway migration `V2__20_create_deposit_screening_and_outbox.sql` adds the tables. The renamed policy keys need no migration.
