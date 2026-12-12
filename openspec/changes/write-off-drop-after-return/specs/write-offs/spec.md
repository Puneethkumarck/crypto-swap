## ADDED Requirements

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
