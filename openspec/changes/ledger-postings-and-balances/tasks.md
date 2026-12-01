## 1. Scaffold

- [ ] 1.1 Copy compliance-service's build into `ledger-service/` (three modules, `gradle.properties` symlink, `lombok.config`, `publish-lib.gradle`), rename to `com.cryptoswap.ledger`, strip the screening code, and add `includeBuild 'ledger-service'`
- [ ] 1.2 Add `namastackVersion`, `jqwikVersion` and `ledgerServiceApiBaselineVersion` to the root `gradle.properties`; add the Spring Cloud Stream Kafka binder, Namastack and jqwik to the build
- [ ] 1.3 `ArchitectureTest` (verbatim, `BASE` only), `CryptoSwapArchitectureTest`, `TestPackageArchitectureTest`, the application class, security chain, error codes, `ApiErrors`, `GlobalExceptionHandler`, base `application.yml`, local and test profiles
- [ ] 1.4 Test fixtures: `TestcontainersConfiguration`, `FullContextIntegrationTest`, `RestControllerAbstractTest`; application start-up integration test (MySQL, Kafka, Flyway)
- [ ] 1.5 Route admission integration and business tests, and the management-port business test

## 2. Messaging spike

- [ ] 2.1 Flyway migration of the Namastack outbox tables with the `ledger_service_` prefix, copied from the jar's MySQL DDL
- [ ] 2.2 `EventRouting`, `EventPublisher`, `OutboxEventPublisher`, `LedgerOutboxHandler` (with fallback handler and `outbox.records.failed` counter)
- [ ] 2.3 `PayloadValidatingConsumer`, `NonRetryableMessageException`, `RetryableException`, the `postingRequested` binding with `max-attempts: 3` and its dead-letter topic, and `DeadLetterConsumer` with the `ledger.dead.letters` counter
- [ ] 2.4 Integration test: a result scheduled in a transaction reaches the result topic keyed by the Exchange ID; nothing is published when the transaction rolls back

## 3. Domain

- [ ] 3.1 `Asset` and `CryptoAmount` (add, subtract, negate, scale to the Asset), test-first
- [ ] 3.2 `Account` with normal side, `Side`, `Entry`, `PostingRequest` with its fingerprint, `RefusalReason`, `PostingRefusedException`
- [ ] 3.3 `Posting.createNew`: balance per Asset and decimal places, test-first
- [ ] 3.4 jqwik properties: accepted exactly when balanced per Asset; totals per Asset stay zero over accepted Postings
- [ ] 3.5 `PostingCommandHandler`: duplicate (same fingerprint) changes nothing, reused reference throws `ReferenceReusedException`, refusal recorded, result published in the same transaction
- [ ] 3.6 `PostingQueryHandler`: balance grid with zeros, normal-side sign, Asset scale; paged Postings of an Exchange

## 4. Persistence

- [ ] 4.1 Migration `V1__19_create_ledger.sql`: `posting`, `posting_entry`, `posting_refusal`, `account_balance_view`
- [ ] 4.2 Entities, JPA repositories, MapStruct mappers and the repository adapters; a duplicate reference on `saveAndFlush` becomes `DuplicateReferenceException` (retryable)
- [ ] 4.3 Repository adapter integration tests, including the view's sums

## 5. Contracts, consumer and queries

- [ ] 5.1 `ledger-service-api`: `PostingRequestedEvent`, `PostingEntry`, `PostingProcessedEvent`, `AccountBalanceResponse`, `PostingResponse`, `PostingPageResponse`, enums and `ApiError`, with validation and fixtures
- [ ] 5.2 `PostingRequestedConsumer` mapping the contract to `PostingRequest`, with unit tests
- [ ] 5.3 `InternalBalanceController` and `InternalPostingController`, with paging validation, and their MockMvc tests
- [ ] 5.4 `ledger-service-client`: `LedgerServiceClient`, Feign client, auto-configuration and `LedgerServiceException`, with WireMock unit tests

## 6. Business tests

- [ ] 6.1 `BusinessTest` base: random port, containers, client on that port, Kafka producer for requests and consumer for results
- [ ] 6.2 Balanced request posts and reports `POSTED`; balances read through the client compare with the expected values
- [ ] 6.3 Unbalanced request reports `REFUSED`, balances unchanged
- [ ] 6.4 Redelivered balanced and refused requests post and report once (idempotency)
- [ ] 6.5 Reused reference with different content, invalid payload and unreadable record reach the dead-letter topic and raise `ledger.dead.letters`
- [ ] 6.6 Postings of an Exchange through the client, paged

## 7. Harness and docs

- [ ] 7.1 `harness.md`: Layout row, departures (Spring Cloud Stream, Namastack, jqwik added back; no Stream test binder), Ledger property tests in "runs today"
- [ ] 7.2 `make check` passes at the root; confirm the domain rules, coverage and PIT gates ran on ledger-service
