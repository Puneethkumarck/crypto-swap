## MODIFIED Requirements

### Requirement: A drop after the deposit's Posting is reversed by a mirror Posting
A drop of a deposit whose Posting is recorded and whose coins have not left in a return SHALL move it to `DROP_POSTING_TRIGGERED` and publish, through the outbox in the same transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:DEPOSIT_DROPPED` and entries `DEBIT OWED_TO_UNKNOWN_SENDERS` and `CREDIT CUSTODY` for the full amount. It SHALL do so from `DEPOSIT_POSTING_COMPLETED`, `RETURN_FAILED` and `RETURN_FEE_POSTING_COMPLETED`. A drop while the deposit's Posting or a fee Posting is in flight or refused, or while a return is in flight, SHALL be recorded and SHALL publish the mirror Posting only once the deposit reaches one of those states. The original Posting SHALL never change.

#### Scenario: Dropped after its Posting
- **WHEN** a drop names a 0.01 BTC unassigned deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** it moves to `DROP_POSTING_TRIGGERED` and one Posting request is published, keyed by its Deposit Address. The request has the reference `{key}:DEPOSIT_DROPPED` and debits `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and credits `CUSTODY` 0.01 BTC

#### Scenario: Dropped after a failed return
- **WHEN** a drop names an unassigned deposit in `RETURN_FAILED`, or in `RETURN_FEE_POSTING_COMPLETED`
- **THEN** it moves to `DROP_POSTING_TRIGGERED` and the mirror Posting request is published

#### Scenario: Dropped while its Posting is in flight
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `POSTED` for its deposit Posting
- **THEN** the drop publishes nothing. On `POSTED`, its history shows `DEPOSIT_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

#### Scenario: Dropped while its Posting is in flight, and the Posting is refused
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `REFUSED`
- **THEN** it moves to `DEPOSIT_POSTING_FAILED`, and no mirror Posting request is published

#### Scenario: Dropped while a fee Posting is in flight or refused
- **WHEN** a drop names an unassigned deposit in `RETURN_FEE_POSTING_TRIGGERED` or `RETURN_FEE_POSTING_FAILED`
- **THEN** the drop is recorded and publishes nothing. Once ledger-service answers `POSTED` for the fee Posting, or for an operator's retry of it, its history shows `RETURN_FEE_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

#### Scenario: Dropped while a return is in flight, and the return fails
- **WHEN** a drop names an unassigned deposit in `RETURN_TRIGGERED`, and custody-service then reports the return `FAILED` with no network fee
- **THEN** its history shows `RETURN_FAILED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published. With a network fee, the fee Posting is requested first and the mirror Posting follows once the fee Posting is recorded

#### Scenario: Mirror Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the reference `{key}:DEPOSIT_DROPPED`
- **THEN** the deposit moves to `DROP_POSTING_COMPLETED`, or to `DROP_POSTING_FAILED` with an ERROR for an operator

#### Scenario: A reversed deposit cannot be returned
- **WHEN** an operator returns an unassigned deposit in `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

### Requirement: A failed return's network fee is recorded in the Ledger
When a return's `FAILED` result carries a network fee, the deposit SHALL move on to `RETURN_FEE_POSTING_TRIGGERED` and exchange-service SHALL publish, in that transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}` and entries `DEBIT NETWORK_FEES` and `CREDIT CUSTODY` for the fee. Its result SHALL end it as `RETURN_FEE_POSTING_COMPLETED`, which is returnable, or `RETURN_FEE_POSTING_FAILED`, which is not: a refused fee Posting SHALL be retried by an operator and recorded before the deposit can be returned again.

#### Scenario: BTC return failed after it was sent
- **WHEN** the return of a 0.01 BTC deposit fails with a network fee of 0.00004 BTC on its first attempt
- **THEN** one Posting request keyed by the Deposit Address has the reference `{key}:RETURN_FEE_POSTING_TRIGGERED:1` and debits `NETWORK_FEES` 0.00004 BTC and credits `CUSTODY` 0.00004 BTC

#### Scenario: Token return failed after it was sent
- **WHEN** the return of a 100 USDT deposit fails with a network fee of 0.002 ETH
- **THEN** the Posting request debits `NETWORK_FEES` 0.002 ETH and credits `CUSTODY` 0.002 ETH

#### Scenario: Fee Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the fee Posting's reference
- **THEN** the deposit moves to `RETURN_FEE_POSTING_COMPLETED`, and an operator can return the deposit again under `{key}:RETURN_TRIGGERED:2`; or it moves to `RETURN_FEE_POSTING_FAILED` with an ERROR for an operator, and a return order is answered 409 with error code `CSW-EXC-0024` until the fee Posting is recorded. Either way the record is not dead-lettered

#### Scenario: Return while the fee Posting is in flight
- **WHEN** an operator returns a deposit in `RETURN_FEE_POSTING_TRIGGERED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

#### Scenario: Fee Posting result of an earlier attempt
- **WHEN** a fee Posting result names an attempt the deposit no longer waits on
- **THEN** nothing changes and the record is not dead-lettered

### Requirement: An operator retries a refused Posting of an unassigned deposit
`POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` SHALL take an `Idempotency-Key` (3 to 36 visible ASCII characters) and a reason. It SHALL be offered only from `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED`, `DROP_POSTING_FAILED` and `RETURN_FEE_POSTING_FAILED`, a drop recorded since included. In one transaction it SHALL move the deposit back to the matching `*_POSTING_TRIGGERED`, publish that Posting's request and record the operator action, then answer 200 with the deposit.

#### Scenario: Deposit Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DEPOSIT_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DEPOSIT_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_POSTING_TRIGGERED:2`, debiting `CUSTODY` 0.01 BTC and crediting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Return Posting retried
- **WHEN** an operator retries a deposit in `RETURN_POSTING_FAILED` after its first return
- **THEN** the deposit moves to `RETURN_POSTING_TRIGGERED` and the return's Posting request is published under `{key}:RETURN_POSTING_TRIGGERED:1:2`, with the entries the return's Posting has

#### Scenario: Drop Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DROP_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DROP_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_DROPPED:2`, debiting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and crediting `CUSTODY` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Fee Posting retried
- **WHEN** operator `ops-alice` retries a deposit in `RETURN_FEE_POSTING_FAILED` whose first return failed with a network fee of 0.00004 BTC
- **THEN** the answer is 200 with the deposit in `RETURN_FEE_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published under `{key}:RETURN_FEE_POSTING_TRIGGERED:1:2`, debiting `NETWORK_FEES` 0.00004 BTC and crediting `CUSTODY` 0.00004 BTC, and one operator action `RETRY_UNASSIGNED_POSTING` is recorded

#### Scenario: Retried Posting recorded
- **WHEN** ledger-service answers `POSTED` for the retried reference
- **THEN** the deposit moves to `DEPOSIT_POSTING_COMPLETED`, `RETURN_POSTING_COMPLETED`, `DROP_POSTING_COMPLETED` or `RETURN_FEE_POSTING_COMPLETED`, and a deposit or fee Posting recorded this way can be returned

#### Scenario: Retried Posting refused again
- **WHEN** ledger-service answers `REFUSED` for the retried reference
- **THEN** the deposit moves back to its `*_POSTING_FAILED` status with an ERROR for an operator, and the next retry is published under the next number (`…:3`)

#### Scenario: Not offered in this status
- **WHEN** an operator retries an unassigned deposit in any status other than `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED`, `DROP_POSTING_FAILED` and `RETURN_FEE_POSTING_FAILED`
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
Each retry SHALL rebuild the Posting's entries from the deposit as it stands. The deposit Posting's n-th retry SHALL use `{key}:DEPOSIT_POSTING_TRIGGERED:{n+1}`. The return Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_POSTING_TRIGGERED:{attempt}:{n+1}`. The fee Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}:{n+1}`. The drop Posting's n-th retry SHALL use `{key}:DEPOSIT_DROPPED:{n+1}`. A Posting's first request SHALL keep its reference unchanged.

#### Scenario: Retries of the two Postings are numbered apart
- **WHEN** a deposit's Posting was retried once and its first return's Posting is then retried
- **THEN** the return Posting's retry uses `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: A later return attempt numbers its own retries
- **WHEN** the Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_POSTING_TRIGGERED:2:2`

#### Scenario: A fee numbers its retries apart from the return Posting's
- **WHEN** the fee Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_FEE_POSTING_TRIGGERED:2:2`

#### Scenario: A drop numbers its retries apart from the deposit Posting's
- **WHEN** a deposit whose Posting was retried once is dropped, and its refused drop Posting is then retried
- **THEN** the drop Posting's retry uses `{key}:DEPOSIT_DROPPED:2`

#### Scenario: Result for the earlier reference
- **WHEN** after a retry, a Posting result names the reference the deposit was refused under before
- **THEN** nothing changes and the record is not dead-lettered

## ADDED Requirements

### Requirement: Business tests retry a refused fee Posting before anything moves on
exchange-service's business tests SHALL drive an unassigned deposit's refused fee Posting through the retry route before a new return, and a drop while the fee Posting is refused to its mirror Posting.

#### Scenario: Fee Posting refused, retried, then returned again
- **WHEN** a business test returns a recorded deposit, publishes the return's `FAILED` result with a network fee, `REFUSED` for the fee Posting, a return order, an operator's retry, `POSTED` for `{key}:RETURN_FEE_POSTING_TRIGGERED:1:2` and a second return order
- **THEN** the first return order is answered 409 `CSW-EXC-0024`, and the second is accepted and publishes the transfer request under `{key}:RETURN_TRIGGERED:2`

#### Scenario: Dropped while the fee Posting is refused
- **WHEN** a business test publishes a drop of a deposit in `RETURN_FEE_POSTING_FAILED`, an operator's retry and `POSTED` for the retried fee reference
- **THEN** the mirror Posting request is on its topic under `{key}:DEPOSIT_DROPPED`, and after its `POSTED` the list shows the deposit in `DROP_POSTING_COMPLETED`
