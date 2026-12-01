# Proposal

## Why

An Estimate (#8) needs the Venue's current price for a pair, the Venue's limits, its fees and current network fees, and under ADR-0008 only venue-service may talk to the Venue and hold its credentials. venue-service does not exist yet, so nothing can answer that query (#7).

## What Changes

- Scaffold venue-service as its own Gradle build in the root composite build, with `venue-service`, `venue-service-api` and `venue-service-client` modules under `com.cryptoswap.venue`, its own MySQL database with Flyway, the standard's `ArchitectureTest`, the crypto-swap architecture rules, and the same `make fast` / `make check` gates as exchange-service.
- Give venue-service its own `Asset` (BTC, ETH, USDT on ERC-20, USDC on ERC-20, each with its decimals) and `CryptoAmount` (ADR-0013). No domain code is shared with exchange-service.
- Add the **Venue** port with one query: a quote for a pair (current price, Venue minimum and maximum, Venue fee rate, network fee of the receive Asset's withdrawal). Add its first adapter, **Binance**, kept thin and tested against a WireMock stub.
- Add an internal HTTP query on venue-service, under `/internal/v1/**` (ADR-0017), that returns that quote for any of the 12 ordered pairs, and reports an unavailable Venue as a 503 error (`CSW-VEN-NNNN`, ADR-0019), never as a price; a Venue that refuses our own configuration answers a sanitised 500. Spring Security admits `/internal/v1/**` with no credential and refuses every other route on the application port; the actuator (health with liveness and readiness, info, prometheus) answers only on its own management port (ADR-0018); a test pins the internal routes (venue-service serves no public route) and shows a path outside them is refused.
- Add the contract to `venue-service-api` and a client in `venue-service-client` that exchange-service can call; the client sends no `Authorization` header, reads only its base URL from configuration, and turns an unavailable Venue into a distinct exception the caller may retry (ADR-0019), not a price.
- Binance credentials are read from environment variables by venue-service only (ADR-0015).
- Add a business-test harness for venue-service: the service on a random port (ADR-0016), driven through `venue-service-client`, with Binance played by a WireMock stub.

## Capabilities

### New Capabilities
- `venue-quote`: venue-service's internal query for a pair's current price, Venue limits, Venue fees and network fees, the Venue port behind it, and how an unavailable Venue is reported to the caller.

### Modified Capabilities
- `build-harness`: the root build includes venue-service with its three modules, checked by the same gates as exchange-service.

## Impact

- New build `venue-service/` and a line in the root `settings.gradle`; Makefile targets and CI pick it up through the root tasks.
- New version properties, if any, in the root `gradle.properties`.
- exchange-service is not changed here; #8 consumes `venue-service-client`.
- Internal access follows ADR-0017, the management port ADR-0018, and vendor failures ADR-0019; no new ADR.
- Two ports per instance: the application port and the management port (`MANAGEMENT_PORT`, default 8081).
