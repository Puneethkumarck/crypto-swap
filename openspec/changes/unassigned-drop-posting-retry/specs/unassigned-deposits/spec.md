## MODIFIED Requirements

### Requirement: An operator retries a refused Posting of an unassigned deposit
`POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` SHALL take an `Idempotency-Key` (3 to 36 visible ASCII characters) and a reason. It SHALL be offered only from `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED` and `DROP_POSTING_FAILED`. In one transaction it SHALL move the deposit back to the matching `*_POSTING_TRIGGERED`, publish that Posting's request and record the operator action, then answer 200 with the deposit.

#### Scenario: Deposit Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DEPOSIT_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DEPOSIT_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_POSTING_TRIGGERED:2`, debiting `CUSTODY` 0.01 BTC and crediting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Return Posting retried
- **WHEN** an operator retries a deposit in `RETURN_POSTING_FAILED` after its first return
- **THEN** the deposit moves to `RETURN_POSTING_TRIGGERED` and the return's Posting request is published under `{key}:RETURN_POSTING_TRIGGERED:1:2`, with the entries the return's Posting has

#### Scenario: Drop Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DROP_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DROP_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_DROPPED:2`, debiting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and crediting `CUSTODY` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Retried Posting recorded
- **WHEN** ledger-service answers `POSTED` for the retried reference
- **THEN** the deposit moves to `DEPOSIT_POSTING_COMPLETED`, `RETURN_POSTING_COMPLETED` or `DROP_POSTING_COMPLETED`, and a deposit Posting recorded this way can be returned

#### Scenario: Retried Posting refused again
- **WHEN** ledger-service answers `REFUSED` for the retried reference
- **THEN** the deposit moves back to its `*_POSTING_FAILED` status with an ERROR for an operator, and the next retry is published under the next number (`…:3`)

#### Scenario: Not offered in this status
- **WHEN** an operator retries an unassigned deposit in any status other than `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED` and `DROP_POSTING_FAILED`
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
Each retry SHALL rebuild the Posting's entries from the deposit as it stands. The deposit Posting's n-th retry SHALL use `{key}:DEPOSIT_POSTING_TRIGGERED:{n+1}`. The return Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_POSTING_TRIGGERED:{attempt}:{n+1}`. The drop Posting's n-th retry SHALL use `{key}:DEPOSIT_DROPPED:{n+1}`. A Posting's first request SHALL keep its reference unchanged.

#### Scenario: Retries of the two Postings are numbered apart
- **WHEN** a deposit's Posting was retried once and its first return's Posting is then retried
- **THEN** the return Posting's retry uses `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: A later return attempt numbers its own retries
- **WHEN** the Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_POSTING_TRIGGERED:2:2`

#### Scenario: A drop numbers its retries apart from the deposit Posting's
- **WHEN** a deposit whose Posting was retried once is dropped, and its refused drop Posting is then retried
- **THEN** the drop Posting's retry uses `{key}:DEPOSIT_DROPPED:2`

#### Scenario: Result for the earlier reference
- **WHEN** after a retry, a Posting result names the reference the deposit was refused under before
- **THEN** nothing changes and the record is not dead-lettered

### Requirement: Business tests retry a refused Posting to completion
exchange-service's business tests SHALL drive a refused deposit Posting, a refused return Posting and a refused drop Posting through the retry route to completion, and SHALL show a retry refused from another status.

#### Scenario: Deposit Posting refused, retried and recorded end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, ledger-service's `REFUSED` for its Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `DEPOSIT_POSTING_COMPLETED`, and the retried Posting request is on its topic under `{key}:DEPOSIT_POSTING_TRIGGERED:2`, keyed by the Deposit Address

#### Scenario: Return Posting refused, retried and recorded end to end
- **WHEN** a business test returns a recorded deposit, publishes the return's completed result, `REFUSED` for the return's Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `RETURN_POSTING_COMPLETED`, and the retried request is on its topic under `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: Drop Posting refused, retried and recorded end to end
- **WHEN** a business test publishes a recorded deposit's drop, `REFUSED` for its drop Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `DROP_POSTING_COMPLETED`, the retried request is on its topic under `{key}:DEPOSIT_DROPPED:2`, and the operator actions read under the deposit list one `RETRY_UNASSIGNED_POSTING`

#### Scenario: Retry refused end to end
- **WHEN** a business test retries a deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** the answer is 409 with error code `CSW-EXC-0038`
