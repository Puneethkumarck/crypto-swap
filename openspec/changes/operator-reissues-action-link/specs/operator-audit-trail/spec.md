## ADDED Requirements

### Requirement: A reissued action link is read under its Exchange
The actions SHALL include `REISSUE_ACTION_LINK`, recorded against subject type `EXCHANGE` and the Exchange ID. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read it with the operator and reason. Neither the email address nor the token SHALL be part of the action.

#### Scenario: Reissue read back
- **WHEN** operator `ops-alice` reissued an Exchange's action link with reason `Deposit checked with the Guest`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `REISSUE_ACTION_LINK` by `ops-alice` with that reason, subject type `EXCHANGE` and the Exchange ID as its subject
