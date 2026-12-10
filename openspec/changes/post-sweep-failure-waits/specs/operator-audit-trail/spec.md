# Spec Delta

## ADDED Requirements

### Requirement: Recovery orders are read under their Exchange
The actions SHALL include `RETRY_STEP` and `RETURN_FROM_VENUE`, each recorded against subject type `EXCHANGE` and the Exchange ID, with the operator, the reason and the order's `Idempotency-Key`. They SHALL be recorded in the transaction that records the order (ADR-0026). `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read them.

#### Scenario: Retry read back
- **WHEN** operator `ops-alice` ordered a retry of an Exchange with reason `Ledger fixed`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `RETRY_STEP` by `ops-alice` with that reason

#### Scenario: Return read back
- **WHEN** an operator ordered a return from the Venue
- **THEN** the answer lists one action `RETURN_FROM_VENUE`

#### Scenario: Replayed order
- **WHEN** the same retry order is posted twice under one key
- **THEN** the trail holds one `RETRY_STEP` action
