# Spec Delta

## MODIFIED Requirements

### Requirement: Internal routes are admitted without a credential
custody-service SHALL admit every request under `/internal/v1/**` (ADR-0017) and under its custody vendor's webhook route `/webhooks/bitgo/**` (ADR-0012) without a credential, and SHALL refuse every other route. Both route lists SHALL be pinned by a test.

#### Scenario: Internal call without a credential
- **WHEN** a request with no `Authorization` header calls a route under `/internal/v1/`
- **THEN** it reaches the route, whether it reads or changes state

#### Scenario: Vendor webhook without a credential
- **WHEN** a request with no `Authorization` header calls a route under `/webhooks/bitgo/`
- **THEN** it reaches the route, which decides on the vendor's signature itself

#### Scenario: Path outside both lists
- **WHEN** a request on the application port calls `/actuator/health`, `/v1/guest/anything`, `/webhooks/other/anything` or `/internal/v2/anything`
- **THEN** it is refused with 403 and no handler runs

#### Scenario: Route lists widened
- **WHEN** a route is added to or removed from the public or internal list
- **THEN** the test pinning the lists fails until it is changed too
