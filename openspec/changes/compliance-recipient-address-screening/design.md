# Design

## Context

compliance-service is the second backend service. exchange-service is still an empty skeleton (#4), so this is the first service with domain code, and the first with a WireMock stub, a JPA adapter and an internal HTTP route. ADR-0008 puts screening, the Compliance policy and the compliance record in compliance-service. ADR-0010 sets MySQL, the standards' layers and the `com.cryptoswap.compliance` group. ADR-0013 sets `CryptoAmount` and `Asset`. ADR-0015 drops OAuth2. ADR-0016 sets random test ports.

The parent spec (#3) lists the four v1 Assets (BTC, ETH, USDT and USDC on Ethereum) and names Didit as the screening vendor. It assumes a flagged Recipient Address refuses creation.

## Goals / Non-Goals

**Goals:**
- Scaffold compliance-service by copying exchange-service, as `harness.md` says ("A new service").
- Build the domain: `Asset` and `CryptoAmount`, the `ScreeningProvider` port (Screening interface), `CompliancePolicy`, and the compliance record port. Add a service that screens a Recipient Address.
- Add the Didit adapter, the JPA adapter with a Flyway migration, and the controller with its `-api` contract and `-client` client.
- Make the route deny-by-default behind one admission seam.

**Non-Goals:**
- Deposit screening requests over Kafka (#20), review decisions and KYC references (#37), and reads of the record for the Ops Console.
- Calling this from exchange-service (#12).
- Choosing how a calling service is admitted (Open Questions).
- An outbox. Nothing is published yet.

## Decisions

### Layout

| Package (`com.cryptoswap.compliance.`) | Holds |
| --- | --- |
| `api.model` (in `-api`) | `RecipientAddressScreeningRequest(UUID exchangeId, Asset asset, String address)`, `ScreeningDecisionResponse(UUID exchangeId, Decision decision)`, the contract enums `Asset` and `Decision`, and `ApiError` |
| `client` (in `-client`) | `ComplianceServiceClient`: built from a base URL. It posts the request and returns the response, using `java.net.http` and Jackson so the module needs no web framework. A non-2xx answer throws `ComplianceServiceException` carrying the `ApiError` |
| `domain.common.model` | `Asset` (enum: coin, network, decimals), `CryptoAmount` |
| `domain.screening` | `ScreeningProvider` (port), `ScreeningResult` (CLEAR, FLAGGED, UNAVAILABLE), `Decision` (PROCEED, HOLD, REFUSE), `CompliancePolicy` (record: one Decision per result), `AddressScreening` (a record entry), `ComplianceRecordRepository` (port: save, the latest entry for an Exchange ID, Asset and address, and every entry of an Exchange ID), `RecipientAddressScreeningService` |
| `application.controller.screening` | `RecipientAddressScreeningController`, its MapStruct mapper |
| `application.controller` | `GlobalExceptionHandler` |
| `application.security` | `CallerAdmission` (seam), `CallerAdmissionFilter` |
| `application.config` | `CompliancePolicyProperties`, `DiditProperties`, `ComplianceConfiguration` (the `Clock` and the `CompliancePolicy` beans), `SecurityConfiguration` |
| `infrastructure.didit` | `DiditScreeningAdapter implements ScreeningProvider`, Didit request and response records |
| `infrastructure.db` | `AddressScreeningEntity`, its Spring Data repository, `ComplianceRecordRepositoryAdapter`, mapper |

The contract keeps its own `Asset` and `Decision` enums, because `api.model` may not depend on the domain. The controller's mapper converts them by name.

### Route and errors

`POST /v1/screenings/recipient-address` answers 200 with `{exchangeId, decision}`. Error codes follow `CSW-CMP-NNNN`:

| Code | HTTP | When |
| --- | --- | --- |
| `CSW-CMP-0001` | 400 | Missing or invalid field, unreadable body, unknown Asset |
| `CSW-CMP-0001` | 404, 405, 415 | Unknown route, wrong method or wrong media type, with Spring's own status |
| `CSW-CMP-0002` | 401 | Caller not admitted |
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

### Admission seam

`CallerAdmissionFilter` runs on every route except `/actuator/health` and `/actuator/info`. It asks the single `CallerAdmission` bean whether the request is admitted, and otherwise answers 401 `CSW-CMP-0002`. The production bean admits nobody, so the service is deny-by-default and safe as merged. The business and controller tests register a test `CallerAdmission` that admits a request carrying a test-only header. Once the open question is answered, one class implements the chosen mechanism and replaces the production bean; nothing else changes.

### Tests

- Unit (in `make fast`): `Asset`, `CryptoAmount`, `CompliancePolicy`, `RecipientAddressScreeningService` (BDDMockito), both mappers, `CompliancePolicyProperties` bound from configuration, request validation (in `-api`), the admission filter with the production deny-all bean, and `ComplianceServiceClient` against WireMock (in `-client`). PIT runs on `domain..`.
- Integration: the Didit adapter against WireMock (one per-JVM `WireMockServer` holder on a dynamic port, in `testFixtures`), the JPA adapter on MySQL, and the controller with MockMvc covering the decisions, validation, request errors, the 401 and health.
- Business: `RecipientAddressScreeningBusinessTest`, through `ComplianceServiceClient` against the service on `RANDOM_PORT`, with `DiditStubs` on the shared WireMock server. It checks the answers, the calls Didit received and every entry of the Exchange's record, read through the `ComplianceRecordRepository` port.

## Risks / Trade-offs

- [Didit's contract changes or differs from the docs] → The adapter reads only three fields, and its WireMock test pins them. A live check against Didit's sandbox belongs to #47.
- [Severity cut-off is a compliance choice made in configuration] → It sits in `application.didit.flagged-severities`, documented here, so a compliance operator can change it without code.
- [Parallel changes touch `settings.gradle`, `gradle.properties` and `harness.md`] → Each gets one added line, which merges trivially.

## Open Questions

- **How is exchange-service admitted to compliance-service's internal API?** (ADR-0015: "decided by the first ticket that adds such a route, and recorded in its own ADR"). The candidates:
  1. A static shared bearer token per calling service, read from an environment variable and compared in constant time.
  2. An HMAC signature over the method, path, timestamp and body with a shared secret, which also resists replay.
  3. Mutual TLS between services, handled by the deployment.
  4. Network isolation only (ADR-0008 says these APIs are not reachable from the internet), with no application-level check.

  The issue says "token-protected", which points to option 1 or 2. venue-service (#7) and custody-service (#10) add internal routes too, so one ADR should cover all of them. Tasks in group 8 wait on this answer.
