# Spec Delta

## ADDED Requirements

### Requirement: Extra-deposit actions are read under their Exchange
A return, a close and a retry of an extra deposit SHALL be recorded as operator actions `RETURN_EXTRA_DEPOSIT`, `CLOSE_EXTRA_DEPOSIT` and `RETRY_EXTRA_DEPOSIT_STEP`, on subject type `EXCHANGE` with the Exchange ID, in the transaction of the change (ADR-0026), once per `Idempotency-Key`, with the extra deposit's ID ahead of the operator's reason (`extra deposit {id}: {reason}`; the reason is at most 200 characters, so the line fits the action's 255).

#### Scenario: Return read back
- **WHEN** an operator returns an extra deposit and then reads the Exchange's operator actions
- **THEN** one `RETURN_EXTRA_DEPOSIT` action is listed with the operator, the reason and the time

#### Scenario: Action not written
- **WHEN** the operator action cannot be written
- **THEN** the order is not saved and nothing is published
