# Services reach each other's internal routes through the private network

ADR-0015 left open what admits one service to another's internal API, to be decided by the first ticket that adds such a route. venue-service (#7), custody-service (#10) and compliance-service (#11) are those tickets, and their issues call the route "token-protected". In v1 the services are reachable only on a private network; nothing on the internet can open a connection to them except through the ingress, which forwards only the public routes of ADR-0012. A token would guard against a caller already inside that network, and v1 has no such caller but our own services. We would rather keep the boundary in one place, the network, than issue, rotate and check a secret per service pair for v1.

## What this means

- **Internal routes are named**: every route one service offers another lives under `/internal/v1/**`. No other path carries a service-to-service call, and no public or operator route lives under `/internal/`.
- **The application admits them without a credential**: each service's Spring Security configuration permits `/internal/v1/**`, the public routes of ADR-0012 that it serves, and nothing else. Every other route stays deny-by-default, so operator routes (#35) are still closed until their own decision is made.
- **The list is pinned**: the test that pins a service's public routes (ADR-0012) also pins its internal ones, so adding or widening one is a visible change. A test shows that a path outside both lists is refused.
- **The deployment owns the boundary**: the ingress forwards only `/v1/guest/**` and `/webhooks/{vendor}/**`, and no service port is reachable from outside the private network. A deployment that cannot promise this must not run v1. How the deployment does it is not decided here.
- **Clients send nothing extra**: a `-client` calls `/internal/v1/**` with no `Authorization` header and reads only its base URL from configuration.

## Considered Options

- **A static bearer token per target service**, compared in constant time: guards against a caller inside the network, but adds a secret per service, its rotation, and a filter in every service, for a threat v1 does not have.
- **HMAC-signed requests**: resists replay as well, at the cost of signing code in every client and server.
- **A separate port for internal routes**: no path rule needed, but every service and its business tests run two connectors (ADR-0016).
- **Permit every non-public route**: simplest, but gives up deny-by-default, and operator routes would have to be carved back out.

## Consequences

- This refines ADR-0012 (a second, internal, set of admitted routes) and ADR-0015 (it makes the service-to-service half of its access decision). ADR-0025 makes the operator half.
- Open issues whose acceptance criteria say "token-protected" for a service-to-service call mean a route under `/internal/v1/**`.
- If a service is ever exposed to a network shared with other parties, this decision is revisited before that happens; a token can then be added in front of `/internal/**` without moving a route.
- The Architecture standard's crypto-swap departures section points here for service-to-service access.
- ADR-0018 moves the actuator to its own port, so "nothing else" holds on the application port.
