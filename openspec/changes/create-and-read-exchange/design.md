# Design

## Context

exchange-service has the Estimator and the guest routes for Estimates (#8). It has no persistence of its own yet (an empty Flyway folder), no outbox and no Temporal. ADR-0024 settles how the Exchange Workflow is started (through the outbox) and how it is tested (time-skipping environment, dev server container). ADR-0010 makes the Deposit Address assignment the one synchronous state change. Address validation and Recipient Address screening are synchronous reads (#3). #80 decided that an unavailable crypto-swap service is a 503 with exchange-service's own code.

## Goals / Non-Goals

**Goals:**
- Creation is safe to retry. A retry never takes a second Deposit Address, never leaves a half-made Exchange, and never needs the server to return a secret.
- The Exchange aggregate, its Stage table and the Workflow start are in place for #18, #29 and the later lifecycle issues to extend.

**Non-Goals:**
- What the expiry timer does when it fires (#29), deposits (#18), and Status events on Kafka (#41 consumes them; no criterion of #12 asks for them).
- Per-IP limits, an empty Deposit Address pool and paused pairs (#46). A pool-empty answer from custody-service is a 4xx and therefore a sanitised 500 until #46.
- The website form (#13). Only the generated client is regenerated.
- Temporal Cloud credentials. The worker reads a target and a namespace; mTLS or an API key comes with deployment.

## Decisions

### Creation flow: a non-transactional service, then one transaction

`ExchangeCreationService` (domain, not transactional) runs these steps:

1. Bind the idempotency key. `CreationRequestRepository.bind(channel, key, payloadHash, candidateId)` inserts `(channel, key, payload_hash, exchange_id)` in a transaction of its own. When the key is already bound, it returns the row on record.
2. When the row's hash differs, throw `IdempotencyException` (422).
3. When an Exchange with the row's Exchange ID exists, return it as a replay (200).
4. Make the Estimate.
5. Validate the Recipient Address, then any Refund Address.
6. Screen the Recipient Address.
7. Assign the Deposit Address under the Exchange ID.
8. Call `ExchangeCommandHandler.create(...)` (`@Transactional`). It runs `Exchange.createNew`, saves the Exchange, and publishes `ExchangeCreated` through the outbox. A concurrent duplicate hits the unique key on the Exchange's public id and is answered with the Exchange already on record.

No transaction is open during an HTTP call (Architecture › Transaction boundaries).

Why a separate creation-request row: the Exchange ID must exist and be stable before custody-service is asked for an address, or a retry after a failed write would take a second address. It also cannot be an Exchange, or a refused creation would leave one behind. Alternatives considered:
- Deriving the Exchange ID from the key: it would not be a random UUID, which ADR-0012 requires.
- Saving the Exchange in a pre-Waiting Stage and deleting it on refusal: a crash leaves an Exchange in a Stage the Guest never sees.

The unique constraint `(channel, idempotency_key)` lives on the creation-request row and on the Exchange. The standard asks for it on the aggregate; the row settles races before the Exchange exists.

### Payload hash and action secret

- The action secret is hashed with SHA-256 at the controller boundary's mapper. The domain sees `ActionSecretHash`, never the secret. The secret is 43 to 128 base64url characters, at least 256 bits from the browser, so a plain SHA-256 is enough; no slow hash is needed.
- The payload hash is SHA-256 over a canonical, length-prefixed list of: send, receive, side, the amount's plain value with trailing zeros stripped, Recipient Address, Refund Address, email and the action secret hash. It is computed in the domain (`CreateExchange.payloadHash()`).
- Idempotency key: `IdempotencyKey.parse` accepts only a canonical UUID of version 4. Anything else is `InvalidIdempotencyKeyException` (400 `CSW-EXC-0001`).

### Exchange aggregate

`Exchange` is a record with `@Builder(toBuilder = true, access = PACKAGE)`, built through `createNew` (Architecture › Aggregates, learnings on aggregates). Its fields:
- `id` (time-ordered) and `publicId` (`UuidCreator.getRandomBased()`, ADR-0012)
- `version`, `channel`, `idempotencyKey`
- `pair`, `side`, `sendAmount`, `receiveAmount` (the Estimate)
- `recipientAddress`, `refundAddress?`, `email?`, `actionSecretHash`
- `depositAddress`, `depositDeadline`, `createdAt`
- `stageHistory` (`List<StageHistory>`)

The rest of the aggregate:
- `Stage` has one value now, `AWAITING_DEPOSIT`, and `Stage.status()` maps it to `Status.WAITING`. `Status` lists all eleven Statuses with `isFinalState`.
- The static `STATE_MACHINE` lists no transition yet. The transition test still runs over every pair of Stages, so a transition added later must be listed or the test fails.
- `ExchangeStateMachineException` is retryable.
- `createNew` returns `ExchangeChangeResult(exchange, ExchangeCreated)`. `ExchangeCreated(publicId, depositDeadline)` is the `StateChangedEvent` the outbox publisher turns into the Workflow start entry.
- The generic `StateMachine`, `StateProvider` and `StateChangedEvent` are copied from venue-service.

The stored current Stage sits in a column beside the history table, as venue-service does for its status. Instants are truncated to microseconds when made (learning: `TIMESTAMP(6)`).

### Ports and adapters

| Port (domain) | Adapter (infrastructure) | Notes |
| --- | --- | --- |
| `AddressValidator` | `CustodyServiceAddressAdapter` (also implements `DepositAddressProvider`) | Asset → `AssetCode` (USDT → `USDT_ERC20`). Returns `AddressCheck` (valid, or invalid with a reason). |
| `DepositAddressProvider` | the same adapter | `assign(exchangeId, asset)` → `PUT /internal/v1/exchanges/{id}/deposit-address` |
| `RecipientScreening` | `ComplianceServiceScreeningAdapter` | Returns a `ScreeningDecision`; anything but proceed refuses creation. |
| `ExchangeRepository`, `CreationRequestRepository` | `infrastructure.db.exchange` | JPA, MapStruct mappers |
| `EventPublisher<StateChangedEvent>` | `infrastructure.stream.OutboxEventPublisher` | `ExchangeCreated` → `outbox.schedule(new ExchangeWorkflowStart(id, deadline), id)` |

Error translation in the adapters (ADR-0019, #80):
- custody-service's `CustodyServiceUnavailableException`, a `RetryableException` or a 5xx `FeignException` becomes `DependencyUnavailableException` (503 `CSW-EXC-0020`).
- Any other `FeignException` becomes an `InternalException` (sanitised 500).
- For compliance-service, a `ComplianceServiceException` with status 0 or ≥ 500 becomes `DependencyUnavailableException`, and any other becomes an `InternalException`.

The custody client's Feign timeouts are set by exchange-service: 2 s connect and 5 s read (`spring.cloud.openfeign.client.config.custody-service`). The compliance client ships the same.

### HOLD at creation

compliance-service's policy is configurable and can answer hold for a Recipient Address. No Status comes before Waiting, so creation treats hold like refuse (`CSW-EXC-0017`). #3 assumes creation is refused for a flagged address.

### Creation budget

One creation chains these calls:
- a venue-service quote: 2 s connect + 13 s read
- up to two address validations
- one screening
- one assignment, each 2 + 5 s

That can exceed `exchange-service-client`'s 17 s read timeout (learnings: a budget below the client's read timeout). The controller returns a `WebAsyncTask` with `application.exchange.creation-timeout` (15 s), as venue-service's quote does. Past the budget it answers 503 `CSW-EXC-0020`. The work in flight may still finish and create the Exchange. That is safe, because a retry with the same key returns it.

### Workflow and outbox placement (layers)

- Temporal types stay out of the domain. They live in `infrastructure.workflow`:
  - `ExchangeWorkflow`, `ExchangeWorkflowImpl` and `ExchangeWorkflowStart`
  - `TemporalWorkflowStarter`, which starts with `WorkflowIdReusePolicy.REJECT_DUPLICATE` and catches `WorkflowExecutionAlreadyStarted` as done
  - `TemporalConfiguration`, which builds the service stubs, the client, the worker factory and a `SmartLifecycle` that starts the worker. It reads `application.temporal.*` from an `application.config` properties record.
- `infrastructure.stream.ExchangeOutboxHandler` is the one `@OutboxHandler`. It routes `ExchangeWorkflowStart` to the starter and throws on failure, so Namastack retries with backoff, doubling up to a minute. `max-retries` is `Integer.MAX_VALUE`, the largest Namastack takes, so a start is never given up (ADR-0024). Its fallback logs and counts `outbox.records.failed`, as venue-service does, and runs only if a configuration lowers that cap. No Kafka route exists yet, so it needs no `EventRouting` and no Spring Cloud Stream.
- The Workflow computes `Duration.between(Workflow.currentTimeMillis(), depositDeadline)` and sleeps when the result is positive.

### Errors and codes

| Code | Status | Cause |
| --- | --- | --- |
| `CSW-EXC-0015` | 400 | Recipient Address invalid for the receive Asset |
| `CSW-EXC-0016` | 400 | Refund Address invalid for the send Asset |
| `CSW-EXC-0017` | 400 | Recipient Address refused by screening (hold or refuse) |
| `CSW-EXC-0018` | 422 | Idempotency key reused with a different payload |
| `CSW-EXC-0019` | 404 | No Exchange with that Exchange ID |
| `CSW-EXC-0020` | 503 | custody-service or compliance-service unavailable, or the creation budget passed |

Bean-validation failures on the body, and a missing or non-v4 `Idempotency-Key`, answer 400 `CSW-EXC-0001`. Codes 15 to 20 follow the retired 14. #80 reuses 12 and adds none.

### API

- `CreateExchangeRequest` has: send, receive, side, amount, recipientAddress, refundAddress?, email?, actionSecret. It is validated with `@NotNull`, `@NotBlank`, `@Size(max = 128)`, `@Email`, `@Size(max = 254)` and `@Pattern("[A-Za-z0-9_-]{43,128}")`.
- `ExchangeResponse` has: exchangeId, status, send, receive, side, sendAmount, receiveAmount, depositAddress, depositDeadline. It is used for create, replay and read.
- `ExchangeStatus` is an enum in `-api`.
- New: `GuestRoutes.EXCHANGES` and `GuestRoutes.EXCHANGE`, and `ExchangeServiceClient.createExchange(String idempotencyKey, CreateExchangeRequest)` and `exchange(UUID)`.
- `ServiceUnavailableException` (code `CSW-EXC-0020`) joins `VenueUnavailableException` as a retryable client exception.

### Tests (tiers)

- **Unit** (fast):
  - `Exchange`, the Stage-to-Status and transition tests, `IdempotencyKey`, `CreateExchange` hash
  - `ExchangeCreationService`, `ExchangeCommandHandler` and `ExchangeQueryHandler`
  - the mappers
  - `ExchangeWorkflowImplTest` on `TestWorkflowEnvironment`, with time skipping
  - `TemporalWorkflowStarterTest` (already started counts as done)
  - `ExchangeOutboxHandlerTest` and `OutboxEventPublisherTest`
- **Integration**:
  - the repository adapters on MySQL
  - the custody and compliance adapters on WireMock
  - the controller (validation, errors, routes)
  - the outbox relay starting a Workflow on the Temporal container, including a retry after a failed first attempt
  - `RouteAdmissionIntegrationTest` and OpenAPI drift
- **Business**, against the service on a random port with the Temporal dev server container and WireMock stubs:
  - create, then read
  - replay
  - same key with a different payload
  - non-UUID key
  - invalid address
  - refused screening
  - custody-service unavailable
  - retry after an assignment whose creation failed
  - the Workflow running under the Exchange ID
- The Temporal container is `GenericContainer(temporalImage)` running `server start-dev --ip 0.0.0.0` on 7233, declared in `TestcontainersConfiguration`. A `DynamicPropertyRegistrar` feeds it to `application.temporal.target`, so every context reaches it with no fixed port (ADR-0016).

## Risks / Trade-offs

- [A Guest who never retries after a failure following the assignment leaves an address held by an Exchange ID with no Exchange.] → The criterion asks only that a retry gets the same address; the address returns to the pool through custody-service's release path (#33) or an operator. Noted, not solved here.
- [Work in flight past the creation budget creates the Exchange after the Guest saw a 503.] → It is idempotent: the Guest's retry with the same key returns it.
- [Temporal SDK pulls Jackson 2 and gRPC beside Boot's Jackson 3.] → They do not clash; the build resolves `jackson-databind` 2.21 for Temporal's data converter alone. The workflow test proves the start payload round-trips.
- [The Temporal container adds start-up time to every distinct test context.] → Contexts are cached; only business tests dirty theirs.
- [The state machine lists no transition, which looks empty.] → The transition test is exhaustive over Stage pairs, so #18 and #29 extend the table and the test together.

## Migration Plan

Flyway `V1__12_create_exchange_and_outbox.sql` creates:
- `exchange` and `exchange_stage_history`
- `exchange_creation_request`
- `exchange_outbox_record`, `exchange_outbox_instance` and `exchange_outbox_partition`

No data exists to migrate. A deployment needs `TEMPORAL_TARGET` and `TEMPORAL_NAMESPACE`, `CUSTODY_SERVICE_URL` and `COMPLIANCE_SERVICE_URL`.
