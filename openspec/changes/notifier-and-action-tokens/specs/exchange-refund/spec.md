## MODIFIED Requirements

### Requirement: A Refund Address is refused without the Exchange's action secret
A request to give a Refund Address with no action secret SHALL answer 400 with `CSW-EXC-0001`, and one whose action secret neither hashes to the Exchange's action secret nor to one of its action tokens (action-tokens) SHALL answer 403 with `CSW-EXC-0030`, whatever its Stage. The hashes SHALL be compared in constant time. A refused request SHALL change nothing, publish nothing and ask custody-service nothing. No answer and no log line SHALL carry the secret, a token, their hashes or the address.

#### Scenario: Wrong action secret
- **WHEN** a request for an Exchange in Refund Pending carries an action secret that is not the Exchange's
- **THEN** the answer is 403 with `CSW-EXC-0030`, custody-service is not asked, the Exchange is unchanged and nothing is published

#### Scenario: No action secret
- **WHEN** the request carries no action secret
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

#### Scenario: Wrong secret on an Exchange that wants no address
- **WHEN** a request with a wrong action secret names an Exchange in Exchanging
- **THEN** the answer is 403 with `CSW-EXC-0030`, not 409

#### Scenario: An action token of the Exchange
- **WHEN** a request for an Exchange in Refund Pending carries one of the Exchange's action tokens in place of the secret
- **THEN** the address is checked and recorded as with the secret
