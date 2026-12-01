# Tasks

## 1. Build and schema

- [x] 1.1 Add `namastackVersion=2.0.0` to `gradle.properties` and `io.namastack:namastack-outbox-starter-jdbc` to compliance-service; verify `make fast` passes (version pins included)
- [x] 1.2 Add Flyway migration `V2__20_create_deposit_screening_and_outbox.sql` (deposit screening table with a unique reference, the three prefixed outbox tables) and the `namastack.outbox` configuration; verify the application context integration test starts with Flyway reporting no pending migration

## 2. Compliance policy per kind

- [x] 2.1 Rename the three-rule policy to `ScreeningPolicy`, make `CompliancePolicy` hold the Recipient Address and deposit rules, move the properties to `application.compliance-policy.recipient-address` and `.deposit` with their defaults, and update the Recipient Address service; verify by unit tests of the defaults and of configured deposit rules, and the existing Recipient Address tests

## 3. Contracts and client

- [x] 3.1 Add `DepositScreeningRequest`, `DepositScreeningDecision` and `ComplianceRecordResponse` to `compliance-service-api` with their validation; verify with a unit test of the request's constraints
- [x] 3.2 Add `getComplianceRecord(UUID)` to `compliance-service-client`; verify with the client's WireMock test

## 4. Domain

- [x] 4.1 Add `DepositTransaction`, `DepositScreening`, the `DepositScreeningRequestedEvent` and `DepositScreenedEvent` events, the `EventPublisher<T>` and `EventHandler<T>` ports, `RetryableException` and `DuplicateScreeningReferenceException`; verify with unit tests of the record's invariants
- [x] 4.2 Add `screenDeposit` to `ScreeningProvider`, the deposit methods to `ComplianceRecordRepository`, `DepositScreeningCommandHandler` (record and publish in one transaction) and `DepositScreeningRequestedEventHandler` (skip a known reference, screen outside the transaction, drop a duplicate-key loser); verify with unit tests, including PIT on the domain
- [x] 4.3 Add `ComplianceRecordQueryHandler` returning both kinds of screening for an Exchange; verify with a unit test

## 5. Persistence

- [x] 5.1 Add the deposit screening entity, JPA repository, mapper and the adapter methods, turning a duplicate reference into `DuplicateScreeningReferenceException`; verify with a mapper unit test and a repository integration test on MySQL, including the duplicate

## 6. Didit transaction screening

- [x] 6.1 Add the Didit transaction request and response DTOs and `screenDeposit` in `DiditScreeningAdapter`; verify with adapter unit tests for every mapping scenario and the request body, and a WireMock stub definition for the business tests

## 7. Messaging

- [x] 7.1 Add `EventRouting`, `NonRetryableMessageException`, `PayloadValidatingConsumer<T>`, the Kafka configuration (string serialisation, Jackson message converter, error handler with 3 attempts and the counting dead-letter recoverer, topics) and the deposit screening listener; verify with unit tests of the consumer's classification and an integration test that an unreadable and an invalid request reach the dead-letter topic once and are counted
- [x] 7.2 Add `OutboxEventPublisher` and `ComplianceOutboxHandler` with its fallback handler; verify with an integration test that a screened request publishes one result keyed by the Exchange ID, and a unit test of the handler's send failure
- [x] 7.3 Verify with integration tests that a duplicated request calls the vendor once and publishes once, that a retryable failure is retried and then dead-lettered or clears, and that a vendor refusal is dead-lettered with nothing recorded

## 8. Compliance record route

- [x] 8.1 Add `GET /internal/v1/compliance-records/{exchangeId}` with its mapper and the 400 for a non-UUID; verify with a controller integration test

## 9. Business tests and docs

- [x] 9.1 Add business tests that drive the service through Kafka (clean, flagged and unavailable deposits, a redelivery) and read the record through `compliance-service-client`; verify with `make check`
- [x] 9.2 Update `docs/agents/harness.md` (outbox added back, Spring Kafka instead of Spring Cloud Stream, the dead-letter counter) and `compliance-service` `application.yml` comments; verify `make check` exits 0

## Workflow follow-up

- Review, record learnings, archive the change, open the pull request (work-issue steps 4 to 8).
