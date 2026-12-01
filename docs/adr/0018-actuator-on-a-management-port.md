# The actuator listens on its own port

ADR-0017 admits a service's public and `/internal/v1/**` routes and nothing else. The Architecture standard needs the health probes (liveness, readiness) and the Prometheus scrape to answer, and the Project Structure standard makes `/actuator/**` public. Admitting the actuator on the application port would put metrics and health detail beside the routes the ingress filters, and every service would pin a third list of paths. We would rather move the actuator off the application port, to a port the ingress never reaches.

## What this means

- **A second port**: every service sets `management.server.port` (`${MANAGEMENT_PORT:8081}` in its base `application.yml`); the actuator answers there and not on `server.port`. Exposed endpoints stay `health`, `info` and `prometheus`, with the liveness and readiness health groups enabled.
- **Admitted by port, not by path alone**: Spring Boot applies the application's `SecurityFilterChain` to the management port too. The chain admits the actuator's endpoints (`EndpointRequest.toAnyEndpoint()`) only for a request that arrived on the management port (its local port), so ADR-0017's "nothing else" holds on the application port: there `/actuator/**` is refused like any other unlisted path.
- **The deployment keeps it private**: the ingress never routes to the management port, and only the probes and the metrics scraper inside the private network reach it. How is not decided here.
- **Tests**: integration and business tests set `management.server.port: 0` (ADR-0016) and read the port from `@LocalManagementPort`. A test shows the probes and the scrape answer on the management port and are refused on the application port.

## Considered Options

- **Name the actuator paths in ADR-0017**: one port, but health detail and metrics sit on the port that carries internal routes, and each service pins another list.
- **Health only, no scrape**: smallest surface, but leaves metrics for later while the standard expects them now.

## Consequences

- This refines ADR-0017 and departs from the Project Structure standard's `public-paths: /actuator/**` under ADR-0010; that standard's crypto-swap departures list is to point here.
- exchange-service, which has no security configuration yet, moves its actuator to the management port with the first change that adds one, or sooner.
- Two ports per service in the deployment.
