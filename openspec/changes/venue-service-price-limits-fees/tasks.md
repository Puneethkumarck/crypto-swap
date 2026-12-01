# Tasks

## 1. Build skeleton

- [x] 1.1 Create `venue-service/` with `settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle` and the three modules, copied from exchange-service and renamed to `com.cryptoswap.venue`; add `includeBuild 'venue-service'` to the root `settings.gradle`; verify `make fast` builds all six service modules
- [x] 1.2 Add `VenueServiceApplication`, the layer `package-info.java` files, base `application.yml` (port 8080, MySQL from environment variables, Binance settings from environment variables), `application-local.yml`, an empty `db/migration`; verify the context-load integration test passes against Testcontainers MySQL and the `HealthEndpoint` bean reports UP
- [x] 1.3 Add `ArchitectureTest` (verbatim from exchange-service), `CryptoSwapArchitectureTest` and `TestPackageArchitectureTest`; verify by a deliberate violation (domain class importing an infrastructure class) that `make fast` fails, then remove it
- [x] 1.4 Add test fixtures: `TestcontainersConfiguration`, `FullContextIntegrationTest`, a WireMock holder on a dynamic port and a `BusinessTest` base on `RANDOM_PORT` (ADR-0016); verify `verifyNoFixedTestPorts` passes

## 2. Domain types

- [x] 2.1 Test-first `Asset` (four Assets, decimals, network) and `CryptoAmount` (scale refused beyond decimals, rounding up and down to the decimals, comparison across Assets refused); verify unit tests and PIT on `domain..`
- [x] 2.2 Test-first `Pair` (equal Assets refused, all 12 ordered pairs enumerable); verify unit tests

## 3. Quote assembly in the domain

- [x] 3.1 Test-first `VenueQuote` assembly from raw market facts: direct and inverted markets, rounding (minimum up, maximum down, fee up), a non-trading market as unavailable; verify unit tests cover each spec scenario under "Quote for every supported pair" and "Amounts are crypto amounts"
- [x] 3.2 Define the `Venue` port and `VenueUnavailableException`, and the application query use case that calls it; verify a unit test with a fake `Venue`

## 4. Binance adapter

- [x] 4.1 Confirm the four Binance endpoints, their parameters and response fields against Binance's current API docs, and the six symbols; record any difference in design.md
- [x] 4.2 Test-first request signing (HMAC-SHA256 over the query string, `timestamp` from the injected `Clock`, `X-MBX-APIKEY` header); verify against a known vector
- [x] 4.3 Test-first the adapter against the WireMock stub: price, exchangeInfo, trade fee, capital config; 5xx, timeout, bad body and missing fields become `VenueUnavailableException`, and a halted market is reported as not trading for the domain to refuse; verify the integration tests and that signed requests carry key and signature but not the secret

## 5. Contract, controller and client

- [x] 5.1 Add `VenueQuoteResponse` and the amount type to `venue-service-api`; verify japicmp baseline handling for a first version matches exchange-service's
- [x] 5.2 Test-first the quote controller with MockMvc: 200 with every field, `CSW-VEN-0001` for equal Assets, `CSW-VEN-0002` for an unknown Asset, `CSW-VEN-0003` with 503 when the Venue is unavailable
- [x] 5.3 Test-first `VenueClient.quote` in `venue-service-client` returning `Quoted` or `VenueUnavailable`, against a WireMock stub of venue-service; verify both outcomes and that the request goes to `/internal/v1/quotes` with no `Authorization` header
- [x] 5.4 Test-first internal access (ADR-0017): `SecurityConfiguration` permitting `/internal/v1/**` with no credential and denying everything else; a route-pin integration test that reads the mapped paths from `RequestMappingHandlerMapping` and asserts they equal the pinned internal list, and that `/actuator/health` and an unmapped path are refused over HTTP with no Venue call

## 6. Business flows and full check

- [x] 6.1 Business tests through `venue-service-client` on a random port with Binance on WireMock: all 12 pairs quoted, Venue down reported as unavailable, a path outside the internal list refused; verify `make check` exits 0
- [x] 6.2 Verify no Venue credential key appears in `venue-service-api` or `venue-service-client` (grep in a test or by review) and no secret is logged

## 7. Review round 1

- [x] 7.1 Move the value objects to `domain.quote.model.core` and the exceptions to `domain.exceptions` with static factories; strip trailing zeros in `CryptoAmount`
- [x] 7.2 Binance through a Spring Cloud OpenFeign client in `infrastructure.client.binance`, signed by a request interceptor, reads retried up to three times on a 5xx or timeout
- [x] 7.3 `venue-service-client` as interface, default implementation, Feign client and auto-configuration; a 200 that is not a quote raises `VenueServiceException`; the base URL's path is kept; `error()` is an `Optional`
- [x] 7.4 `InternalQuoteController`, MapStruct `VenueQuoteMapper`, `ErrorCodes`, `details.documentLink`, logging at INFO for 4xx and ERROR with the exception for 5xx
- [x] 7.5 `VenueAccessArchitectureTest` for HTTP client types in domain and application, seen to fail on a deliberate violation
- [x] 7.6 Tests on the standard's bases and fixtures: `RestControllerAbstractTest`, `MvcResponseReader`, one `StubDefinition` per Binance endpoint, `QuoteFixtures`, `VenueQuoteFixtures`, BDDMockito, one recursive comparison per result; the unmapped `/internal/v1/` path in the refusal test

## 8. ADR-0018 and ADR-0019

- [x] 8.1 Update the change artifacts for ADR-0018, ADR-0019 and the ADR-0004 pool-reservation paragraph (no effect on venue-service)
- [x] 8.2 Test-first ADR-0018: `management.server.port` `${MANAGEMENT_PORT:8081}` in the base `application.yml` and 0 in both test profiles, health probes enabled; `ManagementPortIntegrationTest` on `RANDOM_PORT` showing health, liveness, readiness and prometheus answer on `@LocalManagementPort` and are refused on the application port; `SecurityConfig` admitting `EndpointRequest.toAnyEndpoint()` only on the management port; the route-pin test's comments and actuator cases updated
- [x] 8.3 Test-first ADR-0019 in the adapter and handler: a Binance 4xx (not 429 or 418) becomes `VenueRefusedException`, not retried, answered as a sanitised 500 `CSW-VEN-0500` logged at ERROR; 429 and 418 stay unavailable (503)
- [x] 8.4 Test-first ADR-0019 in the client: `quote` returns `VenueQuoteResponse`, a 503 with `CSW-VEN-0003` raises `VenueUnavailableException` (not a `VenueServiceException`, code kept as `VenueUnavailableException.CODE`); `QuoteResult` removed; client and business tests updated
- [x] 8.5 `make check` exits 0 on the committed clean tree
- [x] 8.6 Cite the amended ADR-0019 in design.md for 429/418 and unusable answers giving 503, and drop the open item it settles
- [x] 8.7 `make check` exits 0 on the committed clean tree after 8.6

## 9. Final review

- [x] 9.1 Test-first: the adapter reads the status before Feign's exception type, so a 4xx with `Retry-After` is a refusal (500, not retried) and a 5xx with it is retried
- [x] 9.2 Test-first: a null element in any list of a Binance answer answers 503, never a 500
- [x] 9.3 Test-first: the client reads a `Retry-After` 503 by status and body (`VenueUnavailableException`) and refuses a 200 whose amount lacks its value or Asset
- [x] 9.4 Test-first: a quote answers within its 10 s budget (`WebAsyncTask`), and the client ships 2 s connect and 11 s read timeouts, also through `VenueServiceClients.create`; the business test runs on the shipped client timeouts
- [x] 9.5 `CryptoAmount` across the port (`VenueMarket` limits, `withdrawalFee`), rounded where it enters the domain by domain factories; a MapStruct `BinanceMarketMapper`
- [x] 9.6 `VenueTermsProvider`, `BinanceClient`, `application.clients.binance.url`, the client's `spring-configuration-metadata.json`, the standard's `ApiError` with the reason phrase, `CSW-VEN-0005` and `CSW-VEN-0006` for 404 and 405
- [x] 9.7 `make check` exits 0 on the committed clean tree

## Workflow follow-up

- Review, learnings, archive and pull request are later stages of `/work-issue`.
