# Tasks

Apply is blocked on the access decision in design.md, Open Questions. Groups 1 to 5 do not depend on it, but tasks 6.x do, and the change merges whole.

## 1. Build skeleton

- [ ] 1.1 Create `venue-service/` with `settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle` and the three modules, copied from exchange-service and renamed to `com.cryptoswap.venue`; add `includeBuild 'venue-service'` to the root `settings.gradle`; verify `make fast` builds all six service modules
- [ ] 1.2 Add `VenueServiceApplication`, the layer `package-info.java` files, base `application.yml` (port 8080, MySQL from environment variables, Binance settings from environment variables), `application-local.yml`, an empty `db/migration`; verify the context-load integration test passes against Testcontainers MySQL
- [ ] 1.3 Add `ArchitectureTest` (verbatim from exchange-service), `CryptoSwapArchitectureTest` and `TestPackageArchitectureTest`; verify by a deliberate violation (domain class importing an infrastructure class) that `make fast` fails, then remove it
- [ ] 1.4 Add test fixtures: `TestcontainersConfiguration`, `FullContextIntegrationTest`, a WireMock holder on a dynamic port and a `BusinessTest` base on `RANDOM_PORT` (ADR-0016); verify `verifyNoFixedTestPorts` passes and a health business test passes

## 2. Domain types

- [ ] 2.1 Test-first `Asset` (four Assets, decimals, network) and `CryptoAmount` (scale refused beyond decimals, arithmetic across Assets refused); verify unit tests and PIT on `domain..`
- [ ] 2.2 Test-first `Pair` (equal Assets refused, all 12 ordered pairs enumerable); verify unit tests

## 3. Quote assembly in the domain

- [ ] 3.1 Test-first `VenueQuote` assembly from raw market facts: direct and inverted markets, rounding (minimum up, maximum down, fee up), a non-trading market as unavailable; verify unit tests cover each spec scenario under "Quote for every supported pair" and "Amounts are crypto amounts"
- [ ] 3.2 Define the `Venue` port and `VenueUnavailableException`, and the application query use case that calls it; verify a unit test with a fake `Venue`

## 4. Binance adapter

- [ ] 4.1 Confirm the four Binance endpoints, their parameters and response fields against Binance's current API docs, and the six symbols; record any difference in design.md
- [ ] 4.2 Test-first request signing (HMAC-SHA256 over the query string, `timestamp` from the injected `Clock`, `X-MBX-APIKEY` header); verify against a known vector
- [ ] 4.3 Test-first the adapter against the WireMock stub: price, exchangeInfo, trade fee, capital config; 5xx, timeout, bad body and halted market become `VenueUnavailableException`; verify the integration tests and that signed requests carry key and signature but not the secret

## 5. Contract, controller and client

- [ ] 5.1 Add `VenueQuoteResponse` and the amount type to `venue-service-api`; verify japicmp baseline handling for a first version matches exchange-service's
- [ ] 5.2 Test-first the quote controller with MockMvc: 200 with every field, `CSW-VEN-0001` for equal Assets, `CSW-VEN-0002` for an unknown Asset, `CSW-VEN-0003` with 503 when the Venue is unavailable
- [ ] 5.3 Test-first `VenueClient.quote` in `venue-service-client` returning `Quoted` or `VenueUnavailable`, against a WireMock stub of venue-service; verify both outcomes

## 6. Internal access (after the decision, recorded as ADR-0017)

- [ ] 6.1 Write ADR-0017 with the chosen mechanism and update `harness.md` and the Architecture Standard's departures pointer if it names one
- [ ] 6.2 Test-first the token check on venue-service: no token and wrong token refused with 401 and no Venue call; every route but health refused without a token; verify MockMvc tests
- [ ] 6.3 Make `VenueClient` send the configured token; verify the client test asserts the header

## 7. Business flows and full check

- [ ] 7.1 Business tests through `venue-service-client` on a random port with Binance on WireMock: all 12 pairs quoted, Venue down reported as unavailable, missing token refused; verify `make check` exits 0
- [ ] 7.2 Verify no Venue credential key appears in `venue-service-api` or `venue-service-client` (grep in a test or by review) and no secret is logged

## Workflow follow-up

- Review, learnings, archive and pull request are later stages of `/work-issue`.
