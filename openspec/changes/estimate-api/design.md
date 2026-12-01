# Design

## Context

exchange-service is still the build skeleton: no domain class, no security chain, the actuator on the application port, no outbound client. venue-service (#7) answers `GET /internal/v1/quotes?send=&receive=` through `venue-service-client`, with the price (receive per one send), the Venue's minimum and maximum (send Asset), the Venue fee rate and the network fee (receive Asset), and raises `VenueUnavailableException` (503, may retry) or `VenueServiceException` (anything else). compliance-service (#11) is the newest pattern for the security chain, the not-admitted entry point and the error body builder, and this change copies it.

## Goals / Non-Goals

**Goals:** the four guest routes, the Estimator, exchange-service's own `Asset`/`CryptoAmount`, deny-by-default security with the route pin, the actuator on the management port, the OpenAPI drift check, `exchange-service-client` and the business-test harness.

**Non-Goals:** creating an Exchange, persistence, Kafka topics, the pause switch, rate limits, the website's generated client.

## Decisions

### Layers

- `domain.common.model`: `Asset` (decimals, `Network`), `Network`, `CryptoAmount` (strips trailing zeros, refuses more decimals than its Asset, refuses cross-Asset comparison and arithmetic), as venue-service's but owned here (ADR-0008, ADR-0013).
- `domain.estimate.model.core`: `Pair`, `Side`, `VenueTerms` (the quote as the domain sees it), `Limits`, `Estimate`, `EnteredAmount` (parses and checks the Guest's text).
- `domain.estimate`: `Estimator` (service) and `VenueTermsProvider` (port). `domain.exceptions`: one exception per refusal.
- `infrastructure.client.venue`: `VenueServiceTermsAdapter` implements the port with `VenueServiceClient`, maps the contract's `Asset` and strings to domain types, and translates `VenueUnavailableException` to the domain's `VenueUnavailableException`. Every other failure follows the Architecture standard's error translation, each an `InternalException` that maps to a sanitised 500: no answer or 5xx is `VenueServiceServerException` (also a `RetryableException`), a 4xx is `VenueServiceClientException`, and an answer that is not a usable quote (another pair, a field the domain refuses) is `VenueServiceResponseException`. The adapter asks once: venue-service already tries each Venue call three times within its 10 s budget, and a retry here would hold the Guest past the client's read timeout. The standard's "up to 3 attempts" is read as a ceiling.
- `application.controller.guest`: `GuestController` and a MapStruct mapper; `application.controller`: `ErrorCodes`, `ApiErrors`, `GlobalExceptionHandler`; `application.config`: `SecurityConfiguration`, `ApiProperties`, `EstimateProperties` (Margin, validated), `ExchangeConfiguration`; `application.security`: `NotAdmittedEntryPoint`.

### Estimate arithmetic

With price P, Venue fee rate f, Margin m and network fee N, the rate factor is k = P × (1 − f) × (1 − m), kept unrounded (`BigDecimal`, `MathContext.DECIMAL128` for division).

- Send side: receive = S × k − N, rounded **down** to the receive Asset's decimals. Rounding down never promises more than the price gives.
- Receive side: send = (R + N) / k, rounded **up** to the send Asset's decimals, so that its own Estimate is at least R.
- Venue fee and Margin are both rates on the traded amount, so their order does not matter; the network fee is a fixed amount taken last, as it is what the withdrawal costs.
- Limits are in the send Asset, as venue-service gives them. Maximum = the Venue's maximum. Minimum = max(Venue minimum, ⌈2N / k⌉): the smallest send amount whose Estimate is at least the network fee, so the fee never takes more than half of what the Guest gets. A minimum not below the maximum means no amount can be exchanged now: 503, like venue-service's "no amount between".
- A receive-side amount is checked by its computed send amount against the send-side limits.

The factor 2 (Estimate ≥ network fee) is our reading of the parent spec's "minimum from Venue limits and current network fees"; it is a business rule in one method, easy to change, and is stated in the pull request for the user to confirm.

### Amount input

The amount travels as a query string and is matched against `[0-9]+(\.[0-9]+)?` before `BigDecimal` sees it, so `1e-3`, signs, spaces and grouping are refused as invalid rather than parsed. Zero is invalid. Trailing zeros are stripped before the decimals check: `0.5000000000` BTC is 0.5 BTC and is accepted, `0.123456789` BTC is refused. Both checks run before venue-service is called.

### Errors

Business rules and bad input answer 400, as the Architecture standard's table says. Codes, `CSW-EXC-NNNN`:

| Code | Status | Meaning |
| --- | --- | --- |
| 0001 | 400 | Invalid request (missing or malformed parameter) |
| 0002 | 401 | Not admitted (path outside the admitted lists) |
| 0003 | 404 | No such route |
| 0004 | 405 | Method not allowed |
| 0005 | 4xx | Other request Spring refuses |
| 0006 | 400 | Unknown Asset |
| 0007 | 400 | Unsupported pair (same Asset) |
| 0008 | 400 | Invalid amount |
| 0009 | 400 | Too many decimals |
| 0010 | 400 | Below minimum |
| 0011 | 400 | Above maximum |
| 0012 | 503 | Venue unavailable |
| 0013 | 406 | Not acceptable (the error itself is JSON) |
| 0500 | 500 | Internal error |

Every error body is written with an explicit JSON content type, so a caller that accepts no JSON still gets the `ApiError` (406) instead of a dispatch to `/error`, which the security chain would refuse with 401.

ADR-0019 reading: exchange-service sits in front of venue-service, which sits in front of the Venue. When venue-service reports the Venue unavailable, the Guest's situation is ADR-0019's "unavailable vendor": worth retrying, not a bug. So exchange-service answers 503 with its own code, not the table's sanitised 500, and its exception for it is not an `InternalException`. venue-service failing in any other way (500, unreachable, not a quote, our request refused) is a downstream failure: sanitised 500.

### Security and ports

`SecurityConfiguration` copies compliance-service's: permit `/v1/guest/**` and `/internal/v1/**`, the actuator only on the management port, deny the rest through `NotAdmittedEntryPoint` (401, `CSW-EXC-0002`). CSRF stays off: no cookie or session is read, and the guest routes take no credential. The actuator moves to `${MANAGEMENT_PORT:8081}`; test profiles use port 0. `ServiceHealthBusinessTest` moves to the management port.

### OpenAPI document

springdoc (`springdoc-openapi-starter-webmvc-api`, `springdocVersion` in `gradle.properties`) is on the **integration-test classpath only**, so production serves no docs route and the route pin and security chain need no exception for it. The integration-test profile disables it; `OpenApiDriftIntegrationTest` enables it in its own context, limits it to `/v1/guest/**`, and reads `/v3/api-docs` through MockMvc without the security filters. It drops `servers` (derived from the request), writes the document with sorted keys and two-space indentation to `exchange-service/exchange-service/build/openapi/guest-api.json`, and compares it with the committed `exchange-service/openapi/guest-api.json`. On a difference it fails with the copy command. The committed file is declared an input of `integrationTest`, so a changed file reruns the check instead of taking a cached pass.

Considered: the springdoc Gradle plugin, which starts the whole application with MySQL and Kafka in the build; and springdoc in production behind a disabled flag, which puts a docs controller class in the service for no runtime use.

### Client and timeouts

`exchange-service-client` follows `compliance-service-client`: `ExchangeServiceClient` (assets, pairs, limits, estimate), a Feign interface on `GuestRoutes` constants built with `Feign.builder()` on the JDK HTTP client (`feign-java11`, which keeps the body of every error answer), an auto-configuration reading `application.clients.exchange-service.url`, and `ExchangeServiceClients.create(baseUrl)` for the business tests' random port (ADR-0016). The Venue-unavailable 503 raises the client's own `VenueUnavailableException` (code kept as `CODE`, ADR-0019), which is not an `ExchangeServiceException`; every other error answer raises `ExchangeServiceException` with the status and the `ApiError`, and no answer raises it with status 0. Timeouts: 2 s connect, 17 s read. One guest query makes at most one venue-service call, which `venue-service-client` bounds at 2 s connect plus 13 s read, so a slow venue-service gives the caller a 500 (or venue-service's 503 at 11 s gives a 503) by 15 s, 2 s before the caller stops reading. A business test pins it with a venue-service stub slower than 13 s and no timeout shortened.

exchange-service depends on `com.cryptoswap.venue:venue-service-client` with no version; the root composite build substitutes the included build, as it does `com.cryptoswap.platform:architecture-rules`. The business tests stub `/internal/v1/quotes` on one WireMock server per JVM (ADR-0016) and use venue-service-api's test fixtures for the stub bodies.

### Configuration

- `application.estimate.margin: ${ESTIMATE_MARGIN}`: required, `@DecimalMin("0")`, `@DecimalMax(value = "1", inclusive = false)`; test profiles set 0.005.
- `application.clients.venue-service.url: ${VENUE_SERVICE_URL}`; business and integration tests point it at WireMock.
- `application.api.error-docs-url: ${API_ERROR_DOCS_URL}`.

## Risks / Trade-offs

- [The minimum rule is our reading] → one method, stated in the pull request for the user to confirm or change.
- [springdoc 3.2 on Spring Boot 4.2 and Jackson 3 is untried here] → first task is a spike; if it does not run, generate the document from the handler mappings with swagger-core in the test instead.
- [Every quote query reaches the Venue] → acceptable for v1 traffic; a cache is a later decision.
