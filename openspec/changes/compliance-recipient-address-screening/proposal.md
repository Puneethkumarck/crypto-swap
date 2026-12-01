# Proposal

## Why

Creating an Exchange (#12) must not agree to pay out to a flagged Recipient Address, and under ADR-0001 screening is our obligation. ADR-0008 puts screening, the Compliance policy and the compliance record in their own service, so exchange-service gets only a decision and never the vendor's raw result. compliance-service does not exist yet; this change creates it with its first flow (#11, part of #3).

## What Changes

- New included build `compliance-service/` with `compliance-service`, `compliance-service-api` and `compliance-service-client` modules under group `com.cryptoswap.compliance`, copied from exchange-service's skeleton, with its own MySQL database and Flyway migrations, `ArchitectureTest`, `CryptoSwapArchitectureTest` and a business-test harness that runs locally against a WireMock stub of Didit on a dynamic port (ADR-0016).
- compliance-service's own `Asset` (BTC, ETH, USDT on Ethereum, USDC on Ethereum, each with its decimals) and `CryptoAmount` (ADR-0013). Domain code is not shared with exchange-service (ADR-0008).
- A Screening interface (domain port) that screens an address on an Asset's network and returns clear, flagged or unavailable; its first adapter calls Didit's wallet screening API and is kept thin.
- A configurable Compliance policy that turns a screening result into proceed, hold or refuse. Defaults: clear proceeds, flagged is refused, unavailable is refused (fails closed).
- A compliance record in compliance-service's database: each screening result and the decision taken, keyed by Exchange ID.
- An internal HTTP call, `POST /internal/v1/screenings/recipient-address` (ADR-0017), that screens a Recipient Address for an Exchange ID and returns only the decision. The `-api` module holds its contract and `-client` a client for exchange-service. A repeated call for the same Exchange ID, Asset and address returns the decision recorded with the first clear or flagged result without screening again; while every earlier result was unavailable, it screens again.
- Spring Security admits only named routes on the application port (ADR-0017): `/internal/v1/**` with no credential; compliance-service serves no public route (ADR-0012), and every other path, `/actuator/**` included, is refused with 401. The actuator (health with liveness and readiness, info, Prometheus) answers only on its own management port (ADR-0018). A test pins the lists and shows a path outside them is refused. `compliance-service-client` reads only its base URL and sends no `Authorization` header.

## Capabilities

### New Capabilities
- `compliance-screening`: compliance-service's screening of addresses: the Screening interface and Didit adapter, the Compliance policy, the compliance record and the internal call that returns a decision, plus the service's place in the build.

### Modified Capabilities

None. compliance-service joins the root build under the existing "One build covers every included service" requirement; its own requirement for that lives in `compliance-screening`.

## Impact

- New: `compliance-service/` (three modules), one `includeBuild` line in `settings.gradle`, `complianceServiceApiBaselineVersion=`, `springCloudVersion` and `uuidCreatorVersion` in `gradle.properties`, and `API_ERROR_DOCS_URL`, `DIDIT_API_KEY` and `MANAGEMENT_PORT` (default 8081) in its environment.
- `docs/agents/harness.md`: the layout table gains compliance-service, and the build differences note the libraries it adds back.
- Dependencies: `spring-boot-starter-security` is new to the repository (version from the Spring Boot BOM), as ADR-0017 places the route rule in Spring Security. The standard's HTTP client, Spring Cloud OpenFeign, comes back with the Spring Cloud BOM (`springCloudVersion` in `gradle.properties`), with `feign-java11` for the `-client` module, and `uuid-creator` (`uuidCreatorVersion`) for ids made in the domain. Otherwise compliance-service uses the libraries exchange-service already pins (Spring Boot web, JPA, Flyway, MySQL, Kafka, WireMock, Testcontainers).
- Consumers: exchange-service's creation flow (#12) will call this through `compliance-service-client`. Deposit screening (#20) and review decisions (#37) extend the same record.
