## 1. Scaffold

- [x] 1.1 Copy compliance-service's build into `ledger-service/` (three modules, `gradle.properties` symlink, `lombok.config`, `publish-lib.gradle`), rename to `com.cryptoswap.ledger`, strip the screening code, and add `includeBuild 'ledger-service'`
- [x] 1.2 Add `namastackVersion`, `jqwikVersion` and `ledgerServiceApiBaselineVersion` to the root `gradle.properties`; add the Spring Cloud Stream Kafka binder, Namastack and jqwik to the build
- [x] 1.3 `ArchitectureTest` (verbatim, `BASE` only), `CryptoSwapArchitectureTest`, `TestPackageArchitectureTest`, the application class, security chain, error codes, `ApiErrors`, `GlobalExceptionHandler`, base `application.yml`, local and test profiles
- [x] 1.4 Test fixtures: `TestcontainersConfiguration`, `FullContextIntegrationTest`, `RestControllerAbstractTest`; application start-up integration test (MySQL, Kafka, Flyway)
- [x] 1.5 Route admission integration and business tests, and the management-port business test

## 2. Messaging spike

- [x] 2.1 Flyway migration of the Namastack outbox tables with the `ledger_service_` prefix, copied from the jar's MySQL DDL
- [x] 2.2 `EventRouting`, `EventPublisher`, `OutboxEventPublisher`, `LedgerOutboxHandler` (with fallback handler and `outbox.records.failed` counter)
- [x] 2.3 `PayloadValidatingConsumer`, `NonRetryableMessageException`, `RetryableException`, the `postingRequested` binding with `max-attempts: 3` and its dead-letter topic, and `DeadLetterConsumer` with the `messaging.dlq.messages` (tag `queue`, as compliance-service names it) counter
- [x] 2.4 Integration test: a result scheduled in a transaction reaches the result topic keyed by the Exchange ID; nothing is published when the transaction rolls back

## 3. Domain

- [x] 3.1 `Asset` and `CryptoAmount` (add, subtract, negate, scale to the Asset), test-first
- [x] 3.2 `Account` with normal side, `Side`, `Entry`, `PostingRequest` with its fingerprint, `RefusalReason`
- [x] 3.3 `Posting.createNew`: balance per Asset and decimal places, test-first
- [x] 3.4 jqwik properties: accepted exactly when balanced per Asset; totals per Asset stay zero over accepted Postings
- [x] 3.5 `PostingCommandHandler`: duplicate (same fingerprint) changes nothing, reused reference throws `ReferenceReusedException`, refusal recorded, result published in the same transaction
- [x] 3.6 `PostingQueryHandler`: balance grid with zeros, normal-side sign, Asset scale; paged Postings of an Exchange

## 4. Persistence

- [x] 4.1 Migration `V1__19_create_ledger.sql`: `posting`, `posting_entry`, `posting_refusal`, `account_balance_view`
- [x] 4.2 Entities, JPA repositories, MapStruct mappers and the repository adapters; a duplicate reference on `saveAndFlush` becomes `DuplicateReferenceException` (retryable)
- [x] 4.3 Repository adapter integration tests, including the view's sums

## 5. Contracts, consumer and queries

- [x] 5.1 `ledger-service-api`: `PostingRequestedEvent`, `PostingEntry`, `PostingProcessedEvent`, `AccountBalanceResponse`, `PostingResponse`, `PostingPageResponse`, enums and `ApiError`, with validation and fixtures
- [x] 5.2 `PostingRequestedConsumer` mapping the contract to `PostingRequest`, with unit tests
- [x] 5.3 `InternalBalanceController` and `InternalPostingController`, with paging validation, and their MockMvc tests
- [x] 5.4 `ledger-service-client`: `LedgerServiceClient`, Feign client, auto-configuration and `LedgerServiceException`, with WireMock unit tests

## 6. Business tests

- [x] 6.1 `BusinessTest` base: random port, containers, client on that port, Kafka producer for requests and consumer for results
- [x] 6.2 Balanced request posts and reports `POSTED`; balances read through the client compare with the expected values
- [x] 6.3 Unbalanced request reports `REFUSED`, balances unchanged
- [x] 6.4 Redelivered balanced and refused requests post and report once (idempotency)
- [x] 6.5 Reused reference with different content, invalid payload and unreadable record reach the dead-letter topic and raise `messaging.dlq.messages`
- [x] 6.6 Postings of an Exchange through the client, paged

## 7. Harness and docs

- [x] 7.1 `harness.md`: Layout row, departures (Spring Cloud Stream, Namastack, jqwik added back; no Stream test binder), Ledger property tests in "runs today"
- [x] 7.2 `make check` passes at the root; confirm the domain rules, coverage and PIT gates ran on ledger-service
