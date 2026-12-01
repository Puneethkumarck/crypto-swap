# venue-quote Specification

## Purpose
Lets exchange-service learn from venue-service what an Estimate needs about a pair: the Venue's current price, its limits, its fees and current network fees, without ever reaching the Venue or its credentials itself.

## Requirements

### Requirement: Quote for every supported pair
venue-service SHALL answer a quote for any ordered pair of two different Assets among BTC, ETH, USDT (ERC-20) and USDC (ERC-20), 12 pairs in all. A quote SHALL carry the Venue's current price of the pair, the Venue's minimum and maximum, the Venue's fee rate, and the current network fee of withdrawing the receive Asset.

#### Scenario: Every pair is quoted
- **WHEN** a caller asks for a quote for each of the 12 pairs while the Venue is available
- **THEN** each answer carries a positive price, a minimum below the maximum, a Venue fee rate and a network fee

#### Scenario: Pair the Venue lists inverted
- **WHEN** a caller asks for a quote for a pair the Venue lists only the other way round, such as USDT to BTC when the Venue lists BTC priced in USDT
- **THEN** the price returned is the receive amount per one unit of the send Asset, derived from the Venue's market for the opposite direction

#### Scenario: Same Asset on both sides
- **WHEN** a caller asks for a quote with the same Asset on both sides
- **THEN** the query is refused with a `CSW-VEN-NNNN` error code that says the pair is not supported

#### Scenario: Unknown Asset
- **WHEN** a caller asks for a quote naming an Asset outside the four supported Assets
- **THEN** the query is refused with a `CSW-VEN-NNNN` error code and no Venue call is made

### Requirement: Amounts are crypto amounts in their Asset
Every amount in a quote SHALL be a crypto amount tied to its Asset (ADR-0013): the minimum and maximum in the send Asset and the network fee in the receive Asset, each with no more decimal places than its Asset allows. The price and the fee rate SHALL be decimal numbers, never binary floating point.

#### Scenario: Amount fields name their Asset
- **WHEN** a quote for BTC to ETH is returned
- **THEN** the minimum and maximum are given in BTC and the network fee in ETH, each as a decimal string with its Asset

#### Scenario: Venue reports more decimals than the Asset has
- **WHEN** the Venue reports a limit or fee with more decimal places than its Asset allows
- **THEN** the amount is rounded to the Asset's decimals where it enters the domain, in the direction that keeps the Exchange inside the Venue's limits (lower limits up, upper limits down, fee up), and the quote's amounts are rounded the same way

#### Scenario: Equal amounts written with different scales
- **WHEN** two crypto amounts of the same Asset and value are written with a different number of trailing zeros
- **THEN** they are equal

### Requirement: An unavailable Venue is reported as such
When venue-service cannot get a complete, current quote from the Venue, it SHALL answer 503 with a `CSW-VEN-NNNN` error that says the Venue is unavailable (ADR-0019), never with a price, a default or a stale value, and the body SHALL name no vendor and carry no vendor text. When the Venue refuses a request built from venue-service's own configuration, venue-service SHALL answer a sanitised 500, never a 400 and never a price.

#### Scenario: Venue returns a server error
- **WHEN** the Venue answers a price, limits or fee request with a 5xx status
- **THEN** venue-service tries the request up to three times in all, and when every attempt fails the quote query answers 503 with the Venue-unavailable error code and no price

#### Scenario: Venue does not answer in time
- **WHEN** the Venue does not answer within the configured timeout
- **THEN** the quote query answers 503 with the Venue-unavailable error code and no price

#### Scenario: Venue slower than the quote budget
- **WHEN** the Venue's answers to one quote, each in time, together take longer than the quote budget (10 s by default)
- **THEN** the quote query answers 503 with the Venue-unavailable error code at the budget, before `venue-service-client`'s own read timeout, and the client raises `VenueUnavailableException`

#### Scenario: Venue gives an answer we cannot use
- **WHEN** the Venue answers a price, limits or fee request with a body that cannot be read, lacks a field venue-service needs, or holds a null where a list element is expected
- **THEN** venue-service does not try the request again, and the quote query answers 503 with the Venue-unavailable error code and no price

#### Scenario: Venue has the market halted
- **WHEN** the Venue reports the pair's market as not trading
- **THEN** the quote query answers 503 with the Venue-unavailable error code and no price

#### Scenario: Venue limits our request rate
- **WHEN** the Venue answers a price, limits or fee request with 429 or 418, with or without a `Retry-After` header
- **THEN** venue-service does not try the request again at once, and the quote query answers 503 with the Venue-unavailable error code and no price

#### Scenario: Venue refuses our request
- **WHEN** the Venue answers a price, limits or fee request with a 4xx status other than 429 or 418, such as 401 for a key it does not accept, with or without a `Retry-After` header
- **THEN** venue-service does not try the request again, logs the Venue's answer at ERROR, and the quote query answers 500 with the unexpected-error code, the reason phrase as its message and no price

### Requirement: The query is an internal route
The quote query SHALL be served under `/internal/v1/**` and admitted with no credential (ADR-0017). venue-service SHALL serve no public route, SHALL map under `/internal/v1/**` only its pinned internal list, and SHALL refuse on its application port every path outside `/internal/v1/**`, the actuator included. The actuator SHALL answer only on the management port (ADR-0018).

#### Scenario: Query without a credential
- **WHEN** a caller asks for a quote on `/internal/v1/quotes` with no `Authorization` header while the Venue is available
- **THEN** the quote is returned

#### Scenario: Routes are pinned
- **WHEN** the route-pin test lists every path venue-service maps
- **THEN** the controller paths are exactly the pinned internal list, all under `/internal/v1/`, plus Spring's own `/error` page, which is refused like any other path outside the list

#### Scenario: Any other route
- **WHEN** a caller calls a venue-service path outside `/internal/v1/**` on the application port, mapped or not, such as `/actuator/health` or `/v1/quotes`
- **THEN** the call is refused with 403 and no Venue call is made

#### Scenario: Unmapped internal path
- **WHEN** a caller calls a path under `/internal/v1/` that is not in the pinned internal list
- **THEN** the call answers 404 with a `CSW-VEN-NNNN` error code and no Venue call is made

#### Scenario: Probes and scrape on the management port
- **WHEN** a probe or the metrics scraper calls `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` or `/actuator/prometheus` on the management port
- **THEN** it is answered with 200

#### Scenario: Actuator on the application port
- **WHEN** a caller calls `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` or `/actuator/prometheus` on the application port
- **THEN** the call is refused with 403

#### Scenario: Internal route on the management port
- **WHEN** a caller calls `/internal/v1/quotes` on the management port
- **THEN** no quote is returned and no Venue call is made

### Requirement: exchange-service queries through the client module
`venue-service-client` SHALL let a caller ask for a quote by pair and get back the quote, or raise a distinct `VenueUnavailableException` that the caller may retry when venue-service reports the Venue unavailable (ADR-0019). The client SHALL keep the Venue-unavailable code as its own constant. The client SHALL send no `Authorization` header, SHALL read only its base URL from configuration, and SHALL never turn an unavailable Venue into a price.

#### Scenario: Quote through the client
- **WHEN** a caller uses the client to ask for a quote while the Venue is available
- **THEN** it receives the quote with all its fields

#### Scenario: Client sends no credential
- **WHEN** a caller uses the client to ask for a quote
- **THEN** the request goes to `/internal/v1/quotes` and carries no `Authorization` header

#### Scenario: Unavailable Venue through the client
- **WHEN** a caller uses the client to ask for a quote while the Venue is unavailable, whether or not the 503 carries a `Retry-After` header
- **THEN** the client raises `VenueUnavailableException`, which is not a `VenueServiceException`, and returns no quote

#### Scenario: An answer that is not a quote
- **WHEN** venue-service, or anything in front of it, answers the client with an error other than the Venue-unavailable 503, with a 200 whose body is not a complete quote (a field missing, or an amount without its value or Asset), or not at all
- **THEN** the client raises a `VenueServiceException` and returns no quote

#### Scenario: Client timeouts
- **WHEN** a consuming service sets no timeout for the client
- **THEN** the client connects within 2 s and reads within 13 s, past venue-service's 10 s quote budget and the second Tomcat may take to notice it

#### Scenario: Base URL with a path
- **WHEN** the client's base URL carries a path, such as `http://gateway/venue`
- **THEN** the request goes to `/internal/v1/quotes` under that path

### Requirement: All Venue access goes through the Venue port
venue-service's domain and application code SHALL reach the Venue only through the Venue port. The Binance adapter SHALL only translate between the port and Binance's API, holding no business rule, and SHALL be tested against a WireMock stub of Binance.

#### Scenario: Binance adapter against a stub
- **WHEN** the Binance adapter's integration test runs
- **THEN** it calls a WireMock stub of Binance on a random port and asserts the requests made and the quote parts returned, including signed requests

#### Scenario: Domain reaches the adapter
- **WHEN** a domain or application class references the Binance adapter's package or an HTTP client type (`java.net.http`, Spring's `RestClient` or HTTP client packages, HTTP interface clients, OpenFeign)
- **THEN** `make fast` fails

### Requirement: Venue credentials stay in venue-service
The Binance API key and secret SHALL be read by venue-service from environment variables (ADR-0015) and SHALL appear in no other service, no `-api` or `-client` module, no response and no log line.

#### Scenario: Credentials not in the contract
- **WHEN** the `venue-service-api` and `venue-service-client` modules are built
- **THEN** neither declares a property, field or configuration key for the Venue's credentials

#### Scenario: Signed request
- **WHEN** venue-service calls a Binance endpoint that needs a signature
- **THEN** the request carries the API key header and an HMAC-SHA256 signature made from the configured secret, and the secret is not sent

### Requirement: venue-service owns its data and domain types
venue-service SHALL have its own MySQL database, migrated by Flyway, that no other service reads, and its own `Asset` and `CryptoAmount` types, with no dependency on another service's domain code (ADR-0008, ADR-0013).

#### Scenario: Database migrated on start
- **WHEN** venue-service starts against an empty MySQL database
- **THEN** Flyway migrates it and the service reports healthy

#### Scenario: No foreign domain code
- **WHEN** venue-service's modules are built
- **THEN** none depends on an exchange-service module, and `Asset` and `CryptoAmount` are classes under `com.cryptoswap.venue`

### Requirement: Business tests run locally with Binance stubbed
venue-service SHALL have a business-test suite that starts the service on a random port and drives it through `venue-service-client`, with Binance played by a WireMock stub, so it runs on a developer machine with Docker and no Venue credentials.

#### Scenario: Business tests without credentials
- **WHEN** `make check` runs on a machine with Docker and no Binance credentials
- **THEN** venue-service's business tests run against the WireMock stub and pass
