## ADDED Requirements

### Requirement: An operator's Refund Address is read under its Exchange
The actions SHALL include `SET_REFUND_ADDRESS`, recorded against subject type `EXCHANGE` and the Exchange ID. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read it with the operator and reason. The address itself SHALL not be part of the action.

#### Scenario: Refund Address read back
- **WHEN** operator `ops-alice` set a Refund Address on an Exchange with reason `Guest lost the link`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `SET_REFUND_ADDRESS` by `ops-alice` with that reason, subject type `EXCHANGE` and the Exchange ID as its subject
