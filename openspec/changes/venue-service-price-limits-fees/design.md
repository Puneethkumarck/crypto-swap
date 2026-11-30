# Design

## Context

See proposal.md for why. The repo has one backend service, exchange-service, scaffolded by #4: a Gradle build of three modules included from the root `settings.gradle`, the standard's layers as empty packages, `ArchitectureTest` and `CryptoSwapArchitectureTest` (from `platform/architecture-rules`), Testcontainers MySQL and Kafka in `testFixtures`, and a `BusinessTest` base on a random port (ADR-0016). venue-service copies that shape. Constraints: ADR-0008 (venue-service owns the Venue and its credentials), ADR-0010 (layers, names `com.cryptoswap.venue`, error codes `CSW-VEN-NNNN`, MySQL with Flyway), ADR-0013 (`CryptoAmount`), ADR-0015 (no AWS, no OAuth2, secrets from environment variables), ADR-0016 (random ports in tests), ADR-0017 (internal routes under `/internal/v1/**`, admitted by the private network with no credential).

## Goals / Non-Goals

**Goals:**
- A venue-service that passes the same gates as exchange-service from its first class.
- One synchronous query, the quote, with the Venue port and a thin Binance adapter behind it.
- A `-client` that #8 can stub with WireMock and use without knowing Binance exists.

**Non-Goals:**
- Kafka consumers or producers. venue-service has no Kafka starter and no Kafka container yet; request events arrive with #23, #25 and #27, which add them.
- Caching quotes. Each query asks the Venue; a cache can be added when a load figure asks for one.
- Changing exchange-service; #8 wires the client in.
- Funding address, credited deposits, Venue Orders, withdrawals (#23, #25, #27).

## Decisions

### Build: a copy of exchange-service's shape
`venue-service/` with `settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle`, and modules `venue-service`, `venue-service-api`, `venue-service-client`; one `includeBuild 'venue-service'` line in the root `settings.gradle`. The root aggregate tasks behind `make fast` and `make check` already iterate included builds; verify they pick it up rather than adding a second list. Alternative, a shared convention plugin for both services: less duplication, but #4 chose per-service build files as the standard prescribes; out of scope here.

### Domain: `Asset`, `CryptoAmount`, `Pair`, `VenueQuote`, `Venue` port
- `Asset` enum: `BTC(8)`, `ETH(18)`, `USDT(6)`, `USDC(6)`, each with its `Network` (`BITCOIN`, or `ETHEREUM` for ETH and both ERC-20 tokens). The constant names are the wire names in the contract. Venue symbols and network codes are the adapter's concern, not the enum's.
- `CryptoAmount(BigDecimal value, Asset asset)` refusing more scale than the Asset's decimals and comparison across Assets, with `roundedUp` and `roundedDown` factories (its own copy, ADR-0008).
- The inverted price is `1 / last price` at 18 decimals, rounded down.
- `Pair(Asset send, Asset receive)` refusing equal Assets.
- `VenueQuote(Pair pair, BigDecimal price, CryptoAmount minimum, CryptoAmount maximum, BigDecimal venueFeeRate, CryptoAmount networkFee)`.
- `Venue` port: `VenueMarket market(Pair pair)` and `BigDecimal withdrawalFee(Asset asset)`, each throwing `VenueUnavailableException` when it cannot give a complete current answer. The rounding rule (minimum up, maximum down, fee up), the inversion of a market listed the other way and the refusal of a market that is not trading are domain code (`VenueQuote.from`), not adapter code, so the adapter returns raw market facts (`VenueMarket`: base and quote Asset, trading or not, last price, min/max quantity and notional, taker fee rate) and `VenueQuoteService` in the domain builds the quote.
- Packages follow the Coding standard: `Pair`, `VenueQuote` and `VenueMarket` in `domain.quote.model.core`; `Venue` and `VenueQuoteService` in `domain.quote`; `Asset` and `CryptoAmount` in `domain.common.model`. `CryptoAmount` strips trailing zeros in its constructor, so equal amounts are `equals` whatever scale they were written with.
- Exceptions live in `domain.exceptions` and are built by named static factories: `UnsupportedPairException.sameAssetOnBothSides`, and `VenueUnavailableException` (`marketNotTrading`, `noPositivePrice`, `noAmountBetween`, `unexpectedAnswer`, `unreadableAnswer`) with its subclass `VenueServerException.noAnswer` for a 5xx, a timeout or a refused connection, the one failure that is retried. Its constructors are protected rather than private so that the subclass can exist.

### Binance adapter
Thin adapter in `infrastructure.client.binance`, the Coding standard's package for an external HTTP service: a Spring Cloud OpenFeign client (`BinanceFeignClient`, response DTOs in `BinanceResponses`) and `BinanceVenueAdapter`, which implements the `Venue` port and maps the DTOs to domain types. Endpoints, confirmed against Binance's API docs (developers.binance.com) during apply:
- Price: `GET /api/v3/ticker/price?symbol=` (public), answering `{"symbol", "price"}`.
- Limits and trading status: `GET /api/v3/exchangeInfo?symbol=` (public): the symbol's `status` (`TRADING`, `HALT`, `BREAK`, `CANCEL_ONLY`), `baseAsset`, `quoteAsset`, and its `filters`: `LOT_SIZE` (`minQty`, `maxQty`) and `NOTIONAL` (`minNotional`, `maxNotional`). `MARKET_LOT_SIZE` is not used: its `maxQty` is a moving figure well below `LOT_SIZE`'s (BTCUSDT on 2026-11-30: 162.9 against 9000), and choosing which bound an Exchange order meets belongs to the Venue Order work (#25). The older `MIN_NOTIONAL` filter is not read; every one of the six markets carries `NOTIONAL`.
- Venue fee: `GET /sapi/v1/asset/tradeFee?symbol=` (signed, USER_DATA), answering `[{"symbol", "makerCommission", "takerCommission"}]`; the taker commission is the fee rate, as an Exchange takes liquidity.
- Network fee: `GET /sapi/v1/capital/config/getall` (signed, USER_DATA): for the Asset's `coin`, the `networkList` entry for its network, field `withdrawFee`. The network codes used are `BTC` for BTC and `ETH` for ETH, USDT and USDC; the docs' example shows only `BSC`, so these codes are unverified until the vendor sandbox check (#47). They live in one place, the adapter's Asset mapping.

The six markets covering the 12 ordered pairs, all checked as `TRADING` on the live public `exchangeInfo` on 2026-11-30: BTCUSDT, ETHUSDT, ETHBTC, BTCUSDC, ETHUSDC and USDCUSDT (base first). The adapter maps each ordered pair to its market; the domain decides the direction. Signed calls (every path under `/sapi/`) get `X-MBX-APIKEY` and an HMAC-SHA256 hex `signature` of the query string, which ends with `timestamp` from the injected `Clock`, from a Feign `RequestInterceptor` in the client's own configuration, never by hand in the adapter; the documented vector (`symbol=LTCBTC&side=BUY&...&timestamp=1499827319559` signed with the docs' example secret gives `c8db5682...bd6b71`) was reproduced with `openssl dgst`. Base URL, key and secret are configuration bound from environment variables; the timeouts, 2 s connect and 5 s read, are set under `spring.cloud.openfeign.client.config.binance`. Every call is a read, so a 5xx, a timeout or a refused connection becomes `VenueServerException` and the adapter method is tried up to three times in all (Spring Framework `@Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)`, enabled by `@EnableResilientMethods`; Feign's own retryer stays off). Any other non-2xx or an unparsable body becomes `VenueUnavailableException` at once. A market that is not `TRADING` is reported as such to the domain, which refuses to quote it. Spring Cloud is release train 2026.0.0, the one for Spring Boot 4.2.

### HTTP API and contract
`GET /internal/v1/quotes?send={asset}&receive={asset}` on `InternalQuoteController` in `application.controller.quote` (the standard names a controller of internal routes `Internal{Resource}Controller`), answering `VenueQuoteResponse` from `venue-service-api` (amounts as `{value: "decimal string", asset}`). The parameters bind to the contract's `Asset` enum, so a name outside it fails binding and never reaches the domain. Errors as the Architecture Standard's `ApiError(code, status, message, details)`, with `details.documentLink` set to `${application.api.error-docs-url}/{code}`. The codes are constants of one `ErrorCodes` class in `application.controller`, built by a helper that zero-pads to four digits and refuses anything above 9999: `CSW-VEN-0001` (unsupported pair, 400), `CSW-VEN-0002` (unknown Asset, 400), `CSW-VEN-0003` (Venue unavailable, 503), `CSW-VEN-0004` (any other request error Spring reports, such as a missing parameter or an unmapped path, with its 4xx status) and `CSW-VEN-0500` (unexpected, 500). A 5xx message is the status reason phrase; the cause is logged once, by the exception handler, at `ERROR` with the exception, and a 4xx is logged at `INFO`. The domain-to-contract mapping is a MapStruct `VenueQuoteMapper` in `application.controller.quote.mapper`, which writes decimals with `toPlainString` (MapStruct's own conversion would write `6E+3`).

The 503 for an unavailable Venue departs from the Architecture standard's error table, which sends every downstream failure (`InternalException`) to a sanitised 500; no ADR records the departure yet, and the client's Venue-unavailable outcome is built on it (see the pull request's hand-off).

`venue-service-client` follows the standard's module shape: a `VenueServiceClient` interface with `quote(send, receive)` returning a sealed `QuoteResult` (`Quoted(VenueQuoteResponse)` or `VenueUnavailable`), its default implementation over a Spring Cloud OpenFeign client, and an auto-configuration that gives a consuming service the bean. It sends no `Authorization` header and reads only its base URL, `application.clients.venue-service.url`, from configuration (ADR-0017); a path on that URL is kept. It knows `CSW-VEN-0003` as its own constant; the business tests prove that it and the service agree. Any other error answer, a 200 whose body is not a complete quote, a timeout or a refused connection becomes a `VenueServiceException`, never a quote; its `error()` is an `Optional<ApiError>`. `VenueServiceClients.create(context, baseUrl)` builds one for a caller that learns the URL only at run time, venue-service's own business tests (ADR-0016).

### Internal access (ADR-0017)
`application.security.SecurityConfig` (where the Architecture Standard puts it) declares one `SecurityFilterChain`: `/internal/v1/**` permitted, as ADR-0017 words it, every other request denied, no session, no CSRF (no browser and no cookie reach the service), no HTTP Basic or form login. venue-service serves no public route of ADR-0012, so the public list is empty. No ADR admits the actuator, so `/actuator/health` is refused over HTTP like any other route; the context-load integration test checks the service reports healthy through the `HealthEndpoint` bean instead. A refused request answers 403 with an empty body. Error responses for the quote are written by `@ExceptionHandler`s, so they never go through the container's `/error` dispatch, which the deny-by-default chain would refuse.

The route-pin test reads every controller path from `RequestMappingHandlerMapping` and asserts it is exactly the pinned public list (empty) and internal list (`/internal/v1/quotes`) plus Spring's `/error` page; the actuator's paths sit on their own handler mapping. It then calls `/actuator/health`, `/actuator/prometheus`, `/error`, `/v1/quotes`, `/internal/quotes`, `/internal/v2/quotes` and `/` through the security chain and asserts each is refused with 403, an empty body and no Binance call. A path under `/internal/v1/` that no controller maps passes the chain and finds no handler: it answers 404 with `CSW-VEN-0004` and no Binance call, which the test also asserts.

### Persistence
The service gets its own MySQL schema and Flyway with no table yet: nothing in this change needs to be stored. The first table arrives with #23. If the standard's `FullContextIntegrationTest` or Flyway refuses an empty location, keep the `.gitkeep` as exchange-service does.

### Tests
- Unit: `CryptoAmount`, `Pair`, quote assembly (inversion, rounding, halted market), `VenueQuoteService` with a BDDMockito `Venue`, the signer and the signing interceptor, the mapper, `ErrorCodes`. Shared objects come from `QuoteFixtures` in the service's test fixtures and `VenueQuoteFixtures` in `venue-service-api`'s.
- Integration: the Binance adapter as the service wires it, against the shared WireMock holder (ADR-0016), with one `StubDefinition` per Binance endpoint behind `BinanceStubs`; the controller and the route-pin and refusal test on `RestControllerAbstractTest` (MockMvc behind the real security chain, `MvcResponseReader`, `assertApiError`); `ArchitectureTest`, the crypto-swap rules and `VenueAccessArchitectureTest`, which fails `make fast` when a domain or application class uses an HTTP client type or the Binance adapter's package.
- Client: `VenueServiceClientTest` takes the client from its auto-configuration, against a WireMock holder in the client's test fixtures.
- Business: one flow per main path through `venue-service-client` on a random port: quote for all 12 pairs, Venue down, a path outside the internal list refused.

## Risks / Trade-offs

- [Binance fee endpoints need a real key even for reads] → credentials from environment only; tests use WireMock; the vendor sandbox check is #47.
- [A quote calls Binance up to four times, and up to three times each on a server error] → acceptable for v1 traffic; caching is a later, measured change.
- [Binance network codes `BTC` and `ETH` are not in the docs' example] → kept in one mapping; the sandbox check (#47) confirms them.
- [Health is not reachable over HTTP] → ADR-0017 admits only internal and public routes; a deployment probe needs a later decision (it would be a one-line permit and a change to the pinned list).
- [Three services each scaffold their own copy of the build] → accepted by ADR-0008 / ADR-0010; extract later if it hurts.
