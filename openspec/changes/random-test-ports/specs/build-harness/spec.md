# Spec Delta

## MODIFIED Requirements

### Requirement: Full check
`make check` SHALL run everything `make fast` runs, plus integration tests and business tests against MySQL and Kafka containers whose images match the production engine versions, the coverage, mutation and compatibility gates below, and the website's production build.

#### Scenario: Service starts against real engines
- **WHEN** `make check` runs the integration tests
- **THEN** exchange-service starts against a MySQL 8.4 container and a Kafka container and its database migrations have run

#### Scenario: Business test uses the running service
- **WHEN** `make check` runs the business tests
- **THEN** exchange-service is started as a full server on a port chosen when it starts, and a test reaches it over HTTP on that port

#### Scenario: Failing integration test
- **WHEN** an integration or business test fails
- **THEN** `make check` fails

#### Scenario: Website does not build
- **WHEN** the website's production build fails
- **THEN** `make check` fails

#### Scenario: Container suites of one service overlap
- **WHEN** `make check` runs with parallel execution
- **THEN** nothing orders a service's business tests after its integration tests, and both pass when they run at the same time

#### Scenario: Two copies of the container suites at once
- **WHEN** the integration and business tests of exchange-service run in two checkouts at the same time, with the build cache off so that both execute
- **THEN** both pass, and neither reports a port already in use

## ADDED Requirements

### Requirement: Tests bind no fixed port
No test source, test fixture or test resource of a backend build SHALL fix the port of the service under test or of a stubbed HTTP server: the service under test and each WireMock server SHALL listen on a port chosen when they start, and a test SHALL learn that port at run time. `make fast` SHALL fail on a fixed port and name the file and line. The production port in a service's base configuration is out of scope.

#### Scenario: Service started on a defined port
- **WHEN** a test starts the service on the port of its configuration (`DEFINED_PORT`)
- **THEN** `make fast` fails and names the file and line

#### Scenario: WireMock on a fixed port
- **WHEN** a test or fixture starts WireMock on a port number
- **THEN** `make fast` fails and names the file and line

#### Scenario: Fixed local URL in a test
- **WHEN** a test source or test resource names a local HTTP URL (`localhost`, `127.0.0.1`, `0.0.0.0`, `[::1]`) with a port number
- **THEN** `make fast` fails and names the file and line

#### Scenario: A local port nothing binds
- **WHEN** a test line names a local port that no test server binds, such as a CORS origin, and carries the comment `fixed-port-ok` with a reason
- **THEN** the check passes over that line

#### Scenario: The check stops detecting
- **WHEN** a change to the check means a line of its kept violating sample is no longer reported, or a line of its kept allowed sample is reported
- **THEN** `make fast` fails and names the sample line

#### Scenario: Test profile sets a port
- **WHEN** a test resource sets a port to a non-zero number
- **THEN** `make fast` fails and names the file and line

#### Scenario: Today's tests
- **WHEN** `make fast` runs on exchange-service's tests
- **THEN** the check passes, and no test source, base class or test profile names port 8080 or 4444

### Requirement: Random test ports are recorded and documented
An ADR SHALL record that business and WireMock tests use random ports, as a departure from the Testing and Project Structure standards, and why. `docs/agents/harness.md` SHALL describe the container suites as free to run in parallel, without a fixed-port precondition for adding a service.

#### Scenario: Reading the decision
- **WHEN** an agent looks in `docs/adr/` for how tests choose their ports
- **THEN** an ADR states random ports for the service under test and for WireMock, how a test learns each port, and the reason: parallel included builds, departing from the standards under ADR-0010

#### Scenario: Adding a second service
- **WHEN** an agent reads "A new service" and "Caches" in `docs/agents/harness.md`
- **THEN** neither says #51 must be settled first, and neither says the suites bind fixed ports
