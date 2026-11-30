# Proposal

## Why

The composite build runs with `org.gradle.parallel=true`, and the standards fix the ports the container suites bind: 8080 for business tests (`DEFINED_PORT`) and 4444 for WireMock. Once a second service is included, its suites run at the same time as exchange-service's and one of them fails with a bind error, intermittently (#51). The owner chose random ports; this must land before the ticket that adds the second service.

## What Changes

- A new ADR-0016 records random ports for business and WireMock tests as a departure from the Testing and Project Structure standards (ADR-0010), and says how a test learns the port: `@LocalServerPort` for the service, one WireMock server per test JVM on a dynamic port whose base URL reaches the application through `@DynamicPropertySource`.
- `BusinessTest` starts the service with `RANDOM_PORT` and gives its subclasses the base URL from the injected port; `ServiceHealthBusinessTest` uses it. No test assumes 8080 or 4444.
- The `mustRunAfter` that kept `businessTest` after `integrationTest` is removed, so the two suites of a service run in parallel too.
- A new repository check, `verifyNoFixedTestPorts`, runs in `make fast` and fails when test sources or test resources fix a port (`DEFINED_PORT`, WireMock on a port number or its default, a local HTTP URL with a port number, a non-zero port setting), and checks itself against kept samples on every run.
- `docs/agents/harness.md` drops the "#51 must be settled" sentence and the fixed-port remark in Caches, and lists the new check.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-harness`: the Full check requirement allows its container suites to run at the same time, in one service and across services; a new requirement forbids fixed ports in tests and makes `make fast` enforce it.

## Impact

- `exchange-service/exchange-service`: `build.gradle`, `BusinessTest`, `ServiceHealthBusinessTest`.
- Root `build.gradle`: the new `verifyNoFixedTestPorts` task, a dependency of `fast`.
- `docs/adr/0016-*.md` (new), a pointer in ADR-0010, `docs/agents/harness.md`.
- The production port stays 8080 in the base `application.yml`; `RANDOM_PORT` overrides it in tests. The shared standards still describe the fixed ports; the ADR notes they are to be edited to point at it.
