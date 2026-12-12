## MODIFIED Requirements

### Requirement: Screening a Recipient Address returns only a decision
compliance-service SHALL offer an internal call, under `/internal/v1/` (ADR-0017), that takes a reference, an Exchange ID, an Asset and an address (a Recipient Address, or a Refund Address under the same rules), screens the address on that Asset's network, and answers with the Exchange ID and one decision: proceed, hold or refuse. The answer SHALL NOT carry the vendor's result, score or name.

#### Scenario: Clear address
- **WHEN** a caller screens a Recipient Address that the vendor reports clean
- **THEN** the answer is 200 with the Exchange ID and the decision proceed

#### Scenario: Flagged address
- **WHEN** a caller screens a Recipient Address that the vendor flags
- **THEN** the answer is 200 with the decision refuse, under the default Compliance policy

#### Scenario: Vendor unavailable
- **WHEN** a caller screens a Recipient Address and the vendor does not answer usably
- **THEN** the answer is 200 with the decision refuse, under the default Compliance policy

#### Scenario: Vendor too slow
- **WHEN** a caller screens a Recipient Address through `compliance-service-client` and the vendor does not answer within its timeouts
- **THEN** the caller gets 200 with the decision refuse before the client's own read timeout, under the default Compliance policy

#### Scenario: Vendor refuses our configuration
- **WHEN** a caller screens a Recipient Address and the vendor answers a 4xx other than 429 or 418, such as 401 or 403 for our API key (ADR-0019)
- **THEN** the answer is 500 with error code `CSW-CMP-0007` and the message "Internal Server Error", naming no vendor and carrying no vendor text; nothing is recorded; and the vendor's status, with its body when the HTTP client gives one, is logged at ERROR without the API key

#### Scenario: Invalid request
- **WHEN** a caller sends no reference, a reference longer than 128 characters, no Exchange ID, an unknown Asset, a blank address, or an address not shaped as an address on the Asset's network (such as an Ethereum address for BTC, `not-an-address`, or an address with surrounding spaces)
- **THEN** the answer is 400 with error code `CSW-CMP-0001` and a link to that code's documentation, and no screening is made or recorded

### Requirement: A repeated screening returns the recorded decision
An address screening under a reference already screened with a clear or flagged result for the same Exchange ID, Asset and address SHALL return the decision recorded with the first such result, without calling the vendor again, whatever unavailable results were recorded under it before or after. A reference with no clear or flagged result on record SHALL be screened again. A new reference SHALL be screened afresh, even for an Exchange ID, Asset and address screened before. Addresses SHALL be compared exactly, letter case and trailing spaces included.

#### Scenario: Creation retried
- **WHEN** a creation is retried, or a request redelivered, with the same reference, Exchange ID, Asset and address are screened twice and the first result was flagged
- **THEN** both answers are refuse, the vendor is called once, and the compliance record holds one result for them

#### Scenario: New reference for the same address
- **WHEN** an Exchange ID, Asset and address are on record with a clear result under one reference and are screened under another
- **THEN** the vendor is called again, and the answer is the decision of that new result

#### Scenario: Retry after the vendor was unavailable
- **WHEN** the vendor was unavailable for the first screening under a reference and reports the address clean on the second
- **THEN** the second answer is proceed, and the compliance record holds both results

#### Scenario: A late unavailable result does not hide a settled one
- **WHEN** a clear result is on record under a reference and an overlapping call with that reference records an unavailable result after it
- **THEN** the next screening with that reference answers with the decision recorded with the clear result, and the vendor is not called

#### Scenario: Addresses differing only in letter case
- **WHEN** a reference is on record with a clear result and is screened with that address in upper case
- **THEN** the answer is 422 with `CSW-CMP-0008`

### Requirement: Each screening result is kept in the compliance record
Every screening that returns a result SHALL be recorded in compliance-service's own database, keyed by Exchange ID, with the Asset, the address, the result, the decision and the time it was made. An address screening SHALL also be recorded with its reference, and a deposit screening with its idempotent reference, the transaction hash and the amount.

#### Scenario: Result recorded
- **WHEN** a Recipient Address is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the reference, the Asset, the address, the screening result, the decision and the time of the screening

#### Scenario: Deposit result recorded
- **WHEN** a deposit is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the reference, the Asset, the Deposit Address, the transaction hash, the amount, the screening result, the decision and the time of the screening

## ADDED Requirements

### Requirement: A reference is not reused for another address
An address screening whose reference has a clear or flagged result on record for another Exchange ID, Asset or address SHALL be answered 422 with error code `CSW-CMP-0008`, and nothing SHALL be screened or recorded.

#### Scenario: Same reference, other address
- **WHEN** a reference is on record with a clear result for one address and is screened with another address
- **THEN** the answer is 422 with `CSW-CMP-0008`, the vendor is not called, and nothing is recorded
