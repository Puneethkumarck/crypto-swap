# ops-console-access Specification

## Purpose

Admits operators, and only operators, to exchange-service's Ops Console routes under `/ops/v1/**` by a per-operator key listed in configuration, and makes the operator's name the identity every operator action is recorded with (ADR-0025).

## Requirements

### Requirement: Ops Console routes require an operator's key
exchange-service SHALL serve Ops Console routes only under `/ops/v1/**`, and SHALL admit a request there only when it carries `Authorization: Bearer <key>` and the SHA-256 hash of the key matches an operator listed in configuration, compared in constant time.

#### Scenario: Valid key admitted
- **WHEN** an operator calls `GET /ops/v1/creation-pauses` with `Authorization: Bearer <their key>`
- **THEN** the answer is 200

#### Scenario: Missing key refused
- **WHEN** `GET /ops/v1/creation-pauses` is called with no `Authorization` header
- **THEN** the answer is 401 with error code `CSW-EXC-0002` and the message `The caller is not admitted`

#### Scenario: Unknown key refused
- **WHEN** `GET /ops/v1/creation-pauses` is called with a bearer key whose hash no operator has
- **THEN** the answer is 401 with the same code and message as a missing key, so the answer does not say which

#### Scenario: Malformed header refused
- **WHEN** an ops route is called with an `Authorization` header that is not `Bearer <key>`, such as `Basic …`, `Bearer` with no key, or an operator's key without the `Bearer ` prefix
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Unmapped ops path with a valid key
- **WHEN** an operator calls a path under `/ops/v1/` that no controller maps, with a valid key
- **THEN** the answer is 404 with error code `CSW-EXC-0003`

#### Scenario: Unmapped ops path without a key
- **WHEN** a path under `/ops/v1/` that no controller maps is called without a key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`, so the routes cannot be probed without a key

### Requirement: A key admits only Ops Console routes
An operator's key SHALL admit nothing outside `/ops/v1/**`: a path outside the public, internal and ops lists SHALL be refused with 401 whatever key it carries, and a guest route SHALL be answered as it is without a key.

#### Scenario: Valid key on a path outside every list
- **WHEN** an operator's valid key is sent to `/ops/v2/creation-pauses`, `/ops/creation-pauses`, `/v1/creation-pauses` or `/actuator/health` on the application port
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Key on a guest route
- **WHEN** `GET /v1/guest/assets` is called with any `Authorization` header, a valid key, an unknown key or a malformed value
- **THEN** the answer is 200, as without the header

### Requirement: The operator's name is the caller of an ops route
The name of the matched configuration entry SHALL be the operator an ops route acts as; an ops route SHALL never take the operator from the request body, a query parameter or another header.

#### Scenario: Operator from the key
- **WHEN** operator `ops-alice` pauses creation with her key
- **THEN** the recorded pause and the operator action name `ops-alice`

### Requirement: Operators are configured as name and key hash
exchange-service SHALL read its operators from `application.ops.operators`, set from the `OPS_OPERATORS` environment variable as a comma-separated list of `<name>:<sha256-hex>` entries. It SHALL refuse to start when an entry is malformed, a hash is not 64 lower-case hexadecimal characters, a name is not 1 to 64 characters of letters, digits, `.`, `_`, `-` or `@`, or a name or hash appears twice. An empty list SHALL be allowed and admits no one.

#### Scenario: Operators listed
- **WHEN** `OPS_OPERATORS` is `ops-alice:<hash-a>,ops-bob:<hash-b>`
- **THEN** both operators' keys are admitted and no other key is

#### Scenario: No operators
- **WHEN** `OPS_OPERATORS` is empty or not set
- **THEN** the service starts, and every ops route answers 401

#### Scenario: Invalid entry
- **WHEN** an entry has no `:`, a hash in upper case or of another length, an empty or too long name, or a name or hash that another entry already has
- **THEN** the service does not start, and the error names the entry's position but not its hash

### Requirement: A key is never logged
exchange-service SHALL not write an operator's key, its hash or the `Authorization` header to its logs, and SHALL not log the operator's name.

#### Scenario: Refused key
- **WHEN** an ops route refuses an unknown key
- **THEN** the log line names the error code, the method and the path, and nothing of the key

### Requirement: A new operator key can be made with one command
`make operator-key NAME=<name>` SHALL print a new key of 32 random bytes in base64url without padding, and the entry `<name>:<sha256-hex of the key>` to add to `OPS_OPERATORS`. It SHALL refuse a missing name.

#### Scenario: Key printed
- **WHEN** an operator runs `make operator-key NAME=ops-alice`
- **THEN** it prints a 43-character base64url key and `ops-alice:<64 hex characters>`, and that entry admits that key

#### Scenario: Name missing
- **WHEN** `make operator-key` runs without `NAME`
- **THEN** it fails with a message that asks for `NAME`, and prints no key
