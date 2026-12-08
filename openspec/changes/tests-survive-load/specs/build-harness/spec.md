## ADDED Requirements

### Requirement: Tests survive a loaded machine
A test SHALL fail only for a reason in the code, not because the machine is busy. A test profile's vendor read timeout SHALL be one that only a stub slowed on purpose exceeds, and every relation a profile states between its timeouts, claims and binding back-off SHALL hold. A container SHALL be given a start-up timeout that covers a loaded machine, stated where the container is made.

#### Scenario: A normal vendor answer on a loaded machine
- **WHEN** a WireMock vendor stub with no delay answers more slowly than usual because other suites run at once
- **THEN** the call completes within the test profile's 3 s vendor read timeout (venue-service, custody-service, compliance-service)

#### Scenario: A timeout is still proved
- **WHEN** a test proves a vendor or client timeout with a stub slowed on purpose
- **THEN** the stub's delay exceeds the read timeout the test runs with, and the test sees the timeout

#### Scenario: A profile's stated relations hold
- **WHEN** venue-service's test profiles raise the Binance read timeout to 3 s
- **THEN** the `venue-order` and `withdrawal` claims (11 s) outlast two Binance calls of 2 s connect and 3 s read, and the binding's waits (16 s) outlast the claims

#### Scenario: The venue-service client test on a loaded machine
- **WHEN** `VenueServiceClientTest` runs with Gradle's default worker count on a loaded machine
- **THEN** a stub that answers without a delay is read within the test's 4 s read timeout, and the 5 s stub still times out

#### Scenario: Containers start on a loaded machine
- **WHEN** a service's Kafka or MySQL container, or exchange-service's Temporal dev server, starts while other suites start theirs
- **THEN** Testcontainers waits up to 3 minutes for it, as `STARTUP_TIMEOUT_ON_A_LOADED_MACHINE` in the service's `TestcontainersConfiguration` states
