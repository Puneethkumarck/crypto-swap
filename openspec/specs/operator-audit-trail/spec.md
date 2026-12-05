# operator-audit-trail Specification

## Purpose

Keeps a record in exchange-service of every action an operator takes in the Ops Console, against the subject it acted on, with the operator, the reason and the time, and lets operators read a subject's record back (#3, story 74).

## Requirements

### Requirement: Every operator action is recorded against its subject
Each Ops Console action that changes something SHALL record one operator action with the operator's name, the action, the subject's type and reference, the reason given and the time from the service's clock, to the microsecond. The record SHALL be written in the same transaction as the change, so neither exists without the other. Records SHALL never be changed or deleted by the service.

#### Scenario: Pause recorded
- **WHEN** operator `ops-alice` pauses creation of BTC to ETH with the reason `Venue outage`
- **THEN** one operator action is recorded with operator `ops-alice`, action `PAUSE_CREATION`, subject type `CREATION` and subject `BTC-ETH`, reason `Venue outage`, and the time of the pause

#### Scenario: Resume of all pairs recorded
- **WHEN** operator `ops-bob` resumes creation for all pairs
- **THEN** one operator action is recorded with action `RESUME_CREATION`, subject type `CREATION` and subject `ALL`

#### Scenario: Change and record together
- **WHEN** recording the operator action fails
- **THEN** the change it records is not kept either

#### Scenario: Nothing changed, nothing recorded
- **WHEN** an operator pauses a scope that is already paused, or resumes one that is not paused
- **THEN** no operator action is recorded

### Requirement: A subject's operator actions can be read back
`GET /ops/v1/operator-actions?subjectType=<type>&subject=<reference>` SHALL answer 200 with that subject's operator actions, newest first, a page at a time: `page` from 0 to 21474836 (default 0) and `size` from 1 to 100 (default 20). Each entry SHALL carry its public ID (never the record's storage key), operator, action, subject type, subject, reason and time, and the page its number, size, total of entries and total of pages.

#### Scenario: Actions of a pair
- **WHEN** `ops-alice` paused BTC to ETH and `ops-bob` then resumed it, and an operator reads `subjectType=CREATION&subject=BTC-ETH`
- **THEN** the answer lists the resume first and the pause second, each with its operator, reason and time, and lists no action of another subject

#### Scenario: Subject with no actions
- **WHEN** an operator reads the actions of a subject nothing was done to
- **THEN** the answer is 200 with no entries and a total of 0

#### Scenario: Paged
- **WHEN** a subject has 3 actions and an operator reads it with `size=2&page=1`
- **THEN** the answer holds the oldest action, page 1, size 2, a total of 3 entries and 2 pages

#### Scenario: Page too large
- **WHEN** an operator reads with `size=101`, `size=0`, `page=-1` or `page=21474837`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: Last page
- **WHEN** an operator reads with `page=21474836&size=100`
- **THEN** the answer is 200 with no entries

#### Scenario: Subject missing or unknown type
- **WHEN** an operator reads without `subjectType` or `subject`, with a `subjectType` the service does not have, or with a `subject` longer than 64 characters
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: Read without a key
- **WHEN** `GET /ops/v1/operator-actions` is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: An Exchange's operator actions are read under its Exchange ID
The subject types SHALL include `EXCHANGE`, whose subject is an Exchange ID, so that `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` reads the operator actions taken on that Exchange, as for any other subject. An operator action recorded under subject type `EXCHANGE` names the Exchange by its Exchange ID; the actions on one Exchange (#38 and later) record themselves that way.

#### Scenario: Exchange with no actions
- **WHEN** an operator reads `subjectType=EXCHANGE&subject=<an Exchange ID>` for an Exchange no operator acted on
- **THEN** the answer is 200 with no entries and a total of 0

#### Scenario: Actions of an Exchange
- **WHEN** an operator action is recorded against an Exchange and another against creation, and an operator reads `subjectType=EXCHANGE&subject=<that Exchange ID>`
- **THEN** the answer lists the Exchange's action alone, with subject type `EXCHANGE` and the Exchange ID as its subject

### Requirement: An unassigned deposit's return is read under its ID
The subject types SHALL include `UNASSIGNED_DEPOSIT`, whose subject is the unassigned deposit's ID, and the actions SHALL include `RETURN_UNASSIGNED_DEPOSIT`. `GET /ops/v1/operator-actions?subjectType=UNASSIGNED_DEPOSIT&subject=<id>` SHALL read the returns operators asked for that deposit, as for any other subject.

#### Scenario: Return read back
- **WHEN** operator `ops-alice` returned an unassigned deposit with the reason `Sender asked for it back`, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<its ID>`
- **THEN** the answer lists one action `RETURN_UNASSIGNED_DEPOSIT` by `ops-alice` with that reason, subject type `UNASSIGNED_DEPOSIT` and the deposit's ID as its subject

#### Scenario: Deposit no operator acted on
- **WHEN** an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<an ID>` for a deposit nobody returned
- **THEN** the answer is 200 with no entries and a total of 0

### Requirement: An operator's Refund Address is read under its Exchange
The actions SHALL include `SET_REFUND_ADDRESS`, recorded against subject type `EXCHANGE` and the Exchange ID. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read it with the operator and reason. The address itself SHALL not be part of the action.

#### Scenario: Refund Address read back
- **WHEN** operator `ops-alice` set a Refund Address on an Exchange with reason `Guest lost the link`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `SET_REFUND_ADDRESS` by `ops-alice` with that reason, subject type `EXCHANGE` and the Exchange ID as its subject

### Requirement: A reissued action link is read under its Exchange
The actions SHALL include `REISSUE_ACTION_LINK`, recorded against subject type `EXCHANGE` and the Exchange ID. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read it with the operator and reason. Neither the email address nor the token SHALL be part of the action.

#### Scenario: Reissue read back
- **WHEN** operator `ops-alice` reissued an Exchange's action link with reason `Deposit checked with the Guest`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `REISSUE_ACTION_LINK` by `ops-alice` with that reason, subject type `EXCHANGE` and the Exchange ID as its subject
