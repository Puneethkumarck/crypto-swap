## ADDED Requirements

### Requirement: Posting retries are read under their unassigned deposit
The actions SHALL include `RETRY_UNASSIGNED_POSTING`, recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with the operator, the reason and the retry's `Idempotency-Key`, in the transaction that records the retry (ADR-0026). `GET /ops/v1/operator-actions?subjectType=UNASSIGNED_DEPOSIT&subject=<id>` SHALL read them.

#### Scenario: Retry read back
- **WHEN** operator `ops-alice` retried an unassigned deposit's Posting with reason `Ledger fixed`, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<its ID>`
- **THEN** the answer lists one action `RETRY_UNASSIGNED_POSTING` by `ops-alice` with that reason

#### Scenario: Replayed retry
- **WHEN** the same retry is posted twice under one key
- **THEN** the trail holds one `RETRY_UNASSIGNED_POSTING` action
