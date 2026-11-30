# Design

## Context

compliance-service is the second backend service. exchange-service is still an empty skeleton (#4), so this is the first service with domain code, and the first with a WireMock stub, a JPA adapter and an internal HTTP route. ADR-0008 puts screening, the Compliance policy and the compliance record in compliance-service. ADR-0010 sets MySQL, the standards' layers and the `com.cryptoswap.compliance` group. ADR-0013 sets `CryptoAmount` and `Asset`. ADR-0015 drops OAuth2. ADR-0016 sets random test ports. ADR-0017 puts service-to-service routes under `/internal/v1/**` and admits them by the private network, with no credential.

The parent spec (#3) lists the four v1 Assets (BTC, ETH, USDT and USDC on Ethereum) and names Didit as the screening vendor. It assumes a flagged Recipient Address refuses creation.

## Goals / Non-Goals

**Goals:**
- Scaffold compliance-service by copying exchange-service, as `harness.md` says ("A new service").
- Build the domain: `Asset` and `CryptoAmount`, the `ScreeningProvider` port (Screening interface), `CompliancePolicy`, and the compliance record port. Add a service that screens a Recipient Address.
- Add the Didit adapter, the JPA adapter with a Flyway migration, and the controller with its `-api` contract and `-client` client.
- Admit only named routes in Spring Security (ADR-0017): the internal route without a credential, everything else refused.

**Non-Goals:**
- Deposit screening requests over Kafka (#20), review decisions and KYC references (#37), and reads of the record for the Ops Console.
- Calling this from exchange-service (#12).
- Operator routes and how operators are admitted (#35).
- An outbox. Nothing is published yet.

## Decisions

### Layout

| Package (`com.cryptoswap.compliance.`) | Holds |
| --- | --- |
| `api.model` (in `-api`) | `RecipientAddressScreeningRequest(UUID exchangeId, Asset asset, String address)` (with a Lombok builder), `ScreeningDecisionResponse(UUID exchangeId, Decision decision)`, the contract enums `Asset` and `Decision`, and `ApiError`. Its test fixtures publish `RecipientAddressScreeningFixtures` and `InvalidRecipientAddressScreeningRequestProvider` |
| `client` (in `-client`) | The standard's client module: `ComplianceServiceClient` (interface), `DefaultComplianceServiceClient`, `ComplianceServiceFeignClient` (Spring MVC annotations), `ComplianceServiceClientAutoConfiguration` (registered in `AutoConfiguration.imports`, `@ConditionalOnMissingBean`, reads only `application.clients.compliance.url`, documented in `spring-configuration-metadata.json`; the timeouts are the standard's 2000 ms connect and 5000 ms read). No credential and no OAuth2 interceptor (ADR-0015, ADR-0017). Every failure is a `ComplianceServiceException` carrying the HTTP status and, as an `Optional`, the `ApiError` |
| `domain.common.model` | `Asset` (enum: coin, network, decimals), `CryptoAmount` |
| `domain.screening` | `ScreeningProvider` (port), `ComplianceRecordRepository` (port: save, the first clear or flagged entry for an Exchange ID, Asset and address, and every entry of an Exchange ID), `RecipientAddressScreeningService` |
| `domain.screening.model.core` | `ScreeningResult` (CLEAR, FLAGGED, UNAVAILABLE), `Decision` (PROCEED, HOLD, REFUSE), `CompliancePolicy` (record: one Decision per result), `AddressScreening` (a record entry, with its own time-based id from `uuid-creator`) |
| `application.controller.screening` | `InternalScreeningController`; its MapStruct mapper in `mapper` |
| `application.controller` | `GlobalExceptionHandler`, `ErrorCodes`, `ApiErrors` (builds each `ApiError` with its `documentLink`) |
| `application.security` | `NotAdmittedEntryPoint`: writes the 401 `ApiError` for a refused request |
| `application.config` | `CompliancePolicyProperties`, `DiditProperties`, `ApiProperties`, `ComplianceConfiguration` (the `Clock` and the `CompliancePolicy` beans), `FeignConfiguration` (`@EnableFeignClients`), `SecurityConfiguration` (the route lists and the `SecurityFilterChain`) |
| `infrastructure.client.didit` | `DiditFeignClient`, `DiditScreeningAdapter implements ScreeningProvider` (its only caller), Didit request and response records |
| `infrastructure.db.screening` | `AddressScreeningEntity`, its Spring Data repository, `ComplianceRecordRepositoryAdapter`; `AddressScreeningEntityMapper` in `mapper` |

The contract keeps its own `Asset` and `Decision` enums, because `api.model` may not depend on the domain. The controller's mapper converts them by name.

### Route and errors

`POST /internal/v1/screenings/recipient-address` answers 200 with `{exchangeId, decision}`. Error codes follow `CSW-CMP-NNNN`:

| Code | HTTP | When |
| --- | --- | --- |
| `CSW-CMP-0001` | 400 | The request body breaks the contract: a missing or invalid field, an unreadable body or an unknown Asset |
| `CSW-CMP-0002` | 401 | A path outside the admitted lists |
| `CSW-CMP-0003` | 404 | No route matches under the admitted paths |
| `CSW-CMP-0004` | 405 | Wrong method on a route |
| `CSW-CMP-0005` | 415 | Wrong media type on a route |
| `CSW-CMP-0006` | other 4xx | Any other request Spring MVC refuses, with Spring's own status |
| `CSW-CMP-0500` | 500 | Anything unexpected; the message is the reason phrase, "Internal Server Error" |

`ErrorCodes` builds each code with a helper that zero-pads to four digits and refuses anything above 9999. Every `ApiError` carries `details.documentLink` = `${application.api.error-docs-url}/{code}` (`API_ERROR_DOCS_URL`); a validation failure also carries the field messages in `details.errors`. Client errors are logged at INFO with the exception, server errors at ERROR.

A vendor failure is not an error: the Screening interface returns unavailable and the policy decides.

### Repeated calls

Creation in exchange-service retries with the same Exchange ID. The service first looks up the first clear or flagged screening recorded for (Exchange ID, Asset, address), skipping unavailable entries whenever they were recorded. When there is one, it returns the decision recorded then and makes no vendor call. Otherwise it screens and appends a new entry. The recorded decision is returned, not a fresh policy decision, so a policy change does not change an answer already given for that Exchange.

The record is append-only, with one row per screening. Concurrent first calls may both screen, and both rows are kept. Reading the first settled row, not the latest row, means a late unavailable row (a call whose vendor timed out) cannot hide a settled one, and once a settled row exists every later call returns the same decision. No unique key is needed: unavailable rows repeat by design, and the lookup decides which settled answer stands.

The address is stored with a binary collation (`utf8mb4_bin`), so it compares byte for byte: Bitcoin's Base58 addresses are case-sensitive, and two addresses that differ only in letter case are two screenings.

### Compliance policy

`application.compliance-policy.on-clear|on-flagged|on-unavailable`, bound to `CompliancePolicyProperties` with defaults PROCEED, REFUSE and REFUSE, and turned into the domain `CompliancePolicy` bean. Unavailable fails closed. The issue names no default for it, and refusing creation loses nothing: the Guest has not deposited yet.

### Didit adapter

Didit's docs ([wallet screening](https://docs.didit.me/management-api/transactions/screen-wallet.md), read 2026-11-30) give:
- Request: `POST {base-url}/v3/wallet-screening/` with header `x-api-key` and body `{"wallet_address": "...", "blockchain": "BTC" | "ETH"}`. USDT and USDC (ERC-20) are screened as `ETH` addresses, since Didit lists USDT and USDC only as legacy Ethereum aliases.
- Response fields used: `status` (`SCREENED`, `PENDING`, `ERROR`), `sanctions_hit` (boolean), `severity` (`UNKNOWN`, `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`). Every other field is ignored, including `raw_response`.
- Mapping: anything other than `SCREENED`, a non-2xx status, a timeout or an unreadable body gives UNAVAILABLE. A `SCREENED` answer must carry `sanctions_hit` and a `severity` Didit lists; one that does not breaks Didit's contract and gives UNAVAILABLE, so the policy fails closed on it (Architecture Standards: check response invariants in the adapter). `SCREENED` with `sanctions_hit` true, or with severity in `application.clients.didit.flagged-severities` (default HIGH and CRITICAL), gives FLAGGED. Any other `SCREENED` answer gives CLEAR.
- `DiditFeignClient`, a `@FeignClient` at `application.clients.didit.url` (`DIDIT_BASE_URL`), with timeouts of 2000 ms connect and 5000 ms read and the `x-api-key` header from `DIDIT_API_KEY` (ADR-0015), both under `spring.cloud.openfeign.client.config.didit`. A 4xx is logged at INFO, a 5xx or a timeout at ERROR.
- The call is made once and not retried. The Architecture Standard retries reads only, and a write only when the downstream takes an idempotency key; a wallet screening is a POST to Didit, and its API takes none. A creation that exchange-service retries screens again after an unavailable result, which is the retry.
- The adapter keeps the vendor's name. The Screening interface (`ScreeningProvider`) is the role; this adapter speaks Didit's API and nothing else, and the issue names it as the first of several adapters.

Turning a severity into flagged is the adapter mapping the vendor's vocabulary onto the interface's three values. What flagged means for an Exchange stays with the policy.

### Compliance record table

Flyway `V1__11_create_address_screening.sql`: `address_screening(id CHAR(36) PK, exchange_id CHAR(36) NOT NULL, asset VARCHAR(16), address VARCHAR(128) COLLATE utf8mb4_bin, result VARCHAR(16), decision VARCHAR(16), screened_at DATETIME(6))`, with an index on `(exchange_id, asset, address, screened_at)`. The UUID columns map with `@JdbcTypeCode(VARCHAR)`. Hibernate validates the schema at start-up (`ddl-auto: validate`). `id` is time-based, made in the domain by `uuid-creator` when a screening is recorded. `exchange_id` is the caller's Exchange ID. `screened_at` comes from the injected `Clock`.

### Admitted routes (ADR-0017)

`SecurityConfiguration` holds three lists and one `SecurityFilterChain`:

| List | Paths | Why |
| --- | --- | --- |
| `PUBLIC_ROUTES` | none | compliance-service serves no route of ADR-0012 |
| `INTERNAL_ROUTES` | `/internal/v1/**` | ADR-0017 |
| `HEALTH_ROUTES` | `/actuator/health`, `/actuator/info` | The health and info endpoints, exact paths only, kept reachable as before; health groups such as `/actuator/health/liveness`, `/actuator/prometheus` and every other actuator path stay closed |

Each list is `permitAll()`; `anyRequest()` is `denyAll()`. CSRF is off (no browser and no cookie reaches the service), sessions are stateless, and form login, basic auth and logout are off. A refused request reaches `NotAdmittedEntryPoint`, which writes 401 with `CSW-CMP-0002` directly, so no `/error` dispatch (itself refused) is involved. The generated in-memory user is not created.

The health and info entries go beyond ADR-0017's "and nothing else", and the standards ask for more (`/actuator/health/liveness`, `/actuator/health/readiness` and `/actuator/prometheus` respond; the Project Structure standard's `public-paths` is `/actuator/**`). That is one decision for every service, not this change's, and is open below. Until it is made the lists stay as they are.

A unit test pins the three lists. An integration test shows the internal route answers without any credential, and that paths outside the lists are refused: the old `/v1/screenings/recipient-address`, `/internal`, `/internalx/v1/...`, `/internal/v10/...`, `/actuator/env` and `/actuator/prometheus`. A business test shows the refusal over real HTTP.

### Tests

- Unit (in `make fast`): `Asset`, `CryptoAmount`, `AddressScreening`, `CompliancePolicy`, `RecipientAddressScreeningService` (BDDMockito), both mappers, `ErrorCodes`, `CompliancePolicyProperties` bound from configuration, request validation (in `-api`, through the shared invalid-request provider), the pinned route lists, and the auto-configured client against WireMock (in `-client`): no `Authorization` header, a base URL with a path prefix, the `ApiError` of a refused call, an unreadable 200, an unreachable service, and a client the service defines itself. PIT runs on `domain..`.
- Fixtures: `RecipientAddressScreeningFixtures` and `InvalidRecipientAddressScreeningRequestProvider` in the `-api` test fixtures; `AddressScreeningFixtures`, `RestControllerAbstractTest` (with `MvcResponseReader` and `assertApiError`), `StubDefinition` and `DiditStubs` with one `WalletScreeningStubDefinition` in the service's. The stubs are built on the shared WireMock server rather than `WireMockRuntimeInfo` (ADR-0016).
- Integration: the Didit adapter against WireMock (one per-JVM `WireMockServer` holder on a dynamic port, in `testFixtures`), the JPA adapter on MySQL (the first settled entry wins over a late unavailable one; addresses differing only in case are different), and the controller with MockMvc covering the decisions, validation (no vendor call and nothing recorded), request errors with their own codes, a clear result answered from the record despite a later unavailable one, an address in another letter case screened on its own, the refused paths (nothing recorded) and health.
- Business: `RecipientAddressScreeningBusinessTest`, through the service's own client built from `@LocalServerPort` as the auto-configuration builds it, with `DiditStubs` on the shared WireMock server. It checks the answers, the calls Didit received, a refused path over real HTTP and every entry of the Exchange's record, read through the `ComplianceRecordRepository` port.

## Risks / Trade-offs

- [Didit's contract changes or differs from the docs] → The adapter reads only three fields, and its WireMock test pins them. A live check against Didit's sandbox belongs to #47.
- [Severity cut-off is a compliance choice made in configuration] → It sits in `application.clients.didit.flagged-severities`, documented here, so a compliance operator can change it without code.
- [Parallel changes touch `settings.gradle`, `gradle.properties` and `harness.md`] → Each gets one added line, which merges trivially.

## Open Questions

- Which actuator paths a service admits without a credential. ADR-0017 admits `/internal/v1/**` and the public routes "and nothing else"; the Architecture Standard requires `/actuator/health/liveness`, `/actuator/health/readiness` and `/actuator/prometheus` to respond, and this change keeps `/actuator/health` and `/actuator/info` open. Either ADR-0017 is amended to name the actuator paths every service admits (the probes and the scrape behind the network, like internal routes), or the actuator moves to a management port the security chain does not cover. It applies to every service, so it is left to a decision of its own.
