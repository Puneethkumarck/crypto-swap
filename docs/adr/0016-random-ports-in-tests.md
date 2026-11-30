# Tests listen on random ports

The Testing and Project Structure standards start the service under test on a fixed port (`DEFINED_PORT`, 8080) and WireMock on another (`@WireMockTest(httpPort = 4444)`, with every stubbed client URL in the test profile at `http://localhost:4444`). crypto-swap builds its services together in one composite build with parallel execution on, and Gradle offers no ordering or lock across included builds. Two services following the standards would run their container suites at the same time and bind the same ports, and one would fail with a bind error, intermittently. We would rather let every suite pick free ports than keep services apart by hand or give up parallel builds.

## What this means

- **The service under test**: business tests start it with `@SpringBootTest(webEnvironment = RANDOM_PORT)`. The test receives the port through its constructor from `@LocalServerPort` (no field injection) and builds the service URL, and the service's own client, from it. The port cannot go into a profile property: it is known only after the web server starts, after properties are bound.
- **WireMock**: a static `WireMockExtension` on a dynamic port (`WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build()`), registered with `@RegisterExtension`. A static `@DynamicPropertySource` gives each stubbed client its base URL as a supplier (`wm::baseUrl`), read once the server has started. `@WireMockTest` is not used: its runtime info reaches test methods, not the `@DynamicPropertySource` that configures the Spring context.
- **No ordering between suites**: a service's integration and business tests, and those of different services, may run at the same time. Containers already take random host ports (Testcontainers).
- **Production is unchanged**: a service's base `application.yml` keeps `server.port: 8080`. `RANDOM_PORT` overrides it in tests.
- **Enforced**: `verifyNoFixedTestPorts`, part of `make fast`, fails when a test source, fixture or test resource fixes a port (`DEFINED_PORT`, a WireMock port number, a `localhost` URL with a port, a non-zero port setting).

## Considered Options

- **A port per service** (8080, 8081, … and 4444, 4445, …): keeps the standards' shape, but every new service needs a free pair chosen and recorded, and two checkouts of the same service on one machine still collide.
- **Fixed ports, suites kept apart**: one Gradle invocation per service for the container suites, or parallel execution off for `make check`. Follows the standards, but CI time grows with each service.

## Consequences

- This departs from the Testing and Project Structure standards under ADR-0010. The standards' `BusinessTest`, WireMock and test-profile client URL sections are to be edited to point here.
- A business test or stub that copies the standard fails `make fast` until it learns its port at run time.
- Within a service, `businessTest` no longer waits for `integrationTest`, so both Spring contexts and both sets of containers can be up at once.
