## MODIFIED Requirements

### Requirement: A drop of an extra deposit is handled on its record
A drop of a transfer that has a record SHALL be applied by its Workflow:
- before its confirmations: the record moves to `DROPPED` and closes;
- once its Posting is recorded, with no return sent: a reversing Posting (`OWED_TO_GUESTS` debit, `CUSTODY` credit, `…:DROPPED:1`) is requested, and the record closes once it is recorded;
- after a return was sent: it is logged at ERROR for an operator, and the record is otherwise unchanged.

A drop of a record an operator closed SHALL be applied by the drop handler, since its Workflow has ended: the record moves from `CLOSED` to `DROP_POSTING_TRIGGERED`, the same reversing Posting is requested under `…:DROPPED:1`, and the drop is logged at ERROR for review. A drop reported again SHALL change nothing, so the reversal is requested once.

A dropped record SHALL NOT be returnable.

#### Scenario: Dropped while confirming
- **WHEN** custody-service drops a transfer whose record is in `CONFIRMING`
- **THEN** the record is `DROPPED`, no Posting is requested, and its Workflow completes

#### Scenario: Dropped after its Posting
- **WHEN** custody-service drops a transfer whose record is `DEPOSIT_POSTING_COMPLETED`
- **THEN** the reversing Posting is requested, and a return order is answered 409

#### Scenario: Dropped after an operator closed it
- **WHEN** custody-service drops a transfer whose record is `CLOSED`
- **THEN** the record is `DROP_POSTING_TRIGGERED` with its `droppedAt`, the reversing Posting `…:DROPPED:1` is requested through the outbox, and the drop is logged at ERROR

#### Scenario: A closed record dropped twice
- **WHEN** custody-service reports the same drop again for a record that was closed
- **THEN** nothing is saved or published

### Requirement: Results reach the extra deposit's Workflow
The transfer-result and Posting-result consumers SHALL route a result whose reference has the `:X` segment after the Exchange ID to that extra deposit's Workflow, not the Exchange's. A drop of a transfer that has a record SHALL be routed to its record. A Posting result for a record an operator closed SHALL be applied to the record by the Posting-result handler, in one transaction: recorded moves it to `DROP_POSTING_COMPLETED`, refused moves it to `DROP_POSTING_FAILED` and is logged at ERROR, and a result for a reference the record does not await is logged at ERROR and changes nothing. Any other result for a Workflow that has closed SHALL be logged at ERROR.

#### Scenario: Return result
- **WHEN** custody-service reports the result of a `RETURN_DEPOSIT` transfer carrying the Exchange ID and an `X` reference
- **THEN** the extra deposit's Workflow applies it and the Exchange's Workflow receives nothing

#### Scenario: Result for a closed Workflow
- **WHEN** a Posting result arrives for an extra deposit whose Workflow has completed and that an operator did not close
- **THEN** it is logged at ERROR with the reference and the record is unchanged

#### Scenario: The reversal of a closed record is recorded
- **WHEN** ledger-service records `…:DROPPED:1` for a record that was closed
- **THEN** the record is `DROP_POSTING_COMPLETED`, and no Workflow is signalled

#### Scenario: The reversal of a closed record is refused
- **WHEN** ledger-service refuses `…:DROPPED:1` for a record that was closed
- **THEN** the record is `DROP_POSTING_FAILED`, it offers a retry, and the refusal is logged at ERROR

## ADDED Requirements

### Requirement: An operator retries the refused reversal of a closed extra deposit
The retry route SHALL be offered for a record that was closed while its reversal stands refused (`DROP_POSTING_FAILED`), as for any record, and SHALL be carried out in the same transaction as the order and its `RETRY_EXTRA_DEPOSIT_STEP` operator action: the record moves to `DROP_POSTING_TRIGGERED` and the reversal is requested again under the next numbered reference (`…:DROPPED:2`, then `:3`). While such a record awaits its reversal's result (`DROP_POSTING_TRIGGERED`), the retry SHALL also be offered, since no Workflow times the Posting out, and SHALL request the same reference again. A return or a close of such a record SHALL be answered 409 `CSW-EXC-0040`.

#### Scenario: Retry after a refusal
- **WHEN** an operator retries a closed record in `DROP_POSTING_FAILED`
- **THEN** the answer is 200, the reversal is requested under `…:DROPPED:2`, and the action is in the audit trail

#### Scenario: Retry while the result has not come
- **WHEN** an operator retries a closed record in `DROP_POSTING_TRIGGERED`
- **THEN** the answer is 200 and the reversal is requested again under `…:DROPPED:1`

#### Scenario: Return of a dropped closed record
- **WHEN** an operator orders a return of a closed record that was dropped
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is published

### Requirement: A closed record stays settled for its Exchange
A record an operator closed SHALL count as settled for its Exchange whatever its later drop Posting status: it SHALL not count as open, keep the Deposit Address, hold a review, or restart the cooldown again. The Exchange's Status SHALL not change because of the drop or its Posting.

#### Scenario: Exchange Status through the reversal
- **WHEN** an `IRREGULAR` record of an Expired Exchange is closed, then dropped, then its reversal is recorded
- **THEN** the Exchange reads Expired throughout and no Status change is published for the drop

### Requirement: The Ops Console shows the drop of a closed record
The extra deposit in the Ops view of an Exchange SHALL carry `closed`, true once an operator has closed the record, beside its status, `droppedAt` and `retryOffered`.

#### Scenario: A closed record after its drop
- **WHEN** an operator reads the Exchange of a record closed and then dropped
- **THEN** the record reads `closed` true, its status `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED`, and its `droppedAt`
