## ADDED Requirements

### Requirement: Write-off decisions are read under their write-off
The subject types SHALL include `WRITE_OFF`, whose subject is the write-off's ID. The actions SHALL include `APPROVE_WRITE_OFF`, `REJECT_WRITE_OFF` and `RETRY_WRITE_OFF_POSTING`. Each SHALL be recorded against subject type `WRITE_OFF` and the write-off's ID with the operator, the reason and the request's `Idempotency-Key`, once per key, in the transaction of the change (ADR-0026). `GET /ops/v1/operator-actions?subjectType=WRITE_OFF&subject=<id>` SHALL read them.

#### Scenario: Approval read back
- **WHEN** operator `ops-alice` approved a write-off with reason `Checked against custody`, and an operator reads `subjectType=WRITE_OFF&subject=<its ID>`
- **THEN** the answer lists one action `APPROVE_WRITE_OFF` by `ops-alice` with that reason, subject type `WRITE_OFF` and the write-off's ID as its subject

#### Scenario: Rejection read back
- **WHEN** an operator rejected a write-off and the same request was posted again under its key
- **THEN** the trail of that write-off lists one `REJECT_WRITE_OFF` action
