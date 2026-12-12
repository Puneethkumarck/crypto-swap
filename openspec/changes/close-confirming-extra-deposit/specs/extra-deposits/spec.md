## MODIFIED Requirements

### Requirement: Further reports of a recorded transfer update its record
A later report of a transfer that has a record SHALL raise the record's confirmations when it reports more. It SHALL change nothing otherwise, except for a record an operator closed while it was confirming (see "A late confirmation reopens a record closed while confirming"). The confirmations a record needs SHALL be the Asset's `DEPOSIT_CONFIRMATIONS_*` in force when it was first recorded.

#### Scenario: Confirmations rise
- **WHEN** a record in `CONFIRMING` that needs 12 confirmations is reported with 12
- **THEN** it moves to `CONFIRMED` and its Workflow requests its deposit Posting

#### Scenario: Report applied twice
- **WHEN** the same report is applied again
- **THEN** the Exchange and the outbox are as after the first time

### Requirement: Results reach the extra deposit's Workflow
The transfer-result and Posting-result consumers SHALL route a result whose reference has the `:X` segment after the Exchange ID to that extra deposit's Workflow, not the Exchange's. A drop of a transfer that has a record SHALL be routed to its record. A Posting result for a record an operator closed SHALL be applied to the record by the Posting-result handler, in one transaction: for the reversal (`…:DROPPED:n`), recorded moves it to `DROP_POSTING_COMPLETED` and refused moves it to `DROP_POSTING_FAILED`; for the deposit Posting of a reopened record (`…:DEPOSIT:n`), recorded moves it to `DEPOSIT_POSTING_COMPLETED` and refused moves it to `DEPOSIT_POSTING_FAILED`. A refusal is logged at ERROR, and a result for a reference the record does not await is logged at ERROR and changes nothing. Any other result for a Workflow that has closed SHALL be logged at ERROR.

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

#### Scenario: The deposit Posting of a reopened record is recorded
- **WHEN** ledger-service records `…:DEPOSIT:1` for a record reopened by a late confirmation
- **THEN** the record is `DEPOSIT_POSTING_COMPLETED`, and no Workflow is signalled

#### Scenario: The deposit Posting of a reopened record is refused
- **WHEN** ledger-service refuses `…:DEPOSIT:1` for a record reopened by a late confirmation
- **THEN** the record is `DEPOSIT_POSTING_FAILED`, it offers a retry, and the refusal is logged at ERROR

### Requirement: An operator closes an extra deposit without a return
`POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/close` SHALL take an `Idempotency-Key` and a required reason. A record that is posted and has no return in flight SHALL close with the reason. A record in `CONFIRMING` that has not reached its confirmations SHALL close with the reason once the Exchange's Deposit Address cooldown has ended, whether or not the address has since been released; the close is carried out by the record's Workflow, which then completes. If the transfer reaches its confirmations before the Workflow carries the close out, the close lapses and the record is posted as any other. The `CLOSE_EXTRA_DEPOSIT` operator action SHALL be recorded in the same transaction as the order. The liability stays in `OWED_TO_GUESTS`; a record closed while confirming has none. Any other record SHALL answer 409 `CSW-EXC-0040`: a record in `CONFIRMING` before the cooldown's end, on an Exchange whose cooldown has not started, or once it has its confirmations, and a record an operator closed before, reopened by a late confirmation included.

#### Scenario: Closed by an operator
- **WHEN** an operator closes a posted record with a reason
- **THEN** the record is `CLOSED`, it no longer counts as open, its Workflow completes, and the action is recorded with the reason

#### Scenario: Closed while confirming after the cooldown
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange whose cooldown has ended
- **THEN** the answer is 200, the record is `CLOSED`, it no longer counts as open or keeps the Deposit Address, no Posting is requested, its Workflow completes, and the action is recorded with the reason

#### Scenario: Closed while confirming before the cooldown's end
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange whose cooldown has started and not ended
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Confirmed before the close is carried out
- **WHEN** a record's transfer reaches its confirmations after an operator's close of it in `CONFIRMING` was accepted and before its Workflow carried it out
- **THEN** the close lapses, the deposit Posting is requested, and the record takes a return or a close once posted

#### Scenario: Closed while confirming before the cooldown starts
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange still in progress, whose cooldown has not started
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

### Requirement: A drop of an extra deposit is handled on its record
A drop of a transfer that has a record SHALL be applied by its Workflow:
- before its confirmations: the record moves to `DROPPED` and closes;
- once its Posting is recorded, with no return sent: a reversing Posting (`OWED_TO_GUESTS` debit, `CUSTODY` credit, `…:DROPPED:1`) is requested, and the record closes once it is recorded;
- after a return was sent: it is logged at ERROR for an operator, and the record is otherwise unchanged.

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

### Requirement: Each settled cooldown deposit restarts the cooldown
When a `COOLDOWN` record not below the minimum is settled (its return posted or closed) while the cooldown has started and the address is not released, the cooldown's end SHALL move to the later of its end and the settlement time plus `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, in the transaction that settles it. A record an operator closed while it was confirming SHALL NOT move the cooldown's end, at the close or after a late confirmation reopens it. The record's Workflow SHALL wait until that end and then run an Activity that, once: does nothing when the address is released or the end has moved later again; holds the address for an open record that keeps it; and otherwise releases the address and publishes the release request.

#### Scenario: Refund settles during the cooldown
- **WHEN** a cooldown deposit's refund is posted on day 3 of a 7-day cooldown
- **THEN** the cooldown ends 7 days after that, and the Exchange's Workflow's release at the old end publishes nothing

#### Scenario: Release after the restarted end
- **WHEN** the restarted end passes with no record keeping the address
- **THEN** the record's Workflow publishes one release request and completes

#### Scenario: Two refunds settle in turn
- **WHEN** a second cooldown deposit settles after the first, moving the end later
- **THEN** only the second record's Workflow releases the address, once

#### Scenario: Irregular record open at the restarted end
- **WHEN** an `IRREGULAR` record is still open at the restarted end
- **THEN** the address is held for it and released when it closes

#### Scenario: Cooldown deposit closed while confirming
- **WHEN** an operator closes a `COOLDOWN` record in `CONFIRMING` that holds the address after the cooldown's end
- **THEN** the cooldown's end does not move, the hold is released and one release request is published, and the record's Workflow completes without waiting

## ADDED Requirements

### Requirement: A late confirmation reopens a record closed while confirming
A report that a transfer has reached the confirmations its record needs SHALL, for a record an operator closed while it was confirming and that is still `CLOSED`, be applied by the deposit report's handler, since its Workflow has ended, in one transaction: the record's confirmations are raised, it moves from `CLOSED` to `DEPOSIT_POSTING_TRIGGERED`, the deposit Posting (`CUSTODY` debit, `OWED_TO_GUESTS` credit) is requested under `…:DEPOSIT:1` through the outbox, and the reopen is logged at ERROR. No Workflow SHALL be signalled. A report with fewer confirmations, and a report applied again, SHALL change nothing, so the Posting is requested once.

A reopened record SHALL still count as settled for its Exchange: it SHALL NOT count as open, keep or hold the Deposit Address again, restart the cooldown, or change the Exchange's Status, and the Guest's status page SHALL NOT list it. While it awaits its deposit Posting's result, and once that Posting is refused, an operator's retry SHALL be offered and carried out in the same transaction as the order and its `RETRY_EXTRA_DEPOSIT_STEP` operator action: from `DEPOSIT_POSTING_TRIGGERED` it requests the same reference again, and from `DEPOSIT_POSTING_FAILED` it moves to `DEPOSIT_POSTING_TRIGGERED` under the next numbered reference (`…:DEPOSIT:2`). A return or a close SHALL be answered 409 `CSW-EXC-0040`; an operator reconciles a reopened record by hand until #194. The Ops view SHALL show it with `closed` true, its status and `retryOffered`.

#### Scenario: Late confirmation
- **WHEN** custody-service reports with the confirmations it needs a transfer whose record an operator closed while it was confirming
- **THEN** the record is `DEPOSIT_POSTING_TRIGGERED`, one Posting request under `…:DEPOSIT:1` is published, the reopen is logged at ERROR, and no Workflow is signalled

#### Scenario: Late confirmation reported again
- **WHEN** the same report, or a later one with more confirmations, is applied again
- **THEN** nothing is saved or published

#### Scenario: Confirmations still short
- **WHEN** a record closed while confirming is reported with fewer confirmations than it needs
- **THEN** nothing is saved or published

#### Scenario: A record closed after its Posting is reported again
- **WHEN** a transfer whose record was closed after its Posting is reported again
- **THEN** nothing is saved or published

#### Scenario: The address is not held again
- **WHEN** a reopened record's deposit Posting is recorded after the Deposit Address was released
- **THEN** no hold, release or Status change is published, and the Exchange reads as before the reopen

#### Scenario: Retry of a refused late Posting
- **WHEN** an operator retries a reopened record in `DEPOSIT_POSTING_FAILED`
- **THEN** the answer is 200, the Posting is requested under `…:DEPOSIT:2`, and the action is in the audit trail

#### Scenario: Return or close of a reopened record
- **WHEN** an operator orders a return, or a close, of a reopened record in `DEPOSIT_POSTING_COMPLETED`
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Business test of a close then a late confirmation
- **WHEN** a business test holds the Deposit Address for a confirming extra deposit at the cooldown's end, closes it, then reports its transfer confirmed and answers `POSTED`
- **THEN** one release request is published at the close, one Posting request under `…:DEPOSIT:1` after the report, and the record is `DEPOSIT_POSTING_COMPLETED` with no second release
