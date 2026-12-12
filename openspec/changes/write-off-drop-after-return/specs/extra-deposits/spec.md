## MODIFIED Requirements

### Requirement: A drop of an extra deposit is handled on its record
A drop of a transfer that has a record SHALL be applied by its Workflow:
- before its confirmations: the record moves to `DROPPED` and closes;
- once its Posting is recorded, with no return sent: a reversing Posting (`OWED_TO_GUESTS` debit, `CUSTODY` credit, `…:DROPPED:1`) is requested, and the record closes once it is recorded;
- after a return went out (custody-service reported it completed): a pending write-off of the deposit is recorded (write-offs), the drop is logged at ERROR, and the record is otherwise unchanged;
- while a return is in flight: the drop is recorded (`droppedAt`); a return that then completes records the same write-off, and one that fails leaves the record posted, so the reversing Posting applies.

A drop of a record an operator closed SHALL be applied by the drop handler, since its Workflow has ended:
- closed after its Posting: the record moves from `CLOSED` to `DROP_POSTING_TRIGGERED`, the same reversing Posting is requested under `…:DROPPED:1`, and the drop is logged at ERROR for review;
- closed while confirming and not reopened: the record moves from `CLOSED` to `DROPPED` with its `droppedAt`, and no Posting is requested, since nothing was posted;
- reopened by a late confirmation: a record whose deposit Posting stands refused (`DEPOSIT_POSTING_FAILED`) moves to `DROPPED`; otherwise the drop is recorded (`droppedAt`), no Posting is requested, and the drop is logged at ERROR for an operator to reconcile by hand.

The drop log SHALL say that the deposit Posting is reversed only when the reversal is requested. A drop reported again SHALL change nothing, so the reversal is requested once.

A dropped record SHALL NOT be returnable.

#### Scenario: Dropped while confirming
- **WHEN** custody-service drops a transfer whose record is in `CONFIRMING`
- **THEN** the record is `DROPPED`, no Posting is requested, and its Workflow completes

#### Scenario: Dropped after its Posting
- **WHEN** custody-service drops a transfer whose record is `DEPOSIT_POSTING_COMPLETED`
- **THEN** the reversing Posting is requested, and a return order is answered 409

#### Scenario: Dropped after an operator closed it
- **WHEN** custody-service drops a transfer whose record is `CLOSED` after its Posting
- **THEN** the record is `DROP_POSTING_TRIGGERED` with its `droppedAt`, the reversing Posting `…:DROPPED:1` is requested through the outbox, and the drop is logged at ERROR

#### Scenario: A closed record dropped twice
- **WHEN** custody-service reports the same drop again for a record that was closed
- **THEN** nothing is saved or published

#### Scenario: Dropped after a close while confirming
- **WHEN** custody-service drops a transfer whose record an operator closed while it was confirming
- **THEN** the record is `DROPPED` with its `droppedAt`, no Posting is requested, no Workflow is signalled, and the Exchange's Status does not change

#### Scenario: Dropped after a late confirmation
- **WHEN** custody-service drops a transfer whose record was reopened by a late confirmation and is `DEPOSIT_POSTING_COMPLETED`
- **THEN** its `droppedAt` is recorded, its status stays `DEPOSIT_POSTING_COMPLETED`, no Posting is requested, and the drop is logged at ERROR

#### Scenario: Dropped after a refused late Posting
- **WHEN** custody-service drops a transfer whose reopened record is `DEPOSIT_POSTING_FAILED`
- **THEN** the record is `DROPPED` with its `droppedAt`, and no Posting is requested

#### Scenario: Business test of a close then a drop
- **WHEN** a business test closes a confirming extra deposit after the cooldown and then drops its transfer
- **THEN** the record is `DROPPED` and no Posting request is published for it

#### Scenario: Dropped after its return went out
- **WHEN** custody-service drops a transfer whose record's return custody-service reported completed
- **THEN** a pending write-off of the deposit amount is recorded for the Exchange, no Posting is requested, the drop is logged at ERROR, and the record's status does not change

#### Scenario: Dropped while its return is in flight, and the return completes
- **WHEN** custody-service drops a transfer whose record is `RETURN_TRIGGERED`, and then reports the return completed
- **THEN** the record moves on to its return Posting as before, and the pending write-off is recorded when the completion is applied
