## MODIFIED Requirements

### Requirement: A dropped unassigned deposit is never recorded or returned
A drop with no Exchange ID SHALL move a `CONFIRMING` unassigned deposit to `DROPPED`, which is final, and a drop before the deposit's first notification SHALL be kept as `DROPPED`. A drop past `CONFIRMING` SHALL record when it came and make the deposit impossible to return. It SHALL reverse the deposit's Posting when that Posting is recorded and no return was asked for. When the deposit's return went out (custody-service reported it completed), before or after the drop, it SHALL record a pending write-off of the deposit (write-offs). Otherwise the status and Ledger record SHALL stay, logged at ERROR.

#### Scenario: Dropped while confirming
- **WHEN** a deposit-dropped notification with no Exchange ID names a `CONFIRMING` unassigned deposit
- **THEN** it moves to `DROPPED` and no Posting request is published

#### Scenario: Drop before the deposit
- **WHEN** a deposit-dropped notification with no Exchange ID arrives before any notification of that transfer and address, and the deposit's notification follows
- **THEN** one unassigned deposit is kept in `DROPPED`, and the later notification changes nothing

#### Scenario: Drop after the Posting
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_FAILED`, `RETURN_TRIGGERED` or any later status of a return
- **THEN** its status stays, nothing is published, the list shows when it was dropped, a return of it answers 409 with `CSW-EXC-0024`, and an ERROR names the unassigned deposit and its transfer. When its return went out, a pending write-off is also recorded

#### Scenario: Drop redelivered
- **WHEN** the same drop is consumed twice
- **THEN** the deposit's drop is recorded once, and at most one reversing Posting request is published
