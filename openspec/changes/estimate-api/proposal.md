# Proposal

## Why

A Guest must see what they will probably receive before sending anything (#8, parent #3, user stories 2 to 11). venue-service already answers the Venue's price, limits and fees (#7); exchange-service has no route, no domain code and no security chain yet, so nothing turns that quote into an Estimate a Guest can reach.

## What Changes

- exchange-service serves its first public routes under `/v1/guest/**` (ADR-0012), with no account, token or session: the Assets with their network, the 12 pairs, a pair's minimum and maximum, and an Estimate for an amount entered on the send side or the receive side.
- An Estimator in exchange-service's domain builds the Estimate from venue-service's quote: the Venue's price with the Venue fee, the network fee and our Margin built in. The response carries no fee or Margin line. The Margin is configuration with no default.
- The minimum is the larger of the Venue's minimum and the smallest amount whose Estimate covers the network fee; the maximum is the Venue's.
- An amount outside the minimum and maximum, with more decimal places than its Asset allows, or not a positive plain decimal is refused with its own `CSW-EXC-NNNN` code. An unavailable Venue answers 503 (ADR-0019).
- exchange-service gets its own `Asset` and `CryptoAmount` (ADR-0013), and calls venue-service through `venue-service-client`.
- exchange-service gets a deny-by-default security chain: `/v1/guest/**` and `/internal/v1/**` admitted (ADR-0012, ADR-0017), every other path refused; the actuator moves to the management port (ADR-0018). A test pins the route list.
- The public API's OpenAPI document is generated from the running routes and committed; an integration test in `make check` fails when the committed document is out of date.
- `exchange-service-client` gets a client of the guest routes, and exchange-service's business tests drive the service through it with venue-service as a WireMock stub.

## Capabilities

### New Capabilities

- `guest-estimate`: the public routes a Guest uses before creating an Exchange (Assets, pairs, limits, Estimate), how an Estimate and the limits are derived from the Venue's quote and the Margin, their errors, route admission, the generated OpenAPI document and exchange-service's business-test harness.

### Modified Capabilities

None. venue-service's `venue-quote` contract is used as it stands.

## Impact

- `exchange-service/`: all three modules. New dependencies: the Spring Cloud BOM, OpenFeign, Spring Security, `venue-service-client` (composite build), and springdoc on the integration-test classpath only. New key `application.estimate.margin` (`ESTIMATE_MARGIN`) and `application.clients.venue-service.url` (`VENUE_SERVICE_URL`).
- Root `gradle.properties`: `springdocVersion`.
- `docs/agents/harness.md`: OpenAPI drift and the public route test move to "runs today"; exchange-service's restored dependencies are listed.
- No other service changes. No database table, Kafka topic or Exchange creation yet.
