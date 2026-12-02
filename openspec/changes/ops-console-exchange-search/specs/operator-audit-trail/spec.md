## ADDED Requirements

### Requirement: An Exchange's operator actions are read under its Exchange ID
The subject types SHALL include `EXCHANGE`, whose subject is an Exchange ID, so that `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` reads the operator actions taken on that Exchange, as for any other subject. Each Ops Console action on one Exchange SHALL record its operator action under subject type `EXCHANGE` and the Exchange ID.

#### Scenario: Exchange with no actions
- **WHEN** an operator reads `subjectType=EXCHANGE&subject=<an Exchange ID>` for an Exchange no operator acted on
- **THEN** the answer is 200 with no entries and a total of 0

#### Scenario: Actions of an Exchange
- **WHEN** an operator action is recorded against an Exchange and another against creation, and an operator reads `subjectType=EXCHANGE&subject=<that Exchange ID>`
- **THEN** the answer lists the Exchange's action alone, with subject type `EXCHANGE` and the Exchange ID as its subject
