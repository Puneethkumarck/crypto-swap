## ADDED Requirements

### Requirement: Cooldown deposit review actions are read under their Exchange
A review decision, re-screen and report on a cooldown deposit SHALL be recorded as operator actions `REFUND_COOLDOWN_DEPOSIT`, `KEEP_COOLDOWN_DEPOSIT`, `RESCREEN_COOLDOWN_DEPOSIT` and `RECORD_COOLDOWN_DEPOSIT_REPORT`, on subject type `EXCHANGE` with the Exchange ID. Each SHALL be recorded in the transaction of the change (ADR-0026), once per `Idempotency-Key`, with the extra deposit's ID ahead of the operator's reason (`extra deposit {id}: {reason}`). Nothing of the screening SHALL be part of the action.

#### Scenario: Keep read back
- **WHEN** operator `ops-alice` keeps a held cooldown deposit and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one `KEEP_COOLDOWN_DEPOSIT` action by `ops-alice` with the extra deposit's ID and the reason

#### Scenario: Action not written
- **WHEN** the operator action of a cooldown deposit's review decision cannot be written
- **THEN** the record is unchanged and nothing is published
