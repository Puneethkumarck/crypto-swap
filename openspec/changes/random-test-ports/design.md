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

**WireMock: one server per test JVM on a dynamic port.** A holder in the test fixtures starts a `WireMockServer` with `wireMockConfig().dynamicPort()` on first use and no test class stops it; the base class's static `@DynamicPropertySource` registers each stubbed base URL from it, and the base class resets stubs before each test. A static `WireMockExtension` (or `@WireMockTest`) was the first choice, but it starts a new server on a new port for each class, while Spring reuses a cached context whose properties still hold the first port; and `@WireMockTest`'s runtime info reaches only test methods. This is recorded in the ADR; no code uses it yet.

**The `mustRunAfter` goes.** Nothing else depends on the order: each suite starts its own Spring context and its own containers (Testcontainers picks host ports at random). Integration tests use the default `MOCK` web environment and start no server.

**Check: `verifyNoFixedTestPorts` in the root `build.gradle`, a dependency of `fast`.** Written like `verifyVersionPins`: a configuration-time `fileTree`, a scan in `doLast`, one `GradleException` listing `path:line: what`. ArchUnit would not see YAML files, and the shared ArchUnit rules import production classes only.
- Scanned: `.java`, `.kt`, `.groovy`, `.yml`, `.yaml`, `.properties`, `.json` under any `src/test/`, `src/integration-test/`, `src/business-test/` or `src/testFixtures/` directory of the repository, excluding `.gradle/` and `node_modules/`. Build outputs hold no such directory, so `build/` is not excluded, and a test package named `build` is scanned. Production `src/main/` is not scanned, so the production port stays allowed.
- Four rules, each with a message, held in a small `FixedTestPorts` class in `build.gradle` (a static method keeps the task free of the project for the configuration cache). Each matches a port *number* written on the line; a name (`DYNAMIC_PORT`, `WIRE_MOCK.port()`, a variable) always passes, because a name cannot be told apart from a port learned at run time:
  - `defined-port`: `DEFINED_PORT`.
  - `wiremock`: `httpPort`/`httpsPort =`, `.port(`/`.httpsPort(`, `new WireMockServer(`/`WireMockRule(`/`WireMock(`, or `configureFor(` with a number, with or without a host argument; and `new WireMockServer()` or `new WireMockServer(wireMockConfig())`, which bind WireMock's default 8080.
  - `local-url`: an HTTP URL on `localhost`, `127.0.0.1`, `0.0.0.0` or `[::1]` (any case, escaped colons included) followed by a port number, a `${VAR:n}` default, or `" + n`. Non-HTTP URLs (`jdbc:`, `PLAINTEXT://`) are not test servers and pass.
  - `setting`: a key that is `port`, ends in `.port`/`-port`/`_port` or is camel-case `…Port`, quoted or not, set by `=`, by `:` with no space before it (so a ternary passes), or as the first argument pair of `setProperty`/`registry.add`, to a non-zero number, `${VAR:n}` defaults included; and `.setPort(n)`. A `${…PORT:n}` placeholder inside a URL is not a setting. Words that end in "port" (`support`, `report`) pass. Any port, not only the service's or WireMock's: a test that needs Redis gets it from a container.
- Comments are removed before matching: block comments closed on the line, whole comment lines (`//`, `#`, `!`, `/*`, `*`), and a trailing `//`, `# ` or `/*` after whitespace outside a string literal. A line with `// fixed-port-ok: <reason>` (or `#`) is skipped, for a local port nothing binds; whether nothing binds it is a review matter.
- Scope limit: a port passed through a name or split over lines passes. The check guards against copying the standards, not against every way to fix a port.
- Self-test: on every run the task first runs the rules over `config/fixed-test-ports/violating.txt`, whose lines are `<rule> | <line>` and must each be reported by that rule, and `allowed.txt`, whose lines must not be reported. It fails naming the sample line otherwise. This keeps the deliberate violations the harness asks for, inside the task that uses them.

Alternative considered: an ArchUnit rule over `@SpringBootTest` and `@WireMockTest` attribute values. Rejected: it cannot see YAML or a URL string, and it would need a second importer over test classes in every service.

**ADR-0016** in the shape of ADR-0015: the decision, what it means (service port, WireMock, client URLs, no ordering between suites), considered options (a port per service; fixed ports with suites kept apart), consequences (departs from the Testing and Project Structure standards under ADR-0010; the standards are to be edited to point here; the check enforces it). ADR-0010 gets a closing "ADR-0016 refines this" line, as it has for ADR-0014 and ADR-0015.

## Risks / Trade-offs

- [A false positive, e.g. a test that legitimately names a port number such as Kafka's `9092` placeholder] → the placeholders in the test profiles use `supplied-by-the-container:9092`, which none of the patterns match; a genuine new case is fixed by learning the port at run time, which is the point of the rule.
- [A business test failure no longer shows a stable URL] → the URL with its port is in the test's own output; nothing outside the test needs it.
- [Removing `mustRunAfter` raises peak memory and Docker load, since two Spring contexts and two pairs of containers can run at once per service] → `make check` from scratch is run to confirm it passes; a machine that cannot cope can pass `--max-workers`.
