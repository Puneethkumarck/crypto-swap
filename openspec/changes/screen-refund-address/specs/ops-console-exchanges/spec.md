## MODIFIED Requirements

### Requirement: An Exchange's compliance record is read from compliance-service
`GET /ops/v1/exchanges/{exchangeId}/compliance-record` SHALL answer 200 with the Exchange's compliance record as compliance-service gives it: its address screenings (reference, which names the Recipient or Refund Address and is empty for a screening made before references, Asset, address, result, decision, time), deposit screenings (reference, Asset, Deposit Address, transaction hash, amount, result, decision, time), review decisions (idempotency key, outcome, operator, time) and KYC document links (idempotency key, document reference, operator, time), each list oldest first. exchange-service SHALL answer 404 `CSW-EXC-0019` for an unknown Exchange without calling compliance-service. Failures of compliance-service SHALL be answered as for ledger-service: no answer, a broken-off answer, a 5xx, or a body that cannot be read or lacks a required field tried at most three times and then 503 `CSW-EXC-0020`; a 4xx, or an answer about another Exchange, a sanitised 500 `CSW-EXC-0500`.

#### Scenario: Record with screenings and a review
- **WHEN** compliance-service holds a Recipient Address screening, a deposit screening, a review decision and a KYC document link for an Exchange, and an operator reads its compliance record
- **THEN** the answer is 200 with each of them

#### Scenario: Nothing on record
- **WHEN** compliance-service answers empty lists
- **THEN** the answer is 200 with empty lists

#### Scenario: Unknown Exchange
- **WHEN** an operator reads the compliance record of an Exchange ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`, and compliance-service is not called

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service answers 500, or the connection is reset, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: compliance-service refuses
- **WHEN** compliance-service answers 404
- **THEN** it is tried once, and the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: Record of another Exchange
- **WHEN** compliance-service answers with a record of another Exchange ID
- **THEN** the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: compliance-service answer that cannot be used
- **WHEN** compliance-service answers 200 with a record that lacks a list, or with a body that is not JSON, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: Compliance record without a key
- **WHEN** the compliance record route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`
