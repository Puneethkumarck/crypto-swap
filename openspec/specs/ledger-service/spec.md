# ledger-service Specification

## Purpose

TBD - created by archiving change ledger-postings-and-balances. Update Purpose after archive.

## Requirements

### Requirement: ledger-service joins the root build
The root build SHALL include ledger-service as its own build, with an application module `ledger-service`, a contracts module `ledger-service-api` and a client module `ledger-service-client`, under group `com.cryptoswap.ledger`. It SHALL be checked by the standard's `ArchitectureTest`, copied verbatim, and by the crypto-swap architecture rules.

#### Scenario: Root check covers ledger-service
- **WHEN** `make check` is run at the repository root
- **THEN** ledger-service's three modules are compiled, their unit, property, architecture, integration and business tests run, and the coverage, mutation and japicmp gates apply to them

#### Scenario: Shared rules applied
- **WHEN** ledger-service has no `CryptoSwapArchitectureTest` at `com.cryptoswap.ledger`
- **THEN** `make fast` fails

### Requirement: ledger-service owns its database
ledger-service SHALL own a MySQL database that no other service reads, migrated by Flyway at start-up. The Postings, the refused requests and the outbox tables SHALL all be created by Flyway migrations.

#### Scenario: Database is migrated at start-up
- **WHEN** ledger-service starts against an empty MySQL database
- **THEN** Flyway creates the Ledger and outbox tables and reports no pending migration

### Requirement: ledger-service has its own amount types
ledger-service SHALL define its own `Asset` and `CryptoAmount` (ADR-0013) and SHALL NOT use another service's domain code (ADR-0008). The supported Assets SHALL be BTC on Bitcoin (8 decimals), ETH on Ethereum (18), USDT on Ethereum (6) and USDC on Ethereum (6).

#### Scenario: Too many decimal places
- **WHEN** a `CryptoAmount` of 0.000000001 BTC is created
- **THEN** it is refused, because BTC has 8 decimals

#### Scenario: Arithmetic across Assets
- **WHEN** an ETH amount is added to a BTC amount
- **THEN** the addition is refused

#### Scenario: Arithmetic within one Asset
- **WHEN** 0.25 BTC is subtracted from 1 BTC
- **THEN** the result is 0.75 BTC

### Requirement: Only named routes are admitted
ledger-service SHALL admit, without a credential, only the routes under `/internal/v1/**` (ADR-0017); it serves no public route of ADR-0012. Every other path on the application port, the actuator among them, SHALL be refused with 401 and the error code `CSW-LED-0002`. A test SHALL pin the list of ledger-service's own routes.

#### Scenario: Internal route answers without a credential
- **WHEN** a caller reads balances at `/internal/v1/balances` with no `Authorization` header
- **THEN** the answer is 200

#### Scenario: Path outside the internal routes
- **WHEN** a caller reads `/v1/balances`, `/internal/balances` or `/internal/v2/balances`
- **THEN** the answer is 401 with `CSW-LED-0002`

#### Scenario: Route list is pinned
- **WHEN** a controller route is added outside `/internal/v1/` or the list of routes changes
- **THEN** the route-list test fails

### Requirement: The actuator answers only on the management port
ledger-service SHALL serve health (with liveness and readiness), info and the Prometheus scrape on its management port only (ADR-0018).

#### Scenario: Health on the management port
- **WHEN** a caller reads `/actuator/health` on the management port
- **THEN** the answer is 200 with status `UP`

#### Scenario: Actuator on the application port
- **WHEN** a caller reads `/actuator/health` on the application port
- **THEN** the answer is 401 with `CSW-LED-0002`

### Requirement: Clients call internal routes with nothing extra
`ledger-service-client` SHALL call ledger-service's internal routes with no `Authorization` header and SHALL read only its base URL from configuration (`application.clients.ledger.url`). Every failure, a refused call or an unreachable service, SHALL surface as a `LedgerServiceException` carrying the HTTP status and, when the answer had one, the `ApiError`.

#### Scenario: Client reads balances
- **WHEN** a service with `application.clients.ledger.url` set reads balances through `LedgerServiceClient`
- **THEN** the request goes to `/internal/v1/balances` with no `Authorization` header

#### Scenario: Refused call
- **WHEN** ledger-service answers a client call with 400 and an `ApiError`
- **THEN** the client throws a `LedgerServiceException` with status 400 and that `ApiError`

### Requirement: The business tests run on a laptop
ledger-service SHALL have business tests that start the service on a random port (ADR-0016) against MySQL and Kafka containers, drive it by publishing Posting requests to Kafka, and read it back through `ledger-service-client` and the result topic. ledger-service calls no vendor and no other service, so the harness has no WireMock stub; it needs Docker and no credentials.

#### Scenario: Business tests on a laptop
- **WHEN** `make check` runs on a machine with Docker and no vendor or service credentials
- **THEN** ledger-service's business tests pass without reaching any network service other than their containers
