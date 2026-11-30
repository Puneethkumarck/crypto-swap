# Tests listen on random ports

The Testing standard starts the service under test on a fixed port (`DEFINED_PORT`, 8080) and WireMock on another (`@WireMockTest(httpPort = 4444)`, with every stubbed client URL in the test profile at `http://localhost:4444`). The Project Structure standard points the business-test profile's own client URL at `http://localhost:8080` and runs `businessTest` after `integrationTest`. crypto-swap builds its services together in one composite build with parallel execution on, and Gradle offers no ordering or lock across included builds. Two services following the standards would run their container suites at the same time and bind the same ports, and one would fail with a bind error, intermittently. We would rather let every suite pick free ports than keep services apart by hand or give up parallel builds.

## What this means

- **The service under test**: business tests start it with `@SpringBootTest(webEnvironment = RANDOM_PORT)`. The test receives the port through its constructor from `@LocalServerPort` (no field injection) and builds the service URL, and the service's own client, from it. The port cannot go into a profile property: it is known only after the web server starts, after properties are bound.
- **WireMock**: one `WireMockServer` per test JVM, on a dynamic port (`wireMockConfig().dynamicPort()`), started on first use by a holder in the test fixtures and never stopped by a test class. The base class's static `@DynamicPropertySource` gives each stubbed client that server's base URL, and the base class resets its stubs before each test. Spring caches a test context across classes, so the server must live as long as the context: a static `WireMockExtension` or `@WireMockTest` starts a new server, on a new port, for each class, and a cached context would keep the old URL. `@WireMockTest` also gives its runtime info to test methods, not to a `@DynamicPropertySource`.
- **No ordering between suites**: a service's integration and business tests, and those of different services, may run at the same time. Containers already take random host ports (Testcontainers).
- **Production is unchanged**: a service's base `application.yml` keeps `server.port: 8080`. `RANDOM_PORT` overrides it in tests.
- **Enforced**: `verifyNoFixedTestPorts`, part of `make fast`, fails when a test source, fixture or test resource fixes a port: `DEFINED_PORT`, WireMock on a port number or on its default (8080), a local HTTP URL with a port number, or any non-zero port setting. It matches numbers written on one line, so it is a guard against copying the standards, not a proof: a port passed through a name, or split over lines, passes it. A line that names a local port nothing binds, such as a CORS origin, ends with `// fixed-port-ok: <reason>`; whether nothing binds it is a review matter.

## Considered Options

- **A port per service** (8080, 8081, … and 4444, 4445, …): keeps the standards' shape, but every new service needs a free pair chosen and recorded, and two checkouts of the same service on one machine still collide.
- **Fixed ports, suites kept apart**: one Gradle invocation per service for the container suites, or parallel execution off for `make check`. Follows the standards, but CI time grows with each service.

## Consequences

- This departs from the Testing and Project Structure standards under ADR-0010. Each standard's crypto-swap departures list points here: the Testing standard's for `BusinessTest` and WireMock, the Project Structure standard's for the business-test profile and the `businessTest` ordering.
- A business test or stub that copies the standard fails `make fast` until it learns its port at run time.
- Within a service, `businessTest` no longer waits for `integrationTest`, so both Spring contexts and both sets of containers can be up at once.
