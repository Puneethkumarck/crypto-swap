# Design

## Context

See proposal.md for why. Today `BusinessTest` uses `@SpringBootTest(webEnvironment = DEFINED_PORT)` with `SERVICE_URL = "http://localhost:8080"`, and `exchange-service/exchange-service/build.gradle` orders `businessTest` after `integrationTest` with `mustRunAfter`. No test uses WireMock yet; the dependency is in the test fixtures. The base `application.yml` sets `server.port: 8080`, the production port (Project Structure standard). The Testing standard prescribes `DEFINED_PORT` on 8080 and `@WireMockTest(httpPort = 4444)` with client URLs at `http://localhost:4444` in the test profile.

## Goals / Non-Goals

**Goals:**
- Business tests and future WireMock tests listen on ports chosen at start-up, so any number of suites can run together.
- A check in `make fast` stops a test from fixing a port again, since agents copy the standard, which still says 8080 and 4444.

**Non-Goals:**
- The production port: the base `application.yml` keeps `server.port: 8080`. `RANDOM_PORT` sets `server.port=0` for the test context, so the value is never bound in a test.
- A WireMock base class or stub definition: none is used yet. The ADR sets the pattern for the first ticket that needs one.
- Editing the shared standards artifacts. ADR-0016 says they are to be edited to point at it, as ADR-0015 does.

## Decisions

**`BusinessTest` takes the port through its constructor.** `@SpringBootTest(webEnvironment = RANDOM_PORT)`; the base class has `protected BusinessTest(int port)` and exposes `serviceUrl` (`http://localhost:<port>`) as a `protected final String`. A subclass declares an `@Autowired` constructor with a `@LocalServerPort int port` parameter (`org.springframework.boot.test.web.server.LocalServerPort` in Boot 4.2). A field with `@LocalServerPort` would be field injection, which the architecture rules forbid in test fixtures and which the `FullContextIntegrationTest` pattern already avoids. When the service's own client arrives, the base class builds it from that URL; a profile property cannot hold the port, because `local.server.port` is published only after the web server starts, after property binding.

**WireMock: a static `WireMockExtension` on a dynamic port.** `@RegisterExtension static WireMockExtension wm = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();` and a static `@DynamicPropertySource` that registers each stubbed base URL as `wm::baseUrl` (a supplier, read after the server starts). `@WireMockTest` without `httpPort` also picks a dynamic port, but its `WireMockRuntimeInfo` reaches only test and lifecycle methods, not a static `@DynamicPropertySource` that runs when the Spring context is built. This is recorded in the ADR; no code uses it yet.

**The `mustRunAfter` goes.** Nothing else depends on the order: each suite starts its own Spring context and its own containers (Testcontainers picks host ports at random). Integration tests use the default `MOCK` web environment and start no server.

**Check: `verifyNoFixedTestPorts` in the root `build.gradle`, a dependency of `fast`.** Written like `verifyVersionPins`: a configuration-time `fileTree`, a scan in `doLast`, one `GradleException` listing `path:line: what`. ArchUnit would not see YAML files, and the shared ArchUnit rules import production classes only.
- Scanned: `.java`, `.yml`, `.yaml`, `.properties` under any `src/test/`, `src/integration-test/`, `src/business-test/` or `src/testFixtures/` directory of the repository, excluding `build/`, `.gradle/` and `node_modules/`. Production `src/main/` is not scanned, so the production port stays allowed.
- Patterns, each with a message:
  - `DEFINED_PORT`: the service started on a fixed port.
  - `httpPort\s*=\s*[1-9]`, `httpsPort\s*=\s*[1-9]`, `\.(https?)?[pP]ort\(\s*[1-9]`, `new WireMockServer\(\s*[1-9]`: WireMock on a fixed port.
  - `(localhost|127\.0\.0\.1):[0-9]`: a local URL with a fixed port.
  - `(^|[\s.])port\s*[:=]\s*[1-9]` (case-insensitive key ending in `port`, e.g. `server.port=8080`, `port: 4444`): a test profile or property sets a port.
- Line comments (`//`, `#`) are skipped, as in `verifyVersionPins`.
- It declares no inputs, so it runs every time, like the other two repository checks; the scan takes well under a second.

Alternative considered: an ArchUnit rule over `@SpringBootTest` and `@WireMockTest` attribute values. Rejected: it cannot see YAML or a URL string, and it would need a second importer over test classes in every service.

**ADR-0016** in the shape of ADR-0015: the decision, what it means (service port, WireMock, client URLs, no ordering between suites), considered options (a port per service; fixed ports with suites kept apart), consequences (departs from the Testing and Project Structure standards under ADR-0010; the standards are to be edited to point here; the check enforces it). ADR-0010 gets a closing "ADR-0016 refines this" line, as it has for ADR-0014 and ADR-0015.

## Risks / Trade-offs

- [A false positive, e.g. a test that legitimately names a port number such as Kafka's `9092` placeholder] → the placeholders in the test profiles use `supplied-by-the-container:9092`, which none of the patterns match; a genuine new case is fixed by learning the port at run time, which is the point of the rule.
- [A business test failure no longer shows a stable URL] → the URL with its port is in the test's own output; nothing outside the test needs it.
- [Removing `mustRunAfter` raises peak memory and Docker load, since two Spring contexts and two pairs of containers can run at once per service] → `make check` from scratch is run to confirm it passes; a machine that cannot cope can pass `--max-workers`.
