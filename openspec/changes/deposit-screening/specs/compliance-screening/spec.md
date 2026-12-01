# Spec Delta

## MODIFIED Requirements

### Requirement: The Screening interface returns clear, flagged or unavailable
compliance-service's Screening interface SHALL screen an address on an Asset's network, and a deposit transaction on an Asset's network, and return exactly one of clear, flagged or unavailable. What a result means for the Exchange SHALL be decided by the Compliance policy, not by the vendor adapter. An unavailable vendor SHALL give the result unavailable, not an error (ADR-0019).

#### Scenario: Vendor unavailable is a result
- **WHEN** the vendor times out, cannot be reached, answers 5xx, limits or bans us (429 or 418), or returns a body that cannot be read
- **THEN** the Screening interface returns unavailable and raises no error to the caller

#### Scenario: Deposit transaction screened
- **WHEN** a deposit transaction is screened
- **THEN** the Screening interface returns clear, flagged or unavailable for it

### Requirement: The Compliance policy is configurable
The Compliance policy SHALL turn each screening result into proceed, hold or refuse by configuration, without a code change, with one set of rules for Recipient Addresses and one for deposits. The Recipient Address defaults SHALL be: clear proceeds, flagged is refused, unavailable is refused. The deposit defaults SHALL be: clear proceeds, flagged is held, unavailable is held.

#### Scenario: Default policy
- **WHEN** the service runs with no policy configuration
- **THEN** for a Recipient Address clear gives proceed, flagged gives refuse and unavailable gives refuse, and for a deposit clear gives proceed, flagged gives hold and unavailable gives hold

#### Scenario: Flagged held instead of refused
- **WHEN** the policy is configured to hold a flagged Recipient Address
- **THEN** a flagged Recipient Address gives the decision hold

#### Scenario: Deposit rules configured on their own
- **WHEN** the deposit rules are configured to refuse a flagged deposit
- **THEN** a flagged deposit gives refuse, and the Recipient Address rules are unchanged

### Requirement: Each screening result is kept in the compliance record
Every screening that returns a result SHALL be recorded in compliance-service's own database, keyed by Exchange ID, with the Asset, the address, the result, the decision and the time it was made. A deposit screening SHALL also be recorded with its idempotent reference, the transaction hash and the amount.

#### Scenario: Result recorded
- **WHEN** a Recipient Address is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the Asset, the address, the screening result, the decision and the time of the screening

#### Scenario: Deposit result recorded
- **WHEN** a deposit is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the reference, the Asset, the Deposit Address, the transaction hash, the amount, the screening result, the decision and the time of the screening

## ADDED Requirements

### Requirement: The compliance record is read on an internal route
compliance-service SHALL answer `GET /internal/v1/compliance-records/{exchangeId}` (ADR-0017) with the Exchange ID and every Recipient Address and deposit screening on record for it, oldest first, each with its Asset, address, result, decision and time, and for a deposit its reference, transaction hash and amount. It SHALL NOT carry the vendor's raw answer, score or name. `compliance-service-client` SHALL offer this read.

#### Scenario: Record with both kinds of screening
- **WHEN** an Exchange's Recipient Address and a deposit have been screened and its compliance record is read through `compliance-service-client`
- **THEN** the answer is 200 with both screenings, each with its result and decision

#### Scenario: Exchange with nothing on record
- **WHEN** the compliance record is read for an Exchange ID with no screening on record
- **THEN** the answer is 200 with empty lists

#### Scenario: Not an Exchange ID
- **WHEN** the compliance record is read with a path segment that is not a UUID
- **THEN** the answer is 400 with error code `CSW-CMP-0001`

### Requirement: The Didit adapter screens a deposit transaction
The Didit adapter SHALL submit a deposit to Didit's transaction API as an inbound crypto deposit, under a new transaction id for each call, and SHALL return clear or flagged only when Didit's transaction screening has completed with a severity Didit lists; otherwise unavailable. A 4xx caused by our configuration SHALL raise an error (ADR-0019).

#### Scenario: High severity transaction
- **WHEN** Didit completes the transaction screening with severity HIGH or CRITICAL
- **THEN** the adapter returns flagged

#### Scenario: Low severity transaction
- **WHEN** Didit completes the transaction screening with severity UNKNOWN, LOW or MEDIUM and leaves the transaction APPROVED
- **THEN** the adapter returns clear

#### Scenario: Transaction not approved
- **WHEN** Didit completes the transaction screening with a listed severity and the transaction's status is DECLINED, IN_REVIEW or AWAITING_USER
- **THEN** the adapter returns flagged

#### Scenario: Several transaction screenings
- **WHEN** Didit answers with more than one transaction screening result
- **THEN** a flag from any completed one decides; otherwise every one of them must have completed with a listed severity

#### Scenario: Flag known before screening finishes
- **WHEN** Didit declines the transaction, or one completed screening has a flagged severity, while another screening is still pending
- **THEN** the adapter returns flagged

#### Scenario: Screening not finished
- **WHEN** Didit answers with no transaction status, no transaction screening result, or one whose status is not COMPLETED (such as PENDING, ERROR or FAILED), or with a severity it does not list
- **THEN** the adapter returns unavailable

#### Scenario: Didit unavailable for a deposit
- **WHEN** Didit times out, cannot be reached, or answers 5xx, 429 or 418 to a deposit screening
- **THEN** the adapter returns unavailable

#### Scenario: Didit refuses our deposit request
- **WHEN** Didit answers 400, 401, 403, 404, 409 or 422 to a deposit screening
- **THEN** the adapter raises an error, logs Didit's status at ERROR without the API key, and returns no result

#### Scenario: Deposit request sent
- **WHEN** a USDT deposit is screened
- **THEN** Didit receives an inbound crypto transaction with the hash as `payment_reference_id`, the Deposit Address as the subject's wallet, currency USDT, chain ETH, the amount as a decimal string, and the configured API key in the `x-api-key` header
