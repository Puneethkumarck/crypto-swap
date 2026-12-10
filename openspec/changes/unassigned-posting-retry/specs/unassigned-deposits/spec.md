## ADDED Requirements

### Requirement: An operator retries a refused Posting of an unassigned deposit
`POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` SHALL take an `Idempotency-Key` (3 to 36 visible ASCII characters) and a reason. It SHALL be offered only from `DEPOSIT_POSTING_FAILED` and `RETURN_POSTING_FAILED`. In one transaction it SHALL move the deposit back to the matching `*_POSTING_TRIGGERED`, publish that Posting's request and record the operator action, then answer 200 with the deposit.

#### Scenario: Deposit Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DEPOSIT_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DEPOSIT_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_POSTING_TRIGGERED:2`, debiting `CUSTODY` 0.01 BTC and crediting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Return Posting retried
- **WHEN** an operator retries a deposit in `RETURN_POSTING_FAILED` after its first return
- **THEN** the deposit moves to `RETURN_POSTING_TRIGGERED` and the return's Posting request is published under `{key}:RETURN_POSTING_TRIGGERED:1:2`, with the entries the return's Posting has

#### Scenario: Retried Posting recorded
- **WHEN** ledger-service answers `POSTED` for the retried reference
- **THEN** the deposit moves to `DEPOSIT_POSTING_COMPLETED`, or to `RETURN_POSTING_COMPLETED`, and a deposit Posting recorded this way can be returned

#### Scenario: Retried Posting refused again
- **WHEN** ledger-service answers `REFUSED` for the retried reference
- **THEN** the deposit moves back to its `*_POSTING_FAILED` status with an ERROR for an operator, and the next retry is published under the next number (`…:3`)

#### Scenario: Not offered in this status
- **WHEN** an operator retries an unassigned deposit in any status other than `DEPOSIT_POSTING_FAILED` and `RETURN_POSTING_FAILED`, `DROP_POSTING_FAILED` included
- **THEN** the answer is 409 with error code `CSW-EXC-0038`, nothing is published and no operator action is recorded

#### Scenario: Unknown unassigned deposit
- **WHEN** an operator retries an ID no unassigned deposit has
- **THEN** the answer is 404 with error code `CSW-EXC-0023`

#### Scenario: Invalid retry request
- **WHEN** an operator retries without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with a reason that is missing, blank, longer than 255 characters or not well-formed Unicode
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Retry without a key
- **WHEN** the retry route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the unassigned deposit stays as it was and no Posting request is published

#### Scenario: Dropped while its Posting was refused
- **WHEN** an operator retries the deposit Posting of a deposit in `DEPOSIT_POSTING_FAILED` that custody-service has since reported dropped, and ledger-service answers `POSTED`
- **THEN** its history shows `DEPOSIT_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

### Requirement: A retried Posting is sent under a new numbered reference
Each retry SHALL rebuild the Posting's entries from the deposit as it stands. The deposit Posting's n-th retry SHALL use `{key}:DEPOSIT_POSTING_TRIGGERED:{n+1}`. The return Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_POSTING_TRIGGERED:{attempt}:{n+1}`. A Posting's first request SHALL keep its reference unchanged.

#### Scenario: Retries of the two Postings are numbered apart
- **WHEN** a deposit's Posting was retried once and its first return's Posting is then retried
- **THEN** the return Posting's retry uses `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: A later return attempt numbers its own retries
- **WHEN** the Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_POSTING_TRIGGERED:2:2`

#### Scenario: Result for the earlier reference
- **WHEN** after a retry, a Posting result names the reference the deposit was refused under before
- **THEN** nothing changes and the record is not dead-lettered

### Requirement: A Posting retry changes state once per key
A retry posted again with an `Idempotency-Key` that any earlier retry of the same deposit used, with the same reason, SHALL answer 200 with the deposit as it stands, and publish and record nothing. The same key with another reason SHALL be refused with 422 and `CSW-EXC-0018`. Two retries at once SHALL publish one request.

#### Scenario: Replayed retry
- **WHEN** an operator posts the same retry twice with the same key
- **THEN** both answers are 200, one Posting request is published and one operator action is recorded

#### Scenario: Replayed after the deposit moved on
- **WHEN** a retry is posted again with its key after its Posting was recorded
- **THEN** the answer is 200 with the deposit as it stands, and nothing is published

#### Scenario: Key reused with another reason
- **WHEN** an operator posts a retry with a key an earlier retry of this deposit used, with another reason
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

#### Scenario: Two keys at once
- **WHEN** two retries with different keys are posted for the same deposit at the same moment
- **THEN** one is applied, and the other answers 409 and publishes nothing

### Requirement: Business tests retry a refused Posting to completion
exchange-service's business tests SHALL drive a refused deposit Posting and a refused return Posting through the retry route to completion, and SHALL show a retry refused from another status.

#### Scenario: Deposit Posting refused, retried and recorded end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, ledger-service's `REFUSED` for its Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `DEPOSIT_POSTING_COMPLETED`, and the retried Posting request is on its topic under `{key}:DEPOSIT_POSTING_TRIGGERED:2`, keyed by the Deposit Address

#### Scenario: Return Posting refused, retried and recorded end to end
- **WHEN** a business test returns a recorded deposit, publishes the return's completed result, `REFUSED` for the return's Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `RETURN_POSTING_COMPLETED`, and the retried request is on its topic under `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: Retry refused end to end
- **WHEN** a business test retries a deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** the answer is 409 with error code `CSW-EXC-0038`
