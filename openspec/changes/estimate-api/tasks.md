# Tasks

## 1. Build

- [x] 1.1 Add `springdocVersion` to the root `gradle.properties`; in exchange-service import the Spring Cloud BOM, add OpenFeign, Spring Security, `com.cryptoswap.venue:venue-service-client` and venue-service-api's test fixtures, and springdoc on the integration-test classpath only
- [x] 1.2 Spike: an integration test context with springdoc enabled answers `/v3/api-docs` on Spring Boot 4.2

## 2. Domain

- [x] 2.1 `Asset`, `Network`, `CryptoAmount` with unit tests (decimals, trailing zeros, cross-Asset refusal)
- [x] 2.2 `Pair`, `Side`, `EnteredAmount` with unit tests (plain decimal, zero, sign, exponent, decimals per side)
- [x] 2.3 `VenueTerms`, `Limits`, `Estimate` and `Estimator` with unit tests for the spec's worked numbers, rounding, the minimum rule, the no-amount-between case and both limit refusals
- [x] 2.4 Domain exceptions

## 3. Infrastructure

- [x] 3.1 `VenueServiceTermsAdapter` with an integration test against a WireMock venue-service: quote mapped, 503 to Venue unavailable, 500, unreachable and not-a-quote to an internal failure

## 4. Application

- [x] 4.1 `exchange-service-api` models and `GuestRoutes`, `ApiError`
- [x] 4.2 `ErrorCodes`, `ApiErrors`, `GlobalExceptionHandler`, `EstimateProperties`, `ApiProperties`, configuration
- [x] 4.3 `GuestController` and mapper with MockMvc integration tests for every route, refusal and the 503/500 mapping
- [x] 4.4 `SecurityConfiguration`, `NotAdmittedEntryPoint`, management port; route-pin, refusal and management-port integration tests; Margin start-up tests
- [x] 4.5 OpenAPI drift test and the committed `exchange-service/openapi/guest-api.json`; show it fails on a deliberate drift

## 5. Client and business tests

- [x] 5.1 `exchange-service-client`: client, Feign interface, auto-configuration, `ExchangeServiceClients`, `ExchangeServiceException`, 15 s read timeout; unit tests
- [x] 5.2 Business-test base with the WireMock venue-service stub; `ServiceHealthBusinessTest` on the management port
- [x] 5.3 `GuestEstimateBusinessTest`: Assets, pairs, limits, Estimate both sides, refusals and an unavailable Venue through the client

## 6. Docs and gates

- [x] 6.1 `docs/agents/harness.md`: OpenAPI drift and the public route test run today; exchange-service's restored dependencies and layout row
- [x] 6.2 `make check` passes; confirm from its output that the domain ArchUnit rules, JaCoCo, PIT and the amount rule ran on exchange-service's domain
