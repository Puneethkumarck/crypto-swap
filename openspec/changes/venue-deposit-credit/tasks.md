## 1. Messaging and persistence plumbing

- [x] 1.1 Add `namastackVersion=2.0.0` and `shedlockVersion=7.12.0` to `gradle.properties`; add Spring Cloud Stream with the Kafka binder, Namastack's JDBC starter, ShedLock (spring, jdbc-template provider) to venue-service, and the Kafka Testcontainers module to its test fixtures
- [x] 1.2 Add the Kafka container to `TestcontainersConfiguration`, and `spring.kafka`, `spring.cloud.stream`, `namastack.outbox` and `application.resource-name-prefix` settings to `application.yml` and the test profiles
- [x] 1.3 Write Flyway migration `V1__23_create_deposit_watch_and_outbox.sql`: `deposit_watch` with its unique reference, the three `venue_outbox_*` tables from Namastack's MySQL DDL, and `shedlock`
- [x] 1.4 Add the shared building blocks: `EventRouting` (application.config), `EventPublisher<T>`, `EventHandler<T>`, `RetryableException`, `IdempotencyException` (domain), `PayloadValidatingConsumer<T>` and `NonRetryableMessageException` (application.stream), `SchedulingConfig` with `@EnableScheduling` and `@EnableSchedulerLock`, a `Clock` bean; unit tests for `PayloadValidatingConsumer` and `EventRouting`
- [x] 1.5 Add `OutboxEventPublisher` and `VenueOutboxHandler` (with its fallback handler and `outbox.records.failed` counter) in `infrastructure.stream`, and the dead-letter metric `messaging.dlq.messages` (a gauge here, a counter since 4.9); integration test that the context starts against MySQL and Kafka and the migration ran

## 2. Contracts

- [x] 2.1 Add `VenueTopics`, `WatchDepositCommand` (validated) and `DepositCreditedEvent` to `venue-service-api`, plus `FundingAddressResponse` and the `FUNDING_ADDRESSES` route; fixtures in its test fixtures; unit test of the command's validation

## 3. Funding address

- [x] 3.1 Domain: `FundingAddress` value, `FundingAddressProvider` port, `FundingAddressService`; unit tests
- [x] 3.2 Binance adapter: deposit-address call (signed, coin and network), refusing a tag, an empty address or another coin as unusable; deposit-address stub definition; adapter integration tests (each Asset, tag, empty, 5xx retries, 401)
- [x] 3.3 `InternalFundingAddressController` with its `WebAsyncTask` budget (`application.funding-address.timeout`), mapper; pin the route in `InternalRoutesIntegrationTest`; controller integration tests (each Asset, unknown Asset, 503, 500); the budget in a business test
- [x] 3.4 `venue-service-client`: `fundingAddress(Asset)` with its Feign method and answer checks; client unit tests (success, no `Authorization`, 503, incomplete answer)

## 4. Deposit watch

- [x] 4.1 Domain: `DepositWatch` aggregate (open, credit, count a failed check, fail) with `DepositCredited` domain event, `DepositWatchRepository` port, `VenueDeposits` port with `DepositStatus` (pending or credited with amount); unit tests of every transition and guard
- [x] 4.2 `DepositWatchCommandHandler`: `watch(command)` with the idempotent lookup and the reference conflict; `credit(...)`, `recordFailedCheck(...)` saving and publishing in one transaction; unit tests
- [x] 4.3 `DepositCreditService.check(watchId)`: asks the Venue outside a transaction, ignores Venue-wide failures, counts watch-specific ones; unit tests
- [x] 4.4 Persistence: `DepositWatchEntity`, JPA repository, adapter translating the reference constraint into a retryable exception, entity mapper; integration test
- [x] 4.5 Binance adapter: deposit-history call with the window and the matching rule (case-insensitive hash, coin, network, statuses 1 and 6, summed amount); scriptable deposit-history stub definition (WireMock scenario); adapter integration tests
- [x] 4.6 `WatchDepositConsumer` (`watchDeposit` bean) extending `PayloadValidatingConsumer`, binding with 3 attempts and the dead-letter topic; `DepositCreditPollJob` with ShedLock
- [x] 4.7 Business tests through Kafka: new request then credit with the record keyed by the Exchange ID; late credit scripted over several polls; redelivery while watching and after the credit; reference reused for another deposit and an invalid command on the dead-letter topic with `messaging.dlq.messages` reporting it; an integration test that an outbox rollback leaves the watch open
- [x] 4.8 Make `DepositWatch` the standard aggregate (ADR-0020, ADR-0021): `domain.statemachine` (`StateMachine`, `StateProvider`, `StateChangedEvent`) with unit tests; public ID, `DepositWatchChangeResult`, `DepositWatchStateMachineException`, `StatusHistory` with `UserDetails.SYSTEM_USER`, `Status.external()`; the ADR-0011 test of the transitions and the status map; `deposit_watch_status_history` and `public_id` in V1; `EventPublisher<StateChangedEvent>`; `depositWatchId` in `DepositCreditedEvent`
- [x] 4.9 Count dead letters with a `DeadLetterConsumer` on `messaging.dlq.messages` as ledger-service does (`harness.md`), replacing the `DlqMetrics` gauge; unit test and the business test's scrape
- [x] 4.10 Count a Venue answer about one deposit that cannot be used (a credited entry with no amount) against its watch, and page on from the last watch the Venue answered about, so neither stops the poll at one watch; require a 64-digit hexadecimal hash in `WatchDepositCommand`, since Binance refuses a malformed `txId`

## 5. Docs and gates

- [x] 5.1 Update `docs/agents/harness.md` (deferred list, venue-service row) and the stale comment in `TestcontainersConfiguration`
- [x] 5.2 `make check` passes, with the domain rules, JaCoCo and PIT applying to the new domain code
