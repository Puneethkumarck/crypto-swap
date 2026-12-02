# Spec Delta

## MODIFIED Requirements

### Requirement: Public routes
The creation and read routes SHALL be under `/v1/guest/**`, and the public-route test SHALL pin them (ADR-0012). The committed OpenAPI document SHALL describe them, and the website's generated client SHALL be regenerated from it. The same test SHALL pin the admitted lists, public `/v1/guest/**`, internal `/internal/v1/**` and ops `/ops/v1/**` (ADR-0017, ADR-0025), and every ops route the controllers map; the OpenAPI document SHALL describe the guest routes only.

#### Scenario: Routes pinned
- **WHEN** the route admission test lists the routes the controllers map
- **THEN** `POST /v1/guest/exchanges` and `GET /v1/guest/exchanges/{exchangeId}` are among the admitted guest routes

#### Scenario: Admitted lists pinned
- **WHEN** the route admission test reads the admitted lists
- **THEN** they are exactly `/v1/guest/**`, `/internal/v1/**` and `/ops/v1/**`, and the mapped routes are the guest routes plus `GET /ops/v1/creation-pauses`, `POST /ops/v1/creation-pauses/pause`, `POST /ops/v1/creation-pauses/resume` and `GET /ops/v1/operator-actions`

#### Scenario: Ops routes left out of the guest document
- **WHEN** the OpenAPI drift test generates the guest API's document
- **THEN** it describes no path under `/ops/`
