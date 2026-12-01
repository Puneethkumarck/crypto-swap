# Proposal

## Why

Creating an Exchange needs two answers from custody-service before the Guest sees anything: whether the Recipient (and Refund) Address is valid for its Asset, and which Deposit Address the Guest should send to (#10, part of #3). custody-service does not exist yet, so neither can be asked. Assignment is the one synchronous state change between services (ADR-0010), and custody access must sit behind our own Wallet interface so the vendor can be replaced (ADR-0004).

## What Changes

- New `custody-service` build (`custody-service`, `custody-service-api`, `custody-service-client`, group `com.cryptoswap.custody`) included in the root composite build, with its own MySQL schema under Flyway, the standard's `ArchitectureTest`, the crypto-swap architecture rules, its own `Asset` and `CryptoAmount` (ADR-0013), and integration and business tests with the custody vendor stubbed by WireMock.
- Internal route to validate an address for an Asset, answering valid or refused with the reason.
- Internal route to assign a Deposit Address to an Exchange from a bounded pool per Asset, idempotent on the Exchange ID; a clean refusal when the pool is empty; an internal route reporting a pool's capacity and remaining size. A pool slot is reserved for the Exchange before the vendor is asked for an address, so the bound holds at the vendor too (ADR-0004).
- custody-service records which Exchange holds each Deposit Address.
- A `Wallet` port in the domain with a thin BitGo adapter (issue an address, verify an address); the BitGo access token is read only by custody-service from its environment.
- Spring Security in custody-service admitting `/internal/v1/**` with no credential and refusing every other route on the application port (ADR-0017), with a test pinning both route lists; the actuator (health probes, info, Prometheus) on its own management port, admitted only there (ADR-0018).
- `custody-service-client`: a client consumers inject, calling the internal routes with no `Authorization` header and reading only its base URL from configuration, and turning an unavailable custody vendor (503, `CSW-CUS-0006`) into a distinct retryable exception (ADR-0019).
- Spring Cloud OpenFeign (deferred by #4 until a ticket used it) and uuid-creator added back from the standards, with their versions in the root `gradle.properties`.

## Capabilities

### New Capabilities

- `custody-service`: the service's place in the build, its admitted routes, and the boundary that keeps custody credentials and vendor access inside it.
- `deposit-address-pool`: assigning Deposit Addresses to Exchanges from a bounded pool per Asset, idempotent on the Exchange ID, recording the holder, and reporting the pool's remaining size.
- `address-validation`: deciding whether an address is valid for an Asset and saying why one is refused.

### Modified Capabilities

None.

## Impact

- New directory `custody-service/`; one `includeBuild` line in `settings.gradle`; new properties in `gradle.properties` (`springCloudVersion`, `uuidCreatorVersion`, `custodyServiceApiBaselineVersion`); one row in the layout table of `docs/agents/harness.md`.
- The root `build.gradle`'s `verifyNoFixedTestPorts` leaves out the build output directories (`build/`, `<build>/build/`, `<build>/<module>/build/`): Spotless rewrites copies of the test sources under `build/spotless-clean/` while the scan may run, which failed `make check` with a `FileNotFoundException`. A test package named `build` is still scanned. `docs/agents/harness.md` says so in the check's row.
- New internal HTTP API consumed later by exchange-service (#8 and the creation ticket) through `custody-service-client`.
- New external dependency at run time: BitGo (through BitGo Express), configured by environment variables.
- Nothing changes in exchange-service or the website.
