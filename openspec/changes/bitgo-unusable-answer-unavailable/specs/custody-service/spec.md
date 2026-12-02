# Spec Delta

## MODIFIED Requirements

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
- **THEN** the call fails with 503 and error code `CSW-CUS-0006`, a message that names no vendor and carries no vendor text, the caller may retry, and the failure is logged at ERROR (ADR-0019: an answer we cannot use is unavailable)

#### Scenario: Broken answer to a Deposit Address issue
- **WHEN** a Deposit Address is assigned and BitGo answers the address request with a body that cannot be read or without an address
- **THEN** the assignment is answered 503 with error code `CSW-CUS-0006`, and the reserved slot is released

#### Scenario: Broken answer to an address check
- **WHEN** an address is validated and BitGo answers the check with a body that cannot be read or without `isValid`
- **THEN** the validation is answered 503 with error code `CSW-CUS-0006`

#### Scenario: BitGo refuses our configuration
- **WHEN** BitGo answers any other 4xx to a request built from our configuration (token, wallet ID, coin), even with a `Retry-After` header
- **THEN** the call fails with a sanitised 500 and error code `CSW-CUS-0004`, never a 400, and BitGo's answer is logged at ERROR without the token (ADR-0019)
