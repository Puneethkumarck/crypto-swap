# Tasks

## 1. Build and test infrastructure

- [ ] 1.1 Add `temporalVersion` and `temporalImage` to `gradle.properties`. Add `temporal-sdk`, Namastack Outbox, `uuid-creator`, `custody-service-client` and `compliance-service-client` to exchange-service, plus `temporal-testing` and the custody and compliance `-api` test fixtures to its test fixtures. Pass `temporalImage` to the tests. Verify: `make fast` compiles, and `ExchangeWorkflowImplTest` runs on `TestWorkflowEnvironment`.
- [ ] 1.2 Add the Temporal dev server container to `TestcontainersConfiguration`, with its address registered as `application.temporal.target`. Add the custody-service and compliance-service URLs to the integration and business base classes. Verify: `ExchangeServiceApplicationIntegrationTest` starts the context.

## 2. Domain: the Exchange aggregate

- [ ] 2.1 Copy `StateMachine`, `StateProvider` and `StateChangedEvent` into `domain.statemachine`, and `EventPublisher` and `EventHandler` into `domain`, with a `StateMachineTest`. Verify: unit tests pass.
- [ ] 2.2 Write the value types, test-first: `Channel`, `IdempotencyKey` (version 4 UUID only), `ActionSecretHash`, `CreateExchange` (with its payload hash), `Stage` (with its Status), `Status` (with `isFinalState`) and `StageHistory`. Verify: unit tests, including the Stage-to-Status test over every Stage.
- [ ] 2.3 Write `Exchange`, test-first: `createNew` gives a random v4 public id, a time-ordered id, Stage `AWAITING_DEPOSIT`, the deadline from the deposit window and `ExchangeCreated`. Also write the state machine table, `ExchangeStateMachineException` and `ExchangeChangeResult`. Verify: `ExchangeTest`, including the transition test over every pair of Stages, and a fixtures class that walks `createNew`.
- [ ] 2.4 Write the ports `ExchangeRepository`, `CreationRequestRepository`, `AddressValidator`, `DepositAddressProvider` and `RecipientScreening`. Write the domain exceptions: invalid recipient and refund address, address refused, `IdempotencyException`, `ExchangeNotFoundException`, `DependencyUnavailableException` and `InvalidIdempotencyKeyException`. Verify: compile and `make fast`.
- [ ] 2.5 Write `ExchangeCommandHandler.create` (`@Transactional`: save and publish `ExchangeCreated`; on a concurrent duplicate, the Exchange on record) and `ExchangeQueryHandler`, test-first with BDDMockito. Verify: handler unit tests.
- [ ] 2.6 Write `ExchangeCreationService`, test-first. Order: bind the key, compare the hash, replay, Estimate, validate, screen, assign, create. Cover: replay calls nothing; a different payload is refused; each refusal stops before the assignment; a retry reuses the bound Exchange ID. Verify: unit tests and PIT on `domain..`.

## 3. Persistence

- [ ] 3.1 Write Flyway `V1__12_create_exchange_and_outbox.sql`: `exchange`, `exchange_stage_history`, `exchange_creation_request` with unique `(channel, idempotency_key)`, and the Namastack tables with the `exchange_` prefix. Add the `namastack` and JPA `ddl-auto: validate` configuration. Verify: the context starts on MySQL.
- [ ] 3.2 Write the entities, MapStruct mappers and the `ExchangeRepositoryAdapter` and `CreationRequestRepositoryAdapter`. `bind` commits on its own and returns the row on record for a key already bound; a duplicate public id or key is translated by constraint name. Verify: repository adapter integration tests (round trip, duplicate key, bind twice) and mapper unit tests.

## 4. Called services

- [ ] 4.1 Write `CustodyServiceAddressAdapter` (validation and assignment) and `ComplianceServiceScreeningAdapter`, with the Asset mapping and ADR-0019 translation. Configure the custody Feign timeouts. Verify: integration tests on WireMock with one `StubDefinition` per endpoint, covering valid, invalid, 503 with the vendor code, 5xx, a reset connection, 4xx, and each decision.

## 5. Outbox and Workflow

- [ ] 5.1 Write `OutboxEventPublisher` (`ExchangeCreated` → `ExchangeWorkflowStart`, keyed by the Exchange ID, `MANDATORY`) and `ExchangeOutboxHandler` with its fallback counter. Verify: unit tests.
- [ ] 5.2 Write `TemporalProperties`, `TemporalConfiguration` (stubs, client, worker factory, lifecycle) and `TemporalWorkflowStarter` (`REJECT_DUPLICATE`; already started counts as done). Verify: `TemporalWorkflowStarterTest` on the test environment (start, start again, start after completion).
- [ ] 5.3 Finish `ExchangeWorkflowImpl` against the spec. Verify: `ExchangeWorkflowImplTest` covers running before the deadline, done after it, a lagging start and a past deadline.
- [ ] 5.4 Write an integration test of the relay. Create through the command handler, then the Workflow runs on the Temporal container under the Exchange ID. A first start attempt that fails is retried. Verify: `ExchangeOutboxHandlerIntegrationTest`.

## 6. Guest API

- [ ] 6.1 In `exchange-service-api`, add `CreateExchangeRequest`, `ExchangeResponse`, `ExchangeStatus` and the routes, with fixtures in `GuestFixtures` and an invalid-request provider. Verify: request validation unit test.
- [ ] 6.2 Write the controller routes (`WebAsyncTask` with the creation budget; 201 new and 200 replay), the mapper (which hashes the action secret), the error codes 15 to 20 and the handlers in `GlobalExceptionHandler`, and `application.exchange.*` properties. Verify: `GuestExchangeControllerIntegrationTest` covers every error code, validation through the provider, no secret in any answer, and the not-found and not-a-UUID reads. Also `RouteAdmissionIntegrationTest` with the new routes and mapper unit tests.
- [ ] 6.3 Add `createExchange` and `exchange` to `exchange-service-client`, with `ServiceUnavailableException` for 503 `CSW-EXC-0020`. Verify: client unit tests on WireMock.
- [ ] 6.4 Regenerate `exchange-service/openapi/guest-api.json` and `website/src/api/generated/` (`npm run generate:api`). Verify: `OpenApiDriftIntegrationTest` and `generated-client-drift.test.ts` pass.

## 7. Business tests and docs

- [ ] 7.1 Write `ExchangeCreationBusinessTest` through `exchange-service-client`, with venue-service, custody-service and compliance-service as WireMock stubs and Temporal in a container. Cover: create then read (and the Workflow running under the Exchange ID); replay; a different payload; a non-UUID key; an invalid Recipient Address; refused screening; custody-service unavailable; a retry after a failed creation that gets the same Deposit Address; and creation answered within the budget when a dependency is slow. Verify: `make check`.
- [ ] 7.2 Update `docs/agents/harness.md`: the layout row, the build additions, the "runs today" table (Stage-to-Status, state machine and Exchange ID tests in `fast`; guest creation in `check`) and the Temporal prerequisite. Verify: the text read against the code.
- [ ] 7.3 Run `make check`. Verify: it exits 0 with JaCoCo, PIT and OpenAPI drift green.
