# compliance-review Specification

## Purpose

Keeps a compliance operator's review of an Exchange on record in compliance-service, apart from the Exchange record: the review decisions (release or refund) and the references to KYC documents received by email, each with the operator who made it and when.

## Requirements

### Requirement: A review decision is recorded on an internal route
compliance-service SHALL answer `POST /internal/v1/compliance-records/{exchangeId}/review-decisions` (ADR-0017, ADR-0014) by recording, under that Exchange ID, the decision (release, refund or keep), the deposit reference when the caller gives one (the screening reference of the deposit decided, so that two decisions on one Exchange can be told apart), the operator's identity as the caller gives it, the idempotency key and the time from the service's clock, and SHALL answer 201 with the recorded decision, its deposit reference included.

#### Scenario: Release recorded
- **WHEN** a caller posts a release decision by operator `ops-alice` for an Exchange with `Idempotency-Key: review-1`
- **THEN** the answer is 201 with the Exchange ID, the key, the outcome release, no deposit reference, the operator `ops-alice` and the time of recording, and the compliance record holds that decision

#### Scenario: Refund recorded
- **WHEN** a caller posts a refund decision for an Exchange
- **THEN** the answer is 201 with the outcome refund, and the compliance record holds that decision

#### Scenario: Keep recorded for a deposit
- **WHEN** a caller posts a keep decision with the deposit reference `{exchangeId}:Xab12cd34ef:SCREENING:1`
- **THEN** the answer is 201 with the outcome keep and that deposit reference, and the compliance record holds that decision

#### Scenario: Recorded through the client
- **WHEN** exchange-service records a review decision through `compliance-service-client`
- **THEN** it gets the recorded decision back, and the request carries no `Authorization` header

### Requirement: A review decision is recorded once per idempotency key
A review decision posted again for the same Exchange with the same `Idempotency-Key`, outcome, deposit reference (or none) and operator SHALL answer 200 with the decision on record, its original time included, and SHALL record nothing new. The same key for the same Exchange with another outcome, deposit reference or operator SHALL be refused with 422 and error code `CSW-CMP-0008`, and nothing is recorded. Keys SHALL be scoped to the Exchange and compared exactly.

#### Scenario: Retried decision
- **WHEN** the same release decision is posted twice for an Exchange with the same key
- **THEN** the first answer is 201 and the second 200, both with the same decision and time, and the compliance record holds one decision

#### Scenario: Concurrent retries
- **WHEN** the same decision is posted twice at the same moment for an Exchange with the same key
- **THEN** one answer is 201 and the other 200, both with the same decision, and the compliance record holds one decision

#### Scenario: Key reused for another decision
- **WHEN** a release decision is on record under a key and a refund decision, or the same outcome by another operator, is posted for that Exchange under the same key
- **THEN** the answer is 422 with error code `CSW-CMP-0008`, and the compliance record still holds only the release decision

#### Scenario: Key reused for another deposit
- **WHEN** a refund decision with one deposit reference is on record under a key and the same refund with another deposit reference, or with none, is posted under that key
- **THEN** the answer is 422 with error code `CSW-CMP-0008`, and nothing is recorded

#### Scenario: Same key on another Exchange
- **WHEN** a decision is on record for one Exchange under a key and a decision is posted for another Exchange under the same key
- **THEN** both decisions are recorded, each under its own Exchange

#### Scenario: A second review of one Exchange
- **WHEN** a release decision is on record for an Exchange and a refund decision is posted for it under another key
- **THEN** both decisions are recorded, oldest first

### Requirement: A KYC document is linked on an internal route
compliance-service SHALL answer `POST /internal/v1/compliance-records/{exchangeId}/kyc-documents` (ADR-0017, ADR-0014) by recording, under that Exchange ID, the KYC document reference, the operator's identity as the caller gives it, the idempotency key and the time from the service's clock, and SHALL answer 201 with the recorded link. The document itself is not sent or stored.

#### Scenario: Document linked
- **WHEN** a caller links the document reference `support-mail/2026-12-01/passport.pdf` by operator `ops-alice` to an Exchange with `Idempotency-Key: kyc-1`
- **THEN** the answer is 201 with the Exchange ID, the key, the document reference, the operator and the time of linking, and the compliance record holds that link

#### Scenario: Linked through the client
- **WHEN** exchange-service links a KYC document through `compliance-service-client`
- **THEN** it gets the recorded link back, and the request carries no `Authorization` header

### Requirement: A KYC document link is recorded once per idempotency key
A link posted again for the same Exchange with the same `Idempotency-Key`, document reference and operator SHALL answer 200 with the link on record and SHALL record nothing new. The same key for the same Exchange with another document reference or operator SHALL be refused with 422 and error code `CSW-CMP-0008`, and nothing is recorded.

#### Scenario: Retried link
- **WHEN** the same link is posted twice for an Exchange with the same key
- **THEN** the first answer is 201 and the second 200, both with the same link and time, and the compliance record holds one link

#### Scenario: Key reused for another document
- **WHEN** a link is on record under a key and another document reference is posted for that Exchange under the same key
- **THEN** the answer is 422 with error code `CSW-CMP-0008`, and the compliance record still holds only the first link

### Requirement: The compliance record carries the review
The answer to `GET /internal/v1/compliance-records/{exchangeId}` SHALL also carry every review decision on record for the Exchange, with its idempotency key, outcome, deposit reference (or none), operator and time, and every KYC document link, with its idempotency key, document reference, operator and time, each list oldest first, beside the screenings.

#### Scenario: Record with a review decision and a KYC document
- **WHEN** the Recipient Address of an Exchange has been screened, an operator has recorded a release decision for it and linked a KYC document, and its compliance record is read through `compliance-service-client`
- **THEN** the answer is 200 with the Recipient Address screening, the release decision with its operator and time, and the KYC document link with its operator and time

#### Scenario: Record with a deposit's decision
- **WHEN** a keep decision with a deposit reference is on record and the compliance record is read
- **THEN** the review decision carries that deposit reference

#### Scenario: Exchange with no review
- **WHEN** the compliance record is read for an Exchange ID with no review decision or KYC document on record
- **THEN** the answer is 200 with empty lists of review decisions and KYC documents

### Requirement: Review and KYC requests are validated
compliance-service SHALL refuse with 400 and error code `CSW-CMP-0001`, recording nothing, a review decision or KYC link whose path segment is not a UUID, whose `Idempotency-Key` header is missing or is not 3 to 36 visible ASCII characters, or whose outcome is not release, refund or keep. A keep decision SHALL carry a deposit reference and a release decision SHALL NOT. Operator (at most 128 characters), deposit reference when given (at most 128) and document reference (at most 256) SHALL be present where required, not blank, not start or end with a space, and be well-formed Unicode.

#### Scenario: Missing idempotency key
- **WHEN** a review decision is posted without an `Idempotency-Key` header
- **THEN** the answer is 400 with error code `CSW-CMP-0001` naming `Idempotency-Key`, and nothing is recorded

#### Scenario: Idempotency key of the wrong length
- **WHEN** a KYC link is posted with an `Idempotency-Key` of 2 characters, or of 37
- **THEN** the answer is 400 with error code `CSW-CMP-0001`, and nothing is recorded

#### Scenario: Invalid body
- **WHEN** a review decision is posted with a blank operator, an operator of 129 characters, an operator ending in a space, no outcome, or the outcome `APPROVE`; or a KYC link with a blank document reference, one of 257 characters, or one starting with a space
- **THEN** the answer is 400 with error code `CSW-CMP-0001`, and nothing is recorded

#### Scenario: Deposit reference where it does not belong
- **WHEN** a keep decision is posted without a deposit reference, a release decision with one, or any decision with a deposit reference that is blank, of 129 characters, or ends in a space
- **THEN** the answer is 400 with error code `CSW-CMP-0001`, and nothing is recorded

#### Scenario: Text that is not well-formed Unicode
- **WHEN** a review decision is posted with an operator holding a lone UTF-16 surrogate, or a KYC link with such a document reference
- **THEN** the answer is 400 with error code `CSW-CMP-0001` saying the field must be well-formed Unicode, and nothing is recorded

#### Scenario: Not an Exchange ID
- **WHEN** a review decision or KYC link is posted with a path segment that is not a UUID
- **THEN** the answer is 400 with error code `CSW-CMP-0001`
