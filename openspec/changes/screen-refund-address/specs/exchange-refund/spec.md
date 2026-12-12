## ADDED Requirements

### Requirement: A Refund Address is screened before it is accepted
A Refund Address given by the Guest, set by an operator, or released by an operator from hold SHALL be screened by compliance-service on the send Asset before anything is recorded, after the request's own checks (action secret, replay, state, and custody-service's validation). The reference SHALL be `<exchangeId>:REFUND_ADDRESS:` followed by `G`, `O` or `R` (Guest, operator, release) and the first 16 hex characters of the SHA-256 of the request's idempotency key, a newline and the address, so that a replay repeats it and the same key retried with another address after a refusal is screened afresh. Any decision but proceed SHALL be answered 400 with `CSW-EXC-0048` and the message "The Refund Address cannot be used for an Exchange; give another address or contact support", and nothing SHALL be recorded on the Exchange or in the operator audit trail. A replayed request SHALL be answered as before without a new screening. compliance-service unavailable SHALL be retried and then answered 503 `CSW-EXC-0020`, with nothing recorded. An operator's refusal of a held address SHALL NOT be screened.

#### Scenario: Guest's address refused by screening
- **WHEN** a Guest gives a Refund Address with the action secret and compliance-service answers refuse or hold
- **THEN** the answer is 400 with `CSW-EXC-0048`, no Refund Address is recorded, and the Exchange keeps waiting for one

#### Scenario: Guest's address cleared
- **WHEN** a Guest gives a Refund Address and compliance-service answers proceed
- **THEN** the address is recorded as today, held or refunded

#### Scenario: Operator's address refused by screening
- **WHEN** an operator sets a Refund Address and compliance-service answers refuse or hold
- **THEN** the answer is 400 with `CSW-EXC-0048`, no Refund Address is recorded, and no operator action is in the audit trail

#### Scenario: Release refused by screening
- **WHEN** an operator releases a held Refund Address and compliance-service answers refuse or hold for it
- **THEN** the answer is 400 with `CSW-EXC-0048`, the address stays held, no refund is requested, and no operator action is in the audit trail

#### Scenario: Held address changed during the release
- **WHEN** the Guest gives another address while an operator's release of the held one is being screened
- **THEN** the release answers 409 with `CSW-EXC-0039`, and the new address is not released

#### Scenario: Refusal of a held address
- **WHEN** an operator refuses a held Refund Address
- **THEN** compliance-service is not called

#### Scenario: Same key retried with another address after a refusal
- **WHEN** screening refuses a Refund Address given with an idempotency key, and the same key is sent again with another address
- **THEN** the other address is screened under its own reference, and is accepted when screening answers proceed

#### Scenario: Replayed request
- **WHEN** a Guest gives the same Refund Address again with the same idempotency key
- **THEN** the answer is the first one, and compliance-service is not called

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service answers 503 on every try while a Guest gives a Refund Address
- **THEN** the answer is 503 with `CSW-EXC-0020`, and no Refund Address is recorded
