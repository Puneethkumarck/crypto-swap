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

### Requirement: Custody access goes through the Wallet interface
Every call custody-service makes to the custody vendor SHALL go through its own Wallet interface; the BitGo adapter SHALL only translate between that interface and BitGo's API.

#### Scenario: Vendor replaced in tests
- **WHEN** the domain's assignment and validation are tested with a fake Wallet
- **THEN** they work without any BitGo type on the classpath of the domain

#### Scenario: BitGo adapter against its stub
- **WHEN** the BitGo adapter issues an address or verifies one against a WireMock stub of BitGo
- **THEN** it sends the request BitGo documents, with the access token as a bearer token, and maps the answer to the Wallet interface's types

#### Scenario: BitGo unavailable
- **WHEN** BitGo times out, cannot be reached, answers 5xx, or limits or bans us (429, 418)
- **THEN** the call fails with 503 and error code `CSW-CUS-0006`, a message that names no vendor and carries no vendor text, and the caller may retry (ADR-0019)

#### Scenario: BitGo sends a broken answer
- **WHEN** BitGo answers 2xx with a body that cannot be read or lacks the field asked for, or answers 3xx
- **THEN** the call fails with a sanitised 500 and error code `CSW-CUS-0004`, not a 503, and the failure is logged at ERROR (ADR-0019)

#### Scenario: BitGo refuses our configuration
- **WHEN** BitGo answers any other 4xx to a request built from our configuration (token, wallet ID, coin), even with a `Retry-After` header
- **THEN** the call fails with a sanitised 500 and error code `CSW-CUS-0004`, never a 400, and BitGo's answer is logged at ERROR without the token (ADR-0019)
