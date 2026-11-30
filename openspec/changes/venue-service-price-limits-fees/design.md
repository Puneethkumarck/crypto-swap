# Design

## Context

See proposal.md for why. The repo has one backend service, exchange-service, scaffolded by #4: a Gradle build of three modules included from the root `settings.gradle`, the standard's layers as empty packages, `ArchitectureTest` and `CryptoSwapArchitectureTest` (from `platform/architecture-rules`), Testcontainers MySQL and Kafka in `testFixtures`, and a `BusinessTest` base on a random port (ADR-0016). venue-service copies that shape. Constraints: ADR-0008 (venue-service owns the Venue and its credentials), ADR-0010 (layers, names `com.cryptoswap.venue`, error codes `CSW-VEN-NNNN`, MySQL with Flyway), ADR-0013 (`CryptoAmount`), ADR-0015 (no AWS, no OAuth2, secrets from environment variables, access to internal routes decided by this ticket in its own ADR), ADR-0016 (random ports in tests).

## Goals / Non-Goals

**Goals:**
- A venue-service that passes the same gates as exchange-service from its first class.
- One synchronous query, the quote, with the Venue port and a thin Binance adapter behind it.
- A `-client` that #8 can stub with WireMock and use without knowing Binance exists.

**Non-Goals:**
- Kafka consumers or producers. The service gets the Kafka container in tests only if the standard's `TestcontainersConfiguration` requires it; request events arrive with #23, #25 and #27.
- Caching quotes. Each query asks the Venue; a cache can be added when a load figure asks for one.
- Changing exchange-service; #8 wires the client in.
- Funding address, credited deposits, Venue Orders, withdrawals (#23, #25, #27).

## Decisions

### Build: a copy of exchange-service's shape
`venue-service/` with `settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle`, and modules `venue-service`, `venue-service-api`, `venue-service-client`; one `includeBuild 'venue-service'` line in the root `settings.gradle`. The root aggregate tasks behind `make fast` and `make check` already iterate included builds; verify they pick it up rather than adding a second list. Alternative, a shared convention plugin for both services: less duplication, but #4 chose per-service build files as the standard prescribes; out of scope here.

### Domain: `Asset`, `CryptoAmount`, `Pair`, `VenueQuote`, `Venue` port
- `Asset` enum: `BTC(8)`, `ETH(18)`, `USDT_ERC20(6)`, `USDC_ERC20(6)`, each with its network. Venue symbols are the adapter's concern, not the enum's.
- `CryptoAmount(BigDecimal value, Asset asset)` refusing more scale than the Asset's decimals and arithmetic across Assets (its own copy, ADR-0008).
- `Pair(Asset send, Asset receive)` refusing equal Assets.
- `VenueQuote(Pair pair, BigDecimal price, CryptoAmount minimum, CryptoAmount maximum, BigDecimal venueFeeRate, CryptoAmount networkFee)`.
- `Venue` port: `VenueQuote quote(Pair pair)`, throwing `VenueUnavailableException` when it cannot give a complete current quote. The rounding rule (minimum up, maximum down, fee up) and the inversion of a market listed the other way are domain code, not adapter code, so the adapter returns raw market facts (`VenueMarket`: symbol direction, last price, min/max quantity and notional) and the domain builds the quote.

### Binance adapter
Thin `RestClient` adapter in `infrastructure`. Endpoints, to be confirmed against Binance's current docs during apply (Context7 was unavailable while proposing):
- Price: `GET /api/v3/ticker/price?symbol=` (public).
- Limits and trading status: `GET /api/v3/exchangeInfo?symbol=` (public): `status`, `LOT_SIZE` and `NOTIONAL` / `MIN_NOTIONAL` filters.
- Venue fee: `GET /sapi/v1/asset/tradeFee?symbol=` (signed, USER_DATA): taker commission.
- Network fee: `GET /sapi/v1/capital/config/getall` (signed): `withdrawFee` for the Asset on its network (BTC, ETH, ETH for both ERC-20 tokens).

The six markets covering the 12 ordered pairs are expected to be BTCUSDT, ETHUSDT, ETHBTC, BTCUSDC, ETHUSDC and USDCUSDT; the adapter maps each ordered pair to a symbol and a direction. Signed calls send `X-MBX-APIKEY` and an HMAC-SHA256 `signature` of the query string with `timestamp` from the injected `Clock`. Base URL, key, secret and timeouts are configuration bound from environment variables. Any non-2xx, timeout, unparsable body or `status != TRADING` becomes `VenueUnavailableException`.

### HTTP API and contract
`GET /internal/v1/quotes?send={asset}&receive={asset}` in `application.controller`, answering `VenueQuoteResponse` from `venue-service-api` (amounts as `{value: "decimal string", asset}`). Errors as the standard's problem response with `CSW-VEN-0001` (unsupported pair), `CSW-VEN-0002` (unknown Asset), `CSW-VEN-0003` (Venue unavailable, 503). `venue-service-client` exposes `VenueClient.quote(send, receive)` returning a sealed `QuoteResult` (`Quoted(VenueQuoteResponse)` or `VenueUnavailable`), sending the configured service token.

### Persistence
The service gets its own MySQL schema and Flyway with no table yet: nothing in this change needs to be stored. The first table arrives with #23. If the standard's `FullContextIntegrationTest` or Flyway refuses an empty location, keep the `.gitkeep` as exchange-service does.

### Tests
- Unit: `CryptoAmount`, `Pair`, quote assembly (inversion, rounding, halted market), signature maker, mappers.
- Integration: Binance adapter against the shared WireMock holder (ADR-0016); controller with MockMvc, including the token checks; `ArchitectureTest` and crypto-swap rules.
- Business: one flow per main path through `venue-service-client` on a random port: quote for all 12 pairs, Venue down, no token.

## Risks / Trade-offs

- [Binance fee endpoints need a real key even for reads] → credentials from environment only; tests use WireMock; the vendor sandbox check is #47.
- [A quote calls Binance up to four times] → acceptable for v1 traffic; caching is a later, measured change.
- [Endpoint shapes recalled, not verified while proposing] → task 4.1 confirms them before the adapter is written.
- [Three services each scaffold their own copy of the build] → accepted by ADR-0008 / ADR-0010; extract later if it hurts.

## Open Questions

**Blocking, needs a human decision before apply: how does venue-service admit exchange-service to its internal route?** ADR-0015 says what admits one service to another's internal API "is decided by the first ticket that adds such a route, and recorded in its own ADR", and the Architecture Standard's crypto-swap departures say the same. This ticket, #10 (custody-service) and #11 (compliance-service) are the first such routes, so the answer governs all three. Options:

1. **A static shared bearer token per calling service** (recommended): venue-service reads the accepted token(s) from an environment variable (e.g. `VENUE_SERVICE_TOKENS`, one per caller so a caller can be rotated alone) and compares in constant time; exchange-service's client sends `Authorization: Bearer <token>` read from its own environment. Fits ADR-0015 (no identity provider, secrets from environment), Spring Security not needed, simplest to test.
2. **HMAC-signed requests** with a shared secret per caller (timestamp + body signature): resists replay if the network is observed, but more code in every client and server.
3. **Network isolation only, no token** (mTLS or private network): contradicts the issue's "token-protected" and moves the control to deployment, which v1 has not decided.

Whichever is chosen is recorded in one ADR on main before this change, #10 or #11 is applied. Options 1 and 2 leave the token-protected scenarios in `specs/venue-quote/spec.md` as written; option 3 would replace them.
