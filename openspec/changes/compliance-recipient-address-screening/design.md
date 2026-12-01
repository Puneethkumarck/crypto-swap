# Design

## Context

compliance-service is the second backend service. exchange-service is still an empty skeleton (#4), so this is the first service with domain code, and the first with a WireMock stub, a JPA adapter and an internal HTTP route. ADR-0008 puts screening, the Compliance policy and the compliance record in compliance-service. ADR-0010 sets MySQL, the standards' layers and the `com.cryptoswap.compliance` group. ADR-0013 sets `CryptoAmount` and `Asset`. ADR-0015 drops OAuth2. ADR-0016 sets random test ports. ADR-0017 puts service-to-service routes under `/internal/v1/**` and admits them by the private network, with no credential. ADR-0018 moves the actuator to its own management port. ADR-0019 maps a vendor failure the service answers to 503 or 500.

The parent spec (#3) lists the four v1 Assets (BTC, ETH, USDT and USDC on Ethereum) and names Didit as the screening vendor. It assumes a flagged Recipient Address refuses creation.

## Goals / Non-Goals

**Goals:**
- Scaffold compliance-service by copying exchange-service, as `harness.md` says ("A new service").
- Build the domain: `Asset` and `CryptoAmount`, the `ScreeningProvider` port (Screening interface), `CompliancePolicy`, and the compliance record port. Add a service that screens a Recipient Address.
- Add the Didit adapter, the JPA adapter with a Flyway migration, and the controller with its `-api` contract and `-client` client.
- Admit only named routes in Spring Security (ADR-0017): the internal route without a credential, everything else refused on the application port; the actuator answers only on the management port (ADR-0018).

**Non-Goals:**
- Deposit screening requests over Kafka (#20), review decisions and KYC references (#37), and reads of the record for the Ops Console.
- Calling this from exchange-service (#12).
- Operator routes and how operators are admitted (#35).
- An outbox. Nothing is published yet.

## Decisions

### Layout

| Package (`com.cryptoswap.compliance.`) | Holds |
| --- | --- |
| `api.model` (in `-api`) | `RecipientAddressScreeningRequest(UUID exchangeId, Asset asset, String address)` (with a Lombok builder, and the class-level `@RecipientAddressFormat` with its validator), `ScreeningDecisionResponse(UUID exchangeId, Decision decision)`, the contract enums `Asset` and `Decision`, and `ApiError`. Its test fixtures publish `RecipientAddressScreeningFixtures` and `InvalidRecipientAddressScreeningRequestProvider` |
| `client` (in `-client`) | The standard's client module: `ComplianceServiceClient` (interface), `DefaultComplianceServiceClient`, `ComplianceServiceFeignClient` (Spring MVC annotations), `ComplianceServiceClientAutoConfiguration` (registered in `AutoConfiguration.imports`, `@ConditionalOnMissingBean`, reads only `application.clients.compliance.url`, documented in `spring-configuration-metadata.json`; the timeouts are the standard's 2000 ms connect and 5000 ms read). No credential and no OAuth2 interceptor (ADR-0015, ADR-0017). Every failure is a `ComplianceServiceException` carrying the HTTP status and, as an `Optional`, the `ApiError` |
| `domain.common.model` | `Asset` (enum: coin, network, decimals), `CryptoAmount` |
| `domain.exceptions` | `InternalException` (abstract, always a sanitised 500), `ScreeningProviderClientException` (the vendor refused a request built from our configuration; private constructor, built by `refused(status, cause)`) |
| `domain.screening` | `ScreeningProvider` (port), `ComplianceRecordRepository` (port: save, the first clear or flagged entry for an Exchange ID, Asset and address, and every entry of an Exchange ID), `AddressScreeningQueryHandler` (`@Transactional(readOnly = true)`: the first settled entry), `AddressScreeningCommandHandler` (`@Transactional`: the policy's decision, a new entry at the `Clock`'s time, saved), `RecipientAddressScreeningService` (not transactional: query handler, vendor, command handler) |
| `domain.screening.model.core` | `ScreeningResult` (CLEAR, FLAGGED, UNAVAILABLE), `Decision` (PROCEED, HOLD, REFUSE), `CompliancePolicy` (record: one Decision per result), `AddressScreening` (a record entry: the standard's aggregate record with `@Builder(toBuilder = true, access = PACKAGE)`, made only by `createNew`, with a time-based `id` and `publicId` from `uuid-creator`; append-only, so no state machine, status history or `ChangeResult`) |
| `application.controller.screening` | `InternalScreeningController`; its MapStruct mapper in `mapper` |
| `application.controller` | `GlobalExceptionHandler`, `ErrorCodes`, `ApiErrors` (builds each `ApiError` with its `documentLink`) |
| `application.security` | `NotAdmittedEntryPoint`: writes the 401 `ApiError` for a refused request |
| `application.config` | `CompliancePolicyProperties`, `DiditProperties`, `ApiProperties`, `ComplianceConfiguration` (the `Clock` and the `CompliancePolicy` beans), `FeignConfiguration` (`@EnableFeignClients`), `SecurityConfiguration` (the route lists, the management-port matcher and the `SecurityFilterChain`) |
| `infrastructure.client.didit` | `DiditFeignClient`, `DiditScreeningAdapter implements ScreeningProvider` (its only caller), Didit request and response records |
| `infrastructure.db.screening` | `AddressScreeningEntity`, its Spring Data repository, `ComplianceRecordRepositoryAdapter`; `AddressScreeningEntityMapper` in `mapper` |

The contract keeps its own `Asset` and `Decision` enums, because `api.model` may not depend on the domain. The controller's mapper converts them by name.

### Route and errors

`POST /internal/v1/screenings/recipient-address` answers 200 with `{exchangeId, decision}`. Error codes follow `CSW-CMP-NNNN`:

| Code | HTTP | When |
| --- | --- | --- |
| `CSW-CMP-0001` | 400 | The request body breaks the contract: a missing or invalid field, an address not shaped as an address on its Asset's network, an unreadable body or an unknown Asset |
| `CSW-CMP-0002` | 401 | A path outside the admitted lists |
| `CSW-CMP-0003` | 404 | No route matches under the admitted paths |
| `CSW-CMP-0004` | 405 | Wrong method on a route |
| `CSW-CMP-0005` | 415 | Wrong media type on a route |
| `CSW-CMP-0006` | other 4xx | Any other request Spring MVC refuses, with Spring's own status |
| `CSW-CMP-0007` | 500 | The screening vendor refused a request built from our configuration (ADR-0019); the message is the reason phrase, "Internal Server Error" |
| `CSW-CMP-0500` | 500 | Anything unexpected; the message is the reason phrase, "Internal Server Error" |

`ErrorCodes` builds each code with a helper that zero-pads to four digits and refuses anything above 9999. Every `ApiError` carries `details.documentLink` = `${application.api.error-docs-url}/{code}` (`API_ERROR_DOCS_URL`); a validation failure also carries the field messages in `details.errors`. Client errors are logged at INFO with the exception, server errors at ERROR.

ADR-0019 splits vendor failures in two. Screening has its own unavailable outcome, so an unavailable vendor (a timeout, no connection, 5xx, 429, 418, or an answer the adapter cannot use) is not an error: the Screening interface returns unavailable, and the Compliance policy records it and answers 200 with a decision (refuse by default, failing closed). No 503 code and no retryable client exception exist here. A vendor 4xx caused by our own configuration (401, 403 and any other 4xx but 429 and 418) is not a screening result: the adapter logs Didit's status and body at ERROR and throws `ScreeningProviderClientException`, an `InternalException` in `domain.exceptions`. The service records nothing, and `GlobalExceptionHandler` answers a sanitised 500 with `CSW-CMP-0007`, so a bad credential is never recorded as a decision. A caller gets a `ComplianceServiceException` with status 500 and that code, and does not retry it.

### Repeated calls

Creation in exchange-service retries with the same Exchange ID. The service first looks up the first clear or flagged screening recorded for (Exchange ID, Asset, address), skipping unavailable entries whenever they were recorded. When there is one, it returns the decision recorded then and makes no vendor call. Otherwise it screens and appends a new entry. The recorded decision is returned, not a fresh policy decision, so a policy change does not change an answer already given for that Exchange.

The record is append-only, with one row per screening. Concurrent first calls may both screen, and both rows are kept. Reading the first settled row, not the latest row, means a late unavailable row (a call whose vendor timed out) cannot hide a settled one, and once a settled row exists every later call returns the same decision. No unique key is needed: unavailable rows repeat by design, and the lookup decides which settled answer stands.

The address is stored with a binary NO PAD collation (`utf8mb4_0900_bin`), so it compares byte for byte, trailing spaces included (`utf8mb4_bin` pads with spaces when it compares): Bitcoin's Base58 addresses are case-sensitive, and two addresses that differ only in letter case are two screenings.

### Address format

`@RecipientAddressFormat` on the request checks that the address has the shape of an address on its Asset's network before any vendor call, so a Guest's typo is a 400 (ADR-0019: the caller's own mistake is caught first). BTC takes Base58 P2PKH or P2SH (`1` or `3`, 26 to 35 characters) or bech32 / bech32m in one case (`bc1` or `BC1`, 42 to 62 characters); ETH, USDT and USDC take `0x` and 40 hex digits in any case (EIP-55). It checks the shape only, not the checksum. The shape bounds the length, so the `@Size` it replaces is gone. A missing Asset or a blank address passes it, so each mistake is reported once, on `address`.

### Compliance policy

`application.compliance-policy.on-clear|on-flagged|on-unavailable` (`COMPLIANCE_POLICY_ON_CLEAR`, `_ON_FLAGGED`, `_ON_UNAVAILABLE`), bound to `CompliancePolicyProperties` with defaults PROCEED, REFUSE and REFUSE, and turned into the domain `CompliancePolicy` bean. Unavailable fails closed. The issue names no default for it, and refusing creation loses nothing: the Guest has not deposited yet.

### Didit adapter

Didit's docs ([wallet screening](https://docs.didit.me/management-api/transactions/screen-wallet.md), read 2026-11-30) give:
- Request: `POST {base-url}/v3/wallet-screening/` with header `x-api-key` and body `{"wallet_address": "...", "blockchain": "BTC" | "ETH"}`. USDT and USDC (ERC-20) are screened as `ETH` addresses, since Didit lists USDT and USDC only as legacy Ethereum aliases.
- Response fields used: `status` (`SCREENED`, `PENDING`, `ERROR`), `sanctions_hit` (boolean), `severity` (`UNKNOWN`, `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`). Every other field is ignored, including `raw_response`.
- Mapping (ADR-0019): anything other than `SCREENED`, a 5xx, a 429 or 418, a timeout, no connection or an unreadable body gives UNAVAILABLE. Any other 4xx is a request built from our configuration (the API key, the URL, the request shape) and throws `ScreeningProviderClientException`, so no result is recorded. A 400 or 422 for an address Didit rejects is treated the same way: Didit's docs do not tell a bad address from a bad request, and our own validation runs first. A `SCREENED` answer must carry `sanctions_hit` and a `severity` Didit lists; one that does not breaks Didit's contract and gives UNAVAILABLE, so the policy fails closed on it (Architecture Standards: check response invariants in the adapter). `SCREENED` with `sanctions_hit` true, or with severity in `application.clients.didit.flagged-severities` (`DIDIT_FLAGGED_SEVERITIES`, default HIGH and CRITICAL), gives FLAGGED. The adapter refuses to start when that list is empty or names a severity Didit does not list (such as `high` or `CRITCAL`), since such a list would let every severity through as clear. Any other `SCREENED` answer gives CLEAR.
- `DiditFeignClient`, a `@FeignClient` at `application.clients.didit.url` (`DIDIT_BASE_URL`), with timeouts of 1000 ms connect and 3000 ms read, so that together they stay under the 5000 ms read timeout of `compliance-service-client` and a slow Didit gives the caller the policy's decision, not a client timeout (a business test with the base timeouts pins this) and the `x-api-key` header from `DIDIT_API_KEY` (ADR-0015), both under `spring.cloud.openfeign.client.config.didit`. Every failure is logged at ERROR. A refused request logs Didit's status and body, never the request or its `x-api-key` header; the JDK HTTP client behind Feign gives no body for a 401 to a POST, so a 401 logs its status only.
- The call is made once and not retried. The Architecture Standard retries reads only, and a write only when the downstream takes an idempotency key; a wallet screening is a POST to Didit, and its API takes none. A creation that exchange-service retries screens again after an unavailable result, which is the retry.
- The adapter keeps the vendor's name. The Screening interface (`ScreeningProvider`) is the role; this adapter speaks Didit's API and nothing else, and the issue names it as the first of several adapters.

Turning a severity into flagged is the adapter mapping the vendor's vocabulary onto the interface's three values. What flagged means for an Exchange stays with the policy.

### Compliance record table

Flyway `V1__11_create_address_screening.sql`: `address_screening(id CHAR(36) PK, public_id CHAR(36) UNIQUE, exchange_id CHAR(36) NOT NULL, asset VARCHAR(16), address VARCHAR(128) COLLATE utf8mb4_0900_bin, result VARCHAR(16), decision VARCHAR(16), screened_at DATETIME(6))`, with an index on `(exchange_id, asset, address, screened_at)`. The UUID columns map with `@JdbcTypeCode(VARCHAR)`. Hibernate validates the schema at start-up (`ddl-auto: validate`). `id` and `public_id` are time-based, made in the domain by `uuid-creator` when a screening is recorded; nothing exposes `public_id` yet, and it is what a later read of the record (#37) returns. `exchange_id` is the caller's Exchange ID. `screened_at` comes from the injected `Clock`.

### Admitted routes (ADR-0017, ADR-0018)

The actuator listens on `management.server.port` (`${MANAGEMENT_PORT:8081}` in `application.yml`, `0` in both test profiles, ADR-0016) and not on `server.port`. It exposes `health`, `info` and `prometheus`, with the liveness and readiness health groups enabled (`management.endpoint.health.probes.enabled`).

`SecurityConfiguration` holds two lists and one `SecurityFilterChain`, which Spring Boot applies to both ports:

| List | Paths | Why |
| --- | --- | --- |
| `PUBLIC_ROUTES` | none | compliance-service serves no route of ADR-0012 |
| `INTERNAL_ROUTES` | `/internal/v1/**` | ADR-0017 |

The chain admits the actuator's endpoints (`EndpointRequest.toAnyEndpoint()`) only for a request whose local port is the management port, read per request from the `local.management.port` the server publishes (so a random test port works). Each list is `permitAll()`; `anyRequest()` is `denyAll()`, so on the application port `/actuator/**` is refused like any other unlisted path. The lists are not scoped by port: on the management port `/internal/v1/**` passes the chain but nothing there serves it (404), and every other unlisted path is refused. CSRF is off (no browser and no cookie reaches the service), sessions are stateless, and form login, basic auth and logout are off. A refused request reaches `NotAdmittedEntryPoint`, which writes 401 with `CSW-CMP-0002` directly, so no `/error` dispatch (itself refused) is involved. The generated in-memory user is not created.

A unit test pins the two lists. An integration test shows the internal route answers without any credential, and that paths outside the lists are refused: the old `/v1/screenings/recipient-address`, `/internal`, `/internalx/v1/...`, `/internal/v10/...`, and on the application port `/actuator/health`, `/actuator/health/liveness`, `/actuator/env` and `/actuator/prometheus`. `ServiceHealthBusinessTest`, over real HTTP, shows the liveness and readiness probes, health, info and the Prometheus scrape answer on the management port (`@LocalManagementPort`) and are refused on the application port.

### Tests

- Unit (in `make fast`): `Asset`, `CryptoAmount`, `AddressScreening`, `CompliancePolicy`, `RecipientAddressScreeningService` (BDDMockito; a refused request propagates and records nothing), both mappers, `ErrorCodes`, `CompliancePolicyProperties` bound from configuration, request validation (in `-api`, through the shared invalid-request provider), the pinned route lists, and the auto-configured client against WireMock (in `-client`): no `Authorization` header, a base URL with a path prefix, the `ApiError` of a refused call, a 500 with its `ApiError`, an unreadable 200, an unreachable service, and a client the service defines itself. PIT runs on `domain..`.
- Fixtures: `RecipientAddressScreeningFixtures` and `InvalidRecipientAddressScreeningRequestProvider` in the `-api` test fixtures; `AddressScreeningFixtures`, `RestControllerAbstractTest` (with `MvcResponseReader` and `assertApiError`), `StubDefinition` and `DiditStubs` with one `WalletScreeningStubDefinition` in the service's. The stubs are built on the shared WireMock server rather than `WireMockRuntimeInfo` (ADR-0016).
- Integration: the Didit adapter against WireMock (5xx, 429 and 418 give unavailable; 400, 401, 403, 404, 409 and 422 throw; the refusal is logged at ERROR with Didit's body and without the API key) (one per-JVM `WireMockServer` holder on a dynamic port, in `testFixtures`), the JPA adapter on MySQL (the first settled entry wins over a late unavailable one; addresses differing only in case are different), and the controller with MockMvc covering the decisions, a 429 refused and recorded as unavailable, a Didit 401, 403 or 400 answered with a sanitised 500 `CSW-CMP-0007` and nothing recorded, validation (no vendor call and nothing recorded), request errors with their own codes, a clear result answered from the record despite a later unavailable one, an address in another letter case screened on its own, and the refused paths, the actuator among them (nothing recorded).
- Business: `RecipientAddressScreeningBusinessTest`, through the service's own client built from `@LocalServerPort` as the auto-configuration builds it, with `DiditStubs` on the shared WireMock server. It checks the answers, a Didit 401 surfacing as a `ComplianceServiceException` with 500 and `CSW-CMP-0007` with nothing recorded, the calls Didit received, a refused path over real HTTP and every entry of the Exchange's record, read through the `ComplianceRecordRepository` port. `ServiceHealthBusinessTest` checks the actuator on both ports, and that the same chain refuses an unlisted path on the management port.

## Risks / Trade-offs

- [Didit rejects one well-formed address with a 4xx] → The format check catches a wrong network, stray spaces and most typos before the call, but not a bad checksum. An address of the right shape that Didit still rejects gets a 500, not a refuse, and nothing is recorded: ADR-0019 counts every 4xx but 429 and 418 as our configuration. If Didit turns out to answer 4xx for addresses it cannot screen, that answer should become unavailable, under a change to this adapter.

- [Didit's contract changes or differs from the docs] → The adapter reads only three fields, and its WireMock test pins them. A live check against Didit's sandbox belongs to #47.
- [Severity cut-off is a compliance choice made in configuration] → It sits in `application.clients.didit.flagged-severities`, documented here, so a compliance operator can change it without code.
- [Parallel changes touch `settings.gradle`, `gradle.properties` and `harness.md`] → Each gets one added line, which merges trivially.

## Review findings not fixed

- **Business tests at the base package (final review)**: `RecipientAddressScreeningBusinessTest` moved to `application.controller.screening` and `RouteAdmissionBusinessTest` to `application.config`, beside its integration test. `ServiceHealthBusinessTest` stays at `com.cryptoswap.compliance`: it tests the actuator, not a controller resource, and exchange-service keeps its own copy at the base package; moving one would split the two services' layouts.
