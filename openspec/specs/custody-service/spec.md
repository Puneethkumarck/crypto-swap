# custody-service Specification

## Purpose

custody-service holds our access to the custody vendor: its place in the build, the routes it admits, and the boundary that keeps custody credentials and vendor calls inside it.

## Requirements

### Requirement: custody-service joins the root build
The repository SHALL include custody-service in the root composite build with an application module, an `-api` contracts module and a `-client` module under group `com.cryptoswap.custody`, so `make fast` and `make check` build and check it with every other service.

#### Scenario: Full check covers custody-service
- **WHEN** `make check` is run at the repository root
- **THEN** custody-service's three modules are compiled, their unit, integration and business tests run, and its coverage, mutation and compatibility gates apply

#### Scenario: Architecture rules apply
- **WHEN** a domain class of custody-service imports a JPA, web or Feign type, or a class uses `CryptoAmount` beside `Money`
- **THEN** `make fast` fails on the standard's `ArchitectureTest` or the crypto-swap architecture rules

### Requirement: custody-service owns its database
custody-service SHALL keep its records in its own MySQL database, whose schema is created and changed only by Flyway migrations shipped with the service.

#### Scenario: Schema from migrations
- **WHEN** custody-service starts against an empty MySQL database
- **THEN** Flyway creates its schema and no migration is left pending

### Requirement: custody-service has its own amount types
custody-service SHALL define its own `Asset` (BTC, ETH, USDT on ERC-20 and USDC on ERC-20, each with its network and decimals) and `CryptoAmount`, not shared with any other service (ADR-0008, ADR-0013).

#### Scenario: Too many decimals
- **WHEN** a `CryptoAmount` of 0.000000001 BTC is made
- **THEN** it is refused, because BTC has 8 decimals

#### Scenario: Arithmetic across Assets
- **WHEN** an amount in ETH is added to an amount in BTC
- **THEN** the addition is refused

### Requirement: Internal routes are admitted without a credential
custody-service SHALL admit every request under `/internal/v1/**` (ADR-0017) and under its custody vendor's webhook route `/webhooks/bitgo/**` (ADR-0012) without a credential, and SHALL refuse every other route. Both route lists SHALL be pinned by a test.

#### Scenario: Internal call without a credential
- **WHEN** a request with no `Authorization` header calls a route under `/internal/v1/`
- **THEN** it reaches the route, whether it reads or changes state

#### Scenario: Vendor webhook without a credential
- **WHEN** a request with no `Authorization` header calls a route under `/webhooks/bitgo/`
- **THEN** it reaches the route, which decides on the vendor's signature itself

#### Scenario: Path outside both lists
- **WHEN** a request on the application port calls `/actuator/health`, `/v1/guest/anything`, `/webhooks/other/anything` or `/internal/v2/anything`
- **THEN** it is refused with 403 and no handler runs

#### Scenario: Route lists widened
- **WHEN** a route is added to or removed from the public or internal list
- **THEN** the test pinning the lists fails until it is changed too

### Requirement: The actuator answers only on the management port
custody-service SHALL serve its actuator on a management port of its own (`MANAGEMENT_PORT`, default 8081), exposing `health` with the liveness and readiness groups, `info` and `prometheus`, and SHALL admit the actuator's endpoints only for requests that arrived on that port (ADR-0018).

#### Scenario: Probes and scrape on the management port
- **WHEN** the deployment's probes or metrics scraper call `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info` or `/actuator/prometheus` on the management port
- **THEN** each answers 200, and the scrape is in Prometheus format

#### Scenario: Actuator on the application port
- **WHEN** a request calls any of those paths on the application port
- **THEN** it is refused with 403

### Requirement: Clients call internal routes with nothing extra
`custody-service-client` SHALL call custody-service's internal routes without an `Authorization` header and SHALL read only its base URL from configuration (`application.clients.custody-service.url`).

#### Scenario: Client request
- **WHEN** a consumer calls custody-service through the client
- **THEN** the request carries no `Authorization` header and goes to the configured base URL

#### Scenario: Custody vendor unavailable
- **WHEN** custody-service answers a call with 503 and error code `CSW-CUS-0006`
- **THEN** the client throws `CustodyServiceUnavailableException`, distinct from other refusals, which the caller may retry

### Requirement: Custody access goes through the Wallet interface
Every call custody-service makes to the custody vendor SHALL go through its own Wallet interface; the BitGo adapter SHALL only translate between that interface and BitGo's API.

#### Scenario: Vendor replaced in tests
- **WHEN** the domain's assignment and validation are tested with a fake Wallet
- **THEN** they work without any BitGo type on the classpath of the domain

#### Scenario: BitGo adapter against its stub
- **WHEN** the BitGo adapter issues an address or verifies one against a WireMock stub of BitGo
- **THEN** it sends the request BitGo documents, with the access token as a bearer token, and maps the answer to the Wallet interface's types

#### Scenario: BitGo unavailable
- **WHEN** BitGo times out, cannot be reached, answers 5xx, or limits or bans us (429, 418)
- **THEN** the call fails with 503 and error code `CSW-CUS-0006`, a message that names no vendor and carries no vendor text, and the caller may retry (ADR-0019)

#### Scenario: BitGo sends a broken answer
- **WHEN** BitGo answers 2xx with a body that cannot be read or lacks the field asked for, or answers 3xx
- **THEN** the call fails with 503 and error code `CSW-CUS-0006`, a message that names no vendor and carries no vendor text, the caller may retry, and the failure is logged at ERROR (ADR-0019: an answer we cannot use is unavailable)

#### Scenario: Broken answer to a Deposit Address issue
- **WHEN** a Deposit Address is assigned and BitGo answers the address request with a body that cannot be read or without an address
- **THEN** the assignment is answered 503 with error code `CSW-CUS-0006`, and the reserved slot is released

#### Scenario: Broken answer to an address check
- **WHEN** an address is validated and BitGo answers the check with a body that cannot be read or without `isValid`
- **THEN** the validation is answered 503 with error code `CSW-CUS-0006`

#### Scenario: BitGo refuses our configuration
- **WHEN** BitGo answers any other 4xx to a request built from our configuration (token, wallet ID, coin), even with a `Retry-After` header
- **THEN** the call fails with a sanitised 500 and error code `CSW-CUS-0004`, never a 400, and BitGo's answer is logged at ERROR without the token (ADR-0019)

### Requirement: Custody credentials stay in custody-service
The custody vendor's credentials SHALL be read only by custody-service, from its environment, and SHALL appear in no contract, client, response or log.

#### Scenario: Contracts and client hold no credential
- **WHEN** `custody-service-api` and `custody-service-client` are inspected
- **THEN** neither names a custody credential setting or field
