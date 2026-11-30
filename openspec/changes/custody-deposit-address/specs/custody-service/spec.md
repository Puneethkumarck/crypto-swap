# Spec Delta

## Purpose

custody-service holds our access to the custody vendor: its place in the build, the routes it admits, and the boundary that keeps custody credentials and vendor calls inside it.

## ADDED Requirements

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
custody-service SHALL admit every request under `/internal/v1/**` without a credential and SHALL refuse every other route, since it serves no public route yet (ADR-0017). Both route lists SHALL be pinned by a test.

#### Scenario: Internal call without a credential
- **WHEN** a request with no `Authorization` header calls a route under `/internal/v1/`
- **THEN** it reaches the route, whether it reads or changes state

#### Scenario: Path outside both lists
- **WHEN** a request calls `/actuator/health`, `/v1/guest/anything` or `/internal/v2/anything`
- **THEN** it is refused with 403 and no handler runs

#### Scenario: Route lists widened
- **WHEN** a route is added to or removed from the public or internal list
- **THEN** the test pinning the lists fails until it is changed too

### Requirement: Clients call internal routes with nothing extra
`custody-service-client` SHALL call custody-service's internal routes without an `Authorization` header and SHALL read only its base URL from configuration (`application.clients.custody-service.url`).

#### Scenario: Client request
- **WHEN** a consumer calls custody-service through the client
- **THEN** the request carries no `Authorization` header and goes to the configured base URL

### Requirement: Custody access goes through the Wallet interface
Every call custody-service makes to the custody vendor SHALL go through its own Wallet interface; the BitGo adapter SHALL only translate between that interface and BitGo's API.

#### Scenario: Vendor replaced in tests
- **WHEN** the domain's assignment and validation are tested with a fake Wallet
- **THEN** they work without any BitGo type on the classpath of the domain

#### Scenario: BitGo adapter against its stub
- **WHEN** the BitGo adapter issues an address or verifies one against a WireMock stub of BitGo
- **THEN** it sends the request BitGo documents, with the access token as a bearer token, and maps the answer to the Wallet interface's types

#### Scenario: BitGo fails
- **WHEN** BitGo answers with an error or cannot be reached
- **THEN** the call fails with a sanitised 500 that names no vendor detail

### Requirement: Custody credentials stay in custody-service
The custody vendor's credentials SHALL be read only by custody-service, from its environment, and SHALL appear in no contract, client, response or log.

#### Scenario: Contracts and client hold no credential
- **WHEN** `custody-service-api` and `custody-service-client` are inspected
- **THEN** neither names a custody credential setting or field
