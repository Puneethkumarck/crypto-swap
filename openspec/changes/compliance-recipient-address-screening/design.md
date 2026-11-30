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
| `api.model` (in `-api`) | `RecipientAddressScreeningRequest(UUID exchangeId, Asset asset, String address)`, `ScreeningDecisionResponse(UUID exchangeId, Decision decision)`, the contract enums `Asset` and `Decision`, and `ApiError` |
| `client` (in `-client`) | `ComplianceServiceClient`: built from a base URL and a timeout, with no credential (ADR-0017). It posts the request and returns the response, using `java.net.http` and Jackson so the module needs no web framework. A non-2xx answer throws `ComplianceServiceException` carrying the `ApiError` |
| `domain.common.model` | `Asset` (enum: coin, network, decimals), `CryptoAmount` |
| `domain.screening` | `ScreeningProvider` (port), `ScreeningResult` (CLEAR, FLAGGED, UNAVAILABLE), `Decision` (PROCEED, HOLD, REFUSE), `CompliancePolicy` (record: one Decision per result), `AddressScreening` (a record entry), `ComplianceRecordRepository` (port: save, the latest entry for an Exchange ID, Asset and address, and every entry of an Exchange ID), `RecipientAddressScreeningService` |
| `application.controller.screening` | `RecipientAddressScreeningController`, its MapStruct mapper |
| `application.controller` | `GlobalExceptionHandler` |
| `application.security` | `NotAdmittedEntryPoint`: writes the 401 `ApiError` for a refused request |
| `application.config` | `CompliancePolicyProperties`, `DiditProperties`, `ComplianceConfiguration` (the `Clock` and the `CompliancePolicy` beans), `SecurityConfiguration` (the route lists and the `SecurityFilterChain`) |
| `infrastructure.didit` | `DiditScreeningAdapter implements ScreeningProvider`, Didit request and response records |
| `infrastructure.db` | `AddressScreeningEntity`, its Spring Data repository, `ComplianceRecordRepositoryAdapter`, mapper |

The contract keeps its own `Asset` and `Decision` enums, because `api.model` may not depend on the domain. The controller's mapper converts them by name.

### Route and errors

`POST /internal/v1/screenings/recipient-address` answers 200 with `{exchangeId, decision}`. Error codes follow `CSW-CMP-NNNN`:

| Code | HTTP | When |
| --- | --- | --- |
| `CSW-CMP-0001` | 400 | Missing or invalid field, unreadable body, unknown Asset |
| `CSW-CMP-0001` | 404, 405, 415 | Unknown route under `/internal/v1/`, wrong method or wrong media type, with Spring's own status |
| `CSW-CMP-0002` | 401 | A path outside the admitted lists |
| `CSW-CMP-0500` | 500 | Anything unexpected; the message is sanitised |

A vendor failure is not an error: the Screening interface returns unavailable and the policy decides.

### Repeated calls

Creation in exchange-service retries with the same Exchange ID. The service first looks up the latest recorded screening for (Exchange ID, Asset, address). When that result is clear or flagged, it returns the decision recorded then and makes no vendor call. Otherwise it screens and appends a new entry. The recorded decision is returned, not a fresh policy decision, so a policy change does not change an answer already given for that Exchange.

The record is append-only, with one row per screening. Concurrent first calls may both screen; both rows are kept, and either answer is valid. No unique key is needed, because idempotency here is about not giving two answers, and a duplicate row of the same result is harmless.

### Compliance policy

`application.compliance-policy.on-clear|on-flagged|on-unavailable`, bound to `CompliancePolicyProperties` with defaults PROCEED, REFUSE and REFUSE, and turned into the domain `CompliancePolicy` bean. Unavailable fails closed. The issue names no default for it, and refusing creation loses nothing: the Guest has not deposited yet.

### Didit adapter

Didit's docs ([wallet screening](https://docs.didit.me/management-api/transactions/screen-wallet.md), read 2026-11-30) give:
- Request: `POST {base-url}/v3/wallet-screening/` with header `x-api-key` and body `{"wallet_address": "...", "blockchain": "BTC" | "ETH"}`. USDT and USDC (ERC-20) are screened as `ETH` addresses, since Didit lists USDT and USDC only as legacy Ethereum aliases.
- Response fields used: `status` (`SCREENED`, `PENDING`, `ERROR`), `sanctions_hit` (boolean), `severity` (`UNKNOWN`, `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`). Every other field is ignored, including `raw_response`.
- Mapping: anything other than `SCREENED`, a non-2xx status, a timeout or an unreadable body gives UNAVAILABLE. `SCREENED` with `sanctions_hit` true, or with severity in `application.didit.flagged-severities` (default HIGH and CRITICAL), gives FLAGGED. Any other `SCREENED` answer gives CLEAR.
- `RestClient` on the JDK HTTP client, pinned to HTTP/1.1 (its cleartext HTTP/2 upgrade is reset by some servers, WireMock among them), with connect and read timeouts from `DiditProperties` (defaults 2 s and 5 s), and the API key from the `DIDIT_API_KEY` environment variable (ADR-0015).

Turning a severity into flagged is the adapter mapping the vendor's vocabulary onto the interface's three values. What flagged means for an Exchange stays with the policy.

### Compliance record table

Flyway `V1__create_address_screening.sql`: `address_screening(id BINARY(16) PK, exchange_id BINARY(16) NOT NULL, asset VARCHAR(16), address VARCHAR(128), result VARCHAR(16), decision VARCHAR(16), screened_at DATETIME(6))`, with an index on `(exchange_id, asset, address, screened_at)`. Hibernate validates the schema at start-up (`ddl-auto: validate`). `id` is time-based (internal). `exchange_id` is the caller's Exchange ID. `screened_at` comes from the injected `Clock`.

### Admitted routes (ADR-0017)

`SecurityConfiguration` holds three lists and one `SecurityFilterChain`:

| List | Paths | Why |
| --- | --- | --- |
| `PUBLIC_ROUTES` | none | compliance-service serves no route of ADR-0012 |
| `INTERNAL_ROUTES` | `/internal/v1/**` | ADR-0017 |
| `HEALTH_ROUTES` | `/actuator/health`, `/actuator/info` | The health and info endpoints, exact paths only, kept reachable as before; health groups such as `/actuator/health/liveness`, `/actuator/prometheus` and every other actuator path stay closed |

Each list is `permitAll()`; `anyRequest()` is `denyAll()`. CSRF is off (no browser and no cookie reaches the service), sessions are stateless, and form login, basic auth and logout are off. A refused request reaches `NotAdmittedEntryPoint`, which writes 401 with `CSW-CMP-0002` directly, so no `/error` dispatch (itself refused) is involved. The generated in-memory user is not created.

A unit test pins the three lists. An integration test shows the internal route answers without any credential, and that paths outside the lists are refused: the old `/v1/screenings/recipient-address`, `/internal`, `/internalx/v1/...`, `/internal/v10/...`, `/actuator/env` and `/actuator/prometheus`. A business test shows the refusal over real HTTP.

### Tests

- Unit (in `make fast`): `Asset`, `CryptoAmount`, `CompliancePolicy`, `RecipientAddressScreeningService` (BDDMockito), both mappers, `CompliancePolicyProperties` bound from configuration, request validation (in `-api`), the pinned route lists, and `ComplianceServiceClient` against WireMock (in `-client`), which sends no `Authorization` header. PIT runs on `domain..`.
- Integration: the Didit adapter against WireMock (one per-JVM `WireMockServer` holder on a dynamic port, in `testFixtures`), the JPA adapter on MySQL, and the controller with MockMvc covering the decisions, validation, request errors, the refused paths and health.
- Business: `RecipientAddressScreeningBusinessTest`, through `ComplianceServiceClient` against the service on `RANDOM_PORT`, with `DiditStubs` on the shared WireMock server. It checks the answers, the calls Didit received, a refused path over real HTTP and every entry of the Exchange's record, read through the `ComplianceRecordRepository` port.

## Risks / Trade-offs

- [Didit's contract changes or differs from the docs] → The adapter reads only three fields, and its WireMock test pins them. A live check against Didit's sandbox belongs to #47.
- [Severity cut-off is a compliance choice made in configuration] → It sits in `application.didit.flagged-severities`, documented here, so a compliance operator can change it without code.
- [Parallel changes touch `settings.gradle`, `gradle.properties` and `harness.md`] → Each gets one added line, which merges trivially.

## Open Questions

None. How exchange-service is admitted was open here and is settled by ADR-0017.
