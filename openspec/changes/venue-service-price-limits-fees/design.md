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

### Binance adapter
Thin `RestClient` adapter in `infrastructure.binance`. Endpoints, confirmed against Binance's API docs (developers.binance.com) during apply:
- Price: `GET /api/v3/ticker/price?symbol=` (public), answering `{"symbol", "price"}`.
- Limits and trading status: `GET /api/v3/exchangeInfo?symbol=` (public): the symbol's `status` (`TRADING`, `HALT`, `BREAK`, `CANCEL_ONLY`), `baseAsset`, `quoteAsset`, and its `filters`: `LOT_SIZE` (`minQty`, `maxQty`) and `NOTIONAL` (`minNotional`, `maxNotional`). `MARKET_LOT_SIZE` is not used: its `maxQty` is a moving figure well below `LOT_SIZE`'s (BTCUSDT on 2026-11-30: 162.9 against 9000), and choosing which bound an Exchange order meets belongs to the Venue Order work (#25). The older `MIN_NOTIONAL` filter is not read; every one of the six markets carries `NOTIONAL`.
- Venue fee: `GET /sapi/v1/asset/tradeFee?symbol=` (signed, USER_DATA), answering `[{"symbol", "makerCommission", "takerCommission"}]`; the taker commission is the fee rate, as an Exchange takes liquidity.
- Network fee: `GET /sapi/v1/capital/config/getall` (signed, USER_DATA): for the Asset's `coin`, the `networkList` entry for its network, field `withdrawFee`. The network codes used are `BTC` for BTC and `ETH` for ETH, USDT and USDC; the docs' example shows only `BSC`, so these codes are unverified until the vendor sandbox check (#47). They live in one place, the adapter's Asset mapping.

The six markets covering the 12 ordered pairs, all checked as `TRADING` on the live public `exchangeInfo` on 2026-11-30: BTCUSDT, ETHUSDT, ETHBTC, BTCUSDC, ETHUSDC and USDCUSDT (base first). The adapter maps each ordered pair to its market; the domain decides the direction. Signed calls send `X-MBX-APIKEY` and an HMAC-SHA256 hex `signature` of the query string, which ends with `timestamp` from the injected `Clock`; the documented vector (`symbol=LTCBTC&side=BUY&...&timestamp=1499827319559` signed with the docs' example secret gives `c8db5682...bd6b71`) was reproduced with `openssl dgst`. Base URL, key, secret and timeouts are configuration bound from environment variables. Any non-2xx, timeout or unparsable body becomes `VenueUnavailableException`; a market that is not `TRADING` is reported as such to the domain, which refuses to quote it.

### HTTP API and contract
`GET /internal/v1/quotes?send={asset}&receive={asset}` in `application.controller`, answering `VenueQuoteResponse` from `venue-service-api` (amounts as `{value: "decimal string", asset}`). Errors as the Architecture Standard's `ApiError(code, status, message, details)`, with `CSW-VEN-0001` (unsupported pair, 400), `CSW-VEN-0002` (unknown Asset, 400), `CSW-VEN-0003` (Venue unavailable, 503), `CSW-VEN-0004` (any other request error Spring reports, such as a missing parameter, with its 4xx status) and `CSW-VEN-0500` (unexpected, 500). A 5xx message is the status reason phrase; the cause is logged only. The request-to-response mapping is a small hand-written `VenueQuoteMapper` (an enum lookup and `toPlainString`), not MapStruct. `venue-service-client` exposes `VenueClient.quote(send, receive)` returning a sealed `QuoteResult` (`Quoted(VenueQuoteResponse)` or `VenueUnavailable`). It sends no `Authorization` header and reads only its base URL (and a timeout) from configuration (ADR-0017). Any other error answer becomes a `VenueServiceException`, never a quote.

### Internal access (ADR-0017)
`application.security.SecurityConfig` (where the Architecture Standard puts it) declares one `SecurityFilterChain`: `/internal/v1/**` permitted, every other request denied, no session, no CSRF (no browser and no cookie reach the service), no HTTP Basic or form login. venue-service serves no public route of ADR-0012, so the public list is empty. No ADR admits the actuator, so `/actuator/health` is refused over HTTP like any other route; the context-load integration test checks the service reports healthy through the `HealthEndpoint` bean instead. A refused request answers 403 with an empty body. Error responses for the quote are written by `@ExceptionHandler`s, so they never go through the container's `/error` dispatch, which the deny-by-default chain would refuse.

The route-pin test reads every controller path from `RequestMappingHandlerMapping` and asserts it is exactly the pinned public list (empty) and internal list (`/internal/v1/quotes`) plus Spring's `/error` page; the actuator's paths sit on their own handler mapping. It then calls `/actuator/health`, `/actuator/prometheus`, `/error`, `/v1/quotes`, `/internal/v2/quotes` and `/` over HTTP and asserts each is refused with 403 and no Binance call.

### Persistence
The service gets its own MySQL schema and Flyway with no table yet: nothing in this change needs to be stored. The first table arrives with #23. If the standard's `FullContextIntegrationTest` or Flyway refuses an empty location, keep the `.gitkeep` as exchange-service does.

### Tests
- Unit: `CryptoAmount`, `Pair`, quote assembly (inversion, rounding, halted market), signature maker, mappers.
- Integration: Binance adapter against the shared WireMock holder (ADR-0016); controller with MockMvc; the route-pin and refusal test; `ArchitectureTest` and crypto-swap rules.
- Business: one flow per main path through `venue-service-client` on a random port: quote for all 12 pairs, Venue down, a path outside the internal list refused.

## Risks / Trade-offs

- [Binance fee endpoints need a real key even for reads] → credentials from environment only; tests use WireMock; the vendor sandbox check is #47.
- [A quote calls Binance up to four times] → acceptable for v1 traffic; caching is a later, measured change.
- [Binance network codes `BTC` and `ETH` are not in the docs' example] → kept in one mapping; the sandbox check (#47) confirms them.
- [Health is not reachable over HTTP] → ADR-0017 admits only internal and public routes; a deployment probe needs a later decision (it would be a one-line permit and a change to the pinned list).
- [Three services each scaffold their own copy of the build] → accepted by ADR-0008 / ADR-0010; extract later if it hurts.
