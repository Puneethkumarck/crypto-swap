## MODIFIED Requirements

### Requirement: An answer is refused without the Exchange's action secret
A request with no action secret SHALL answer 400 with `CSW-EXC-0001`, and one whose secret neither hashes to the Exchange's action secret nor to one of its action tokens (action-tokens) SHALL answer 403 with `CSW-EXC-0030`, whatever its Stage, the hashes compared in constant time. A refused request SHALL change nothing and publish nothing. No answer and no log line SHALL carry the secret, a token or their hashes.

#### Scenario: Wrong action secret
- **WHEN** a request for an Exchange in Awaiting Approval carries an action secret that is not the Exchange's
- **THEN** the answer is 403 with `CSW-EXC-0030`, the Exchange is unchanged and nothing is published

#### Scenario: No action secret
- **WHEN** the request carries no action secret
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

#### Scenario: Wrong secret on an Exchange that wants no answer
- **WHEN** a request with a wrong action secret names an Exchange in Exchanging
- **THEN** the answer is 403 with `CSW-EXC-0030`, not 409

#### Scenario: Wrong secret end to end
- **WHEN** a business test answers an Exchange in Awaiting Approval with an action secret that is not the Exchange's
- **THEN** the answer is 403, the public API still answers Awaiting Approval with no answer, and no transfer request is published

#### Scenario: An action token of the Exchange
- **WHEN** a request for an Exchange in Awaiting Approval carries one of the Exchange's action tokens in place of the secret
- **THEN** the answer is recorded as with the secret
