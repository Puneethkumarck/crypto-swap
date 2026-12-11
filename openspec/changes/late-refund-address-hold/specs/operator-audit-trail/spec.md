## ADDED Requirements

### Requirement: Decisions on a held Refund Address are read under their Exchange
A release of a held Refund Address SHALL be recorded as action `RELEASE_HELD_REFUND_ADDRESS` and a refusal as `REFUSE_HELD_REFUND_ADDRESS`, each under subject type `EXCHANGE` and the Exchange ID, with the operator, the reason and the request's `Idempotency-Key`, once per key.

#### Scenario: Release read back
- **WHEN** an operator releases a held Refund Address with reason `Ownership checked` and then reads `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject={exchangeId}`
- **THEN** one action `RELEASE_HELD_REFUND_ADDRESS` with that operator and reason is listed

#### Scenario: Refusal read back
- **WHEN** an operator refuses a held Refund Address and the same request is retried
- **THEN** one action `REFUSE_HELD_REFUND_ADDRESS` is listed
