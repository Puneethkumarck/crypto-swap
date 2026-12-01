# Tasks

## 1. Build and infrastructure

- [ ] 1.1 Add `namastackVersion=2.0.0` to the root `gradle.properties`; add Namastack's JDBC starter, Spring Cloud Stream with the Kafka binder, and Testcontainers Kafka to custody-service; verify `make fast` passes (version pins included)
- [ ] 1.2 Add a V2 Flyway migration with the `deposit` table and the three `custody_outbox_*` tables, the `namastack.outbox` and Kafka settings, the resource name prefix, the BitGo webhook secret and transfer coins in `application.yml` and both test profiles, and Kafka in `TestcontainersConfiguration`; verify `CustodyServiceApplicationIntegrationTest` starts with no pending migration

## 2. Contract and outbox

- [ ] 2.1 Add `DepositNotification` to `custody-service-api` (no credential words), test its JSON shape, and verify `ContractsHoldNoCredentialTest` still passes
- [ ] 2.2 Add `EventRouting`, the `EventPublisher<T>` port, `OutboxEventPublisher` (MANDATORY) and `CustodyOutboxHandler` with its fallback handler; unit-test the handler's send, failed send and fallback counter, and an integration test that a scheduled notification reaches the Kafka topic with its key

## 3. Domain

- [ ] 3.1 Add the domain records (`TransferNotice`, `IncomingTransfer`, `Credit`, `Deposit`, `DepositNotified`), `WebhookSignatureException`, and the two Wallet methods; unit-test `Deposit`'s first sight and confirmation rules
- [ ] 3.2 Add `DepositRepository` and its JPA adapter (unique transfer ID and address), and `DepositAddressRepository.findByAddress`; integration-test the adapter including a mixed-case Ethereum address
- [ ] 3.3 Add `DepositCommandHandler.record` (pool lock, insert or raise confirmations, publish) and `DepositNotificationService.receive` (read notice, fetch outside a transaction, record); unit-test first sight, rise, no rise, two credits, no Exchange, Exchange fixed at first sight, ignored notices and non-live transfers

## 4. BitGo adapter

- [ ] 4.1 Implement the signature check, notice parsing and Asset resolution in the BitGo adapter; integration-test good, bad and missing signatures, other types, unknown wallet or coin, and a malformed transfer ID
- [ ] 4.2 Implement `fetchTransfer` against BitGo Express's get-transfer route with stubs; integration-test credits to our wallet only, token transfers as their Asset, an unsupported coin, and unavailable, refusing and broken answers (ADR-0019)

## 5. Route and security

- [ ] 5.1 Add the webhook controller `POST /webhooks/bitgo/transfers`, error code `CSW-CUS-0007` with 401 in `GlobalExceptionHandler`, and `/webhooks/bitgo/**` in `SecurityConfig.PUBLIC_ROUTES`; update the route pin tests and verify `/webhooks/other/**` is refused with 403

## 6. Business tests and docs

- [ ] 6.1 Business tests drive the signed webhook with BitGo as a WireMock stub and read the Kafka topic: first sight, confirmations rise, replay, concurrent deliveries, bad signature, body that disagrees with the vendor, address no Exchange holds, BitGo unavailable
- [ ] 6.2 Update `docs/agents/harness.md` (custody-service layout row, what custody-service added back, webhook check now running) and verify `make check` passes

## Workflow follow-up

- Review with fresh agents, record learnings, archive the change, open the pull request and hand it off for a human (custody-service).
