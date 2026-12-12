# write-offs Specification

## Purpose

TBD - created by archiving change ledger-losses-write-offs. Update Purpose after archive.

## Requirements

### Requirement: A loss is recorded as a pending write-off
exchange-service SHALL record a write-off as pending, apart from any Exchange or unassigned deposit. The write-off SHALL carry:
- its own ID;
- an Exchange ID, a Deposit Address, or both;
- the Asset and a positive amount;
- the reason, at most 255 characters;
- its origin, a reference to what caused it, at most 128 characters;
- the Posting it will make: a `LOSSES` debit and a credit of the same amount to one other account.

Nothing SHALL be posted when a write-off is recorded. Recording SHALL log the write-off at ERROR, with its ID, subject, Asset, amount and origin, for an operator to approve or reject. The origin SHALL be unique: recording a write-off for an origin already recorded SHALL change nothing and answer the write-off recorded first. A write-off with neither an Exchange ID nor a Deposit Address, an amount that is not positive, or `LOSSES` as the credited account SHALL be refused.

#### Scenario: Pending write-off recorded
- **WHEN** a write-off of 0.01 BTC is recorded for an Exchange, crediting `CUSTODY`, with reason `Deposit dropped after its return was sent` and origin `{exchangeId}:X0123456789:DROPPED`
- **THEN** it is kept in `PENDING` with that Exchange ID, Asset, amount, reason and origin, and the entries `LOSSES` debit 0.01 BTC and `CUSTODY` credit 0.01 BTC. No Posting request is published, and an ERROR line names the write-off's ID, its Exchange, Asset, amount and origin

#### Scenario: Write-off for a deposit no Exchange holds
- **WHEN** a write-off is recorded with a Deposit Address and no Exchange ID
- **THEN** it is kept in `PENDING` with that Deposit Address and no Exchange ID

#### Scenario: Same origin recorded twice
- **WHEN** a write-off is recorded twice for one origin
- **THEN** one write-off exists, and the second recording answers it unchanged and logs no second ERROR

#### Scenario: Write-off that cannot be posted
- **WHEN** a write-off is recorded with neither an Exchange ID nor a Deposit Address, with an amount of zero or less, or crediting `LOSSES`
- **THEN** it is refused and nothing is kept

### Requirement: An operator approves a pending write-off
`POST /ops/v1/write-offs/{writeOffId}/approval` SHALL take an operator's `Idempotency-Key` (3 to 36 visible ASCII characters) and a reason. It SHALL approve only a write-off in `PENDING`. In one transaction it SHALL:
- move the write-off to `POSTING_TRIGGERED`;
- publish its Posting request through the outbox, carrying its Exchange ID and Deposit Address (each when it has one), keyed by the Exchange ID or, with none, the Deposit Address, under reference `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`, with the write-off's reason as the description and its entries;
- record the operator action.

It SHALL then answer 200 with the write-off.

#### Scenario: Write-off approved
- **WHEN** operator `ops-alice` approves a `PENDING` write-off of 0.01 BTC for an Exchange, crediting `CUSTODY`, with reason `Checked against custody`
- **THEN** the answer is 200 with the write-off in `POSTING_TRIGGERED`, and one Posting request keyed by the Exchange ID is published. It carries reference `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED` and the entries `LOSSES` debit 0.01 BTC and `CUSTODY` credit 0.01 BTC. One operator action `APPROVE_WRITE_OFF` by `ops-alice` is recorded against subject type `WRITE_OFF` and the write-off's ID, with that reason

#### Scenario: Write-off of a deposit no Exchange holds approved
- **WHEN** an operator approves a `PENDING` write-off with a Deposit Address and no Exchange ID
- **THEN** its Posting request carries that Deposit Address and no Exchange ID, and is keyed by the Deposit Address

#### Scenario: Approved again under another key
- **WHEN** an operator approves a write-off in `POSTING_TRIGGERED`, `POSTING_COMPLETED`, `POSTING_FAILED` or `REJECTED`
- **THEN** the answer is 409 with error code `CSW-EXC-0047`, nothing is published and no operator action is recorded

#### Scenario: Unknown write-off
- **WHEN** an operator approves an ID no write-off has
- **THEN** the answer is 404 with error code `CSW-EXC-0046`

#### Scenario: Invalid approval
- **WHEN** an operator approves without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with a reason that is missing, blank, longer than 255 characters or not well-formed Unicode
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the write-off stays `PENDING` and no Posting request is published

### Requirement: An operator rejects a pending write-off
`POST /ops/v1/write-offs/{writeOffId}/rejection` SHALL take an operator's `Idempotency-Key` and a reason, as the approval does. It SHALL reject only a write-off in `PENDING`. In one transaction it SHALL move the write-off to `REJECTED` and record the operator action, publish nothing, and answer 200 with the write-off. A rejected write-off SHALL never be approved, retried or posted.

#### Scenario: Write-off rejected
- **WHEN** operator `ops-bob` rejects a `PENDING` write-off with reason `Raised in error`
- **THEN** the answer is 200 with the write-off in `REJECTED`, no Posting request is published, and one operator action `REJECT_WRITE_OFF` by `ops-bob` is recorded against subject type `WRITE_OFF` and the write-off's ID, with that reason

#### Scenario: Rejected write-off approved
- **WHEN** an operator approves a write-off in `REJECTED`
- **THEN** the answer is 409 with error code `CSW-EXC-0047` and nothing is published

#### Scenario: Rejection not offered
- **WHEN** an operator rejects a write-off in `POSTING_TRIGGERED`, `POSTING_COMPLETED`, `POSTING_FAILED` or `REJECTED`
- **THEN** the answer is 409 with error code `CSW-EXC-0047` and no operator action is recorded

#### Scenario: Unknown write-off rejected
- **WHEN** an operator rejects an ID no write-off has
- **THEN** the answer is 404 with error code `CSW-EXC-0046`

### Requirement: ledger-service's result settles the write-off's Posting
A Posting result whose reference is a write-off's SHALL be applied to that write-off, whether it carries an Exchange ID or only a Deposit Address, and never to an Exchange or an unassigned deposit. A result for the reference the write-off waits on SHALL move it to `POSTING_COMPLETED` when posted, or to `POSTING_FAILED` when refused. A refusal SHALL be logged at ERROR for an operator. A result for any other reference of the write-off, or one that arrives after it moved on, SHALL change nothing. A result for a write-off ID that does not exist, or whose Exchange ID or Deposit Address is not the write-off's, SHALL go to the dead-letter topic.

#### Scenario: Write-off posted
- **WHEN** ledger-service answers `POSTED` for `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`
- **THEN** the write-off moves to `POSTING_COMPLETED`, and no Exchange Workflow is signalled

#### Scenario: Write-off Posting refused
- **WHEN** ledger-service answers `REFUSED` for the write-off's awaited reference
- **THEN** the write-off moves to `POSTING_FAILED` and an ERROR line names the write-off and the reference

#### Scenario: Result redelivered
- **WHEN** the same `POSTED` result is consumed twice
- **THEN** the write-off moved to `POSTING_COMPLETED` once, and the second delivery changes nothing

#### Scenario: Result keyed by a Deposit Address
- **WHEN** a result for a write-off's reference carries a Deposit Address and no Exchange ID
- **THEN** it is applied to the write-off, not to an unassigned deposit

### Requirement: An operator retries a refused write-off Posting under a new numbered reference
`POST /ops/v1/write-offs/{writeOffId}/posting-retry` SHALL take an operator's `Idempotency-Key` and a reason, as the approval does. It SHALL be offered only from `POSTING_FAILED`. In one transaction it SHALL move the write-off back to `POSTING_TRIGGERED`, publish its Posting request with the same entries under the next numbered reference, and record the operator action. It SHALL then answer 200 with the write-off. The n-th retry SHALL use `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:{n+1}`, since ledger-service answers a refused reference only once (#121). The write-off SHALL then wait on that reference only.

#### Scenario: Refused Posting retried
- **WHEN** operator `ops-alice` retries a write-off in `POSTING_FAILED` whose first Posting was refused, with reason `Ledger fixed`
- **THEN** the answer is 200 with the write-off in `POSTING_TRIGGERED`. One Posting request is published under `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:2` with the write-off's entries, and one operator action `RETRY_WRITE_OFF_POSTING` by `ops-alice` is recorded against subject type `WRITE_OFF` and the write-off's ID, with that reason

#### Scenario: Retried Posting recorded
- **WHEN** ledger-service answers `POSTED` for `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:2`
- **THEN** the write-off moves to `POSTING_COMPLETED`

#### Scenario: Retried Posting refused again
- **WHEN** ledger-service answers `REFUSED` for the retried reference and the operator retries again
- **THEN** the write-off moves to `POSTING_FAILED` with an ERROR, and the next retry is published under `…:3`

#### Scenario: Late result for the earlier reference
- **WHEN** after a retry, a result names the reference the write-off was refused under before
- **THEN** nothing changes and the record is not dead-lettered

#### Scenario: Retry not offered
- **WHEN** an operator retries a write-off in `PENDING`, `POSTING_TRIGGERED`, `POSTING_COMPLETED` or `REJECTED`
- **THEN** the answer is 409 with error code `CSW-EXC-0047`, nothing is published and no operator action is recorded

### Requirement: A write-off order changes state once per key
An approval, rejection or retry posted again with an `Idempotency-Key` that an earlier order on the same write-off used, for the same action and reason, SHALL answer 200 with the write-off as it stands, and publish and record nothing. The same key for another action or reason SHALL be refused with 422 and `CSW-EXC-0018`. Two orders at once on one write-off SHALL change it once: the second answers 409 and publishes nothing.

#### Scenario: Approval replayed
- **WHEN** an operator posts the same approval twice under one key
- **THEN** both answers are 200, one Posting request is published and one operator action is recorded

#### Scenario: Approval replayed after the Posting was recorded
- **WHEN** an approval is posted again under its key after the write-off reached `POSTING_COMPLETED`
- **THEN** the answer is 200 with the write-off in `POSTING_COMPLETED`, and nothing is published

#### Scenario: Key reused for another action
- **WHEN** an operator rejects a write-off under the key of its earlier approval
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

### Requirement: Operators list write-offs
`GET /ops/v1/write-offs` SHALL answer 200 with write-offs, pending and posted alike, newest first, a page at a time: `page` from 0 to 21474836 (default 0), `size` from 1 to 100 (default 20). It SHALL read a database view. Each entry SHALL carry:
- the write-off's ID, Exchange ID and Deposit Address (each when it has one);
- the Asset and amount, reason and origin;
- the Posting's entries;
- the status and the reference it waits on or was last sent under;
- when it was recorded and when its status last changed.

#### Scenario: Pending and posted listed
- **WHEN** one write-off is `PENDING` and an older one is `POSTING_COMPLETED`, and an operator lists them
- **THEN** the answer is 200 with both, the pending one first, each with its status, entries and a total of 2

#### Scenario: Paged
- **WHEN** three write-offs are kept and an operator lists them with `size=2&page=1`
- **THEN** the answer holds the oldest one, page 1, size 2, a total of 3 entries and 2 pages

#### Scenario: Page out of bounds
- **WHEN** an operator lists with `size=0`, `size=101`, `page=-1` or `page=21474837`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: Write-off routes without a key
- **WHEN** the list, approval, rejection or retry route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: Integration tests drive a write-off through the Ops routes
exchange-service's integration tests SHALL insert pending write-offs and drive them through the Ops routes against the full context, publishing ledger-service's results to Kafka. They SHALL cover: approve and post; approve, refusal, retry and post; and reject followed by a refused approval. No exchange-service business test covers write-offs in this change: nothing here creates one, and #188's business test covers the flow end to end.

#### Scenario: Approve, refuse, retry, post
- **WHEN** a test inserts a pending write-off, approves it, publishes `REFUSED` for its reference, retries it and publishes `POSTED` for `…:2`
- **THEN** two Posting requests were published, the write-off is `POSTING_COMPLETED`, and the trail holds one `APPROVE_WRITE_OFF` and one `RETRY_WRITE_OFF_POSTING` action

### Requirement: A deposit dropped after its return went out is written off
When custody-service reports a deposit dropped and the deposit's return went out (custody-service reported the return completed), in either order, exchange-service SHALL record a pending write-off (#186) for the deposit amount in its Asset, debiting `LOSSES` and crediting `CUSTODY`, so `CUSTODY` again matches what custody holds. The handler that applies the later of the two, since the record may have left its Workflow, SHALL schedule the write-off through the outbox in the transaction that saves the record; the outbox handler SHALL then record it in a transaction of its own, so one transaction writes one aggregate and the write-off cannot be lost once the record is saved:
- for an extra deposit: for its Exchange ID, origin `{exchangeId}:X{hash}:DROPPED` (the record's reference prefix), reason `Extra deposit dropped after its return was sent`;
- for an unassigned deposit: for its Deposit Address with no Exchange ID, origin `{key}:DROPPED`, reason `Unassigned deposit dropped after its return was sent`.

Nothing SHALL be posted until an operator approves the write-off. A drop or a transfer result applied again SHALL record no second write-off. A drop after a return that was only requested, or that failed, SHALL record no write-off.

#### Scenario: Extra deposit returned, then dropped
- **WHEN** custody-service reported the return of a 0.2 ETH extra deposit completed and then reports its transfer dropped
- **THEN** one write-off is `PENDING` for the Exchange with 0.2 ETH, entries `LOSSES` debit 0.2 ETH and `CUSTODY` credit 0.2 ETH, and origin `{exchangeId}:X{hash}:DROPPED`, and no Posting request is published

#### Scenario: Extra deposit dropped, then its return completes
- **WHEN** custody-service reports an extra deposit's transfer dropped while its return is `RETURN_TRIGGERED`, and then reports the return completed
- **THEN** the same write-off is recorded when the completion is applied

#### Scenario: Unassigned deposit returned, then dropped
- **WHEN** custody-service reported the return of a 0.01 BTC unassigned deposit completed and then reports its transfer dropped
- **THEN** one write-off is `PENDING` for its Deposit Address, with no Exchange ID, 0.01 BTC, entries `LOSSES` debit and `CUSTODY` credit, and origin `{key}:DROPPED`

#### Scenario: Unassigned deposit dropped, then its return completes
- **WHEN** custody-service reports an unassigned deposit dropped while its return is `RETURN_TRIGGERED`, and then reports the return completed
- **THEN** the same write-off is recorded when the completion is applied

#### Scenario: Drop reported twice
- **WHEN** the same drop of a returned deposit is applied twice
- **THEN** one write-off exists

#### Scenario: Return only requested or failed
- **WHEN** a deposit is dropped while its return is requested, and custody-service then reports the return failed
- **THEN** no write-off is recorded

### Requirement: A business test approves a write-off and records its Posting
A business test SHALL return an extra deposit, drop its transfer, approve the write-off through `POST /ops/v1/write-offs/{writeOffId}/approval`, and play ledger-service's result for its Posting.

#### Scenario: Returned, dropped, approved and posted
- **WHEN** a returned extra deposit is dropped, an operator approves the pending write-off listed at `GET /ops/v1/write-offs`, and ledger-service answers `POSTED` for `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`
- **THEN** the Posting request debited `LOSSES` and credited `CUSTODY` for the deposit amount, keyed by the Exchange ID, and the write-off reads `POSTING_COMPLETED`

### Requirement: A converted return's shortfall write-off signals its Exchange
When a write-off whose origin is a converted return's shortfall (`{exchangeId}:VENUE_RETURN_SHORTFALL`, numbered or not) is posted or rejected, exchange-service SHALL signal that Exchange's Workflow through the outbox, in the transaction that records the change, with the origin and whether it was posted or rejected. A Posting recorded after an operator retried a refused one SHALL signal it as posted, under the same origin. A refused Posting SHALL NOT signal it. No other write-off SHALL signal a Workflow.

#### Scenario: Shortfall write-off posted
- **WHEN** ledger-service records the Posting of the write-off with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`
- **THEN** the Exchange's Workflow receives one signal that it was posted

#### Scenario: Shortfall write-off posted after a refused Posting is retried
- **WHEN** ledger-service refuses the shortfall write-off's Posting, an operator retries it, and ledger-service records the Posting under `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:2`
- **THEN** no signal follows the refusal, the Exchange's Workflow receives one signal that it was posted with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, and the return goes on to the withdrawal

#### Scenario: Other write-off
- **WHEN** the write-off of a deposit dropped after its return is posted
- **THEN** no Workflow is signalled
