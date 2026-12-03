## ADDED Requirements

### Requirement: An unusable screening answer counts as compliance-service unavailable
When compliance-service answers the Recipient Address screening with a body that cannot be read (any 2xx or 3xx status), or with one that lacks the decision or the Exchange ID, creation SHALL treat compliance-service as unavailable and answer 503 with `CSW-EXC-0020` (ADR-0019, #115). A decision about another Exchange ID SHALL stay a sanitised 500 with `CSW-EXC-0500`, logged at ERROR.

#### Scenario: Screening answer without a decision
- **WHEN** compliance-service answers the screening 200 with the Exchange ID but no decision
- **THEN** creation answers 503 with `CSW-EXC-0020` and the message `Service Unavailable`, and no Deposit Address is asked for

#### Scenario: Screening answer that cannot be read
- **WHEN** compliance-service answers the screening 200, or a 3xx, with a body that is not JSON
- **THEN** creation answers 503 with `CSW-EXC-0020`

#### Scenario: Decision about another Exchange
- **WHEN** compliance-service answers the screening with a decision about another Exchange ID
- **THEN** creation answers a sanitised 500 with `CSW-EXC-0500` logged at ERROR, and no Deposit Address is asked for

### Requirement: The screening is retried while compliance-service is unavailable
The Recipient Address screening SHALL be tried up to three times, with the standard's read back-off, while compliance-service is unavailable (no answer, a 5xx, or an answer that cannot be used), before creation answers 503. A 4xx or a decision about another Exchange SHALL be tried once. Repeating is safe: compliance-service answers a repeated screening of an Exchange ID, Asset and address with the decision it recorded.

#### Scenario: Unavailable on every try
- **WHEN** compliance-service answers every screening 500, or 200 without a decision
- **THEN** the screening is tried three times in all, and creation answers 503 with `CSW-EXC-0020`

#### Scenario: compliance-service recovers within the retries
- **WHEN** compliance-service answers the screening 503 once and then decides proceed
- **THEN** the screening is tried twice and creation goes on with the decision proceed

#### Scenario: Refusals are not repeated
- **WHEN** compliance-service answers the screening 400, or with a decision about another Exchange
- **THEN** the screening is tried once
