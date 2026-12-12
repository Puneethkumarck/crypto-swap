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

### Requirement: A review and a KYC link are read under their Exchange
The actions SHALL include `RELEASE_FROM_REVIEW`, `REFUND_FROM_REVIEW` and `LINK_KYC_DOCUMENT`, each recorded against subject type `EXCHANGE` and the Exchange ID, with the operator and the reason given. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read them. Neither the document reference nor anything of the screening SHALL be part of the action. A review decision's action SHALL be recorded in the transaction that changes the Exchange (ADR-0026), and a KYC link's action once compliance-service has recorded the link.

#### Scenario: Release read back
- **WHEN** operator `ops-alice` released a held Exchange with reason `Source of funds checked`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `RELEASE_FROM_REVIEW` by `ops-alice` with that reason

#### Scenario: Refund and KYC link read back
- **WHEN** an operator linked a KYC document to an Exchange and then refunded it
- **THEN** the answer lists `REFUND_FROM_REVIEW` and then `LINK_KYC_DOCUMENT`, newest first

#### Scenario: Decision whose record cannot be written
- **WHEN** the operator action of a review decision cannot be written
- **THEN** the Exchange is still in `DEPOSIT_HELD` and no signal is scheduled

### Requirement: An action keyed by its request is recorded once
An operator action MAY carry the `Idempotency-Key` of the request that took it. At most one action SHALL be recorded per action, subject and key, and a second attempt to record the same with the same operator and reason SHALL record nothing and fail nothing; one with another operator or reason SHALL fail as a key reuse and record nothing. Actions with no key SHALL be recorded as before. The key SHALL not be part of what the read answers.

#### Scenario: Same KYC link recorded twice
- **WHEN** the `LINK_KYC_DOCUMENT` action for an Exchange under key `kyc-1` is recorded twice
- **THEN** the trail holds one such action

#### Scenario: Same key, another Exchange
- **WHEN** `LINK_KYC_DOCUMENT` actions under key `kyc-1` are recorded for two Exchanges
- **THEN** the trail holds one for each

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

### Requirement: Posting retries are read under their unassigned deposit
The actions SHALL include `RETRY_UNASSIGNED_POSTING`, recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with the operator, the reason and the retry's `Idempotency-Key`, in the transaction that records the retry (ADR-0026). `GET /ops/v1/operator-actions?subjectType=UNASSIGNED_DEPOSIT&subject=<id>` SHALL read them.

#### Scenario: Retry read back
- **WHEN** operator `ops-alice` retried an unassigned deposit's Posting with reason `Ledger fixed`, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<its ID>`
- **THEN** the answer lists one action `RETRY_UNASSIGNED_POSTING` by `ops-alice` with that reason

#### Scenario: Replayed retry
- **WHEN** the same retry is posted twice under one key
- **THEN** the trail holds one `RETRY_UNASSIGNED_POSTING` action

### Requirement: Decisions on a held Refund Address are read under their Exchange
A release of a held Refund Address SHALL be recorded as action `RELEASE_HELD_REFUND_ADDRESS` and a refusal as `REFUSE_HELD_REFUND_ADDRESS`, each under subject type `EXCHANGE` and the Exchange ID, with the operator, the reason and the request's `Idempotency-Key`, once per key.

#### Scenario: Release read back
- **WHEN** an operator releases a held Refund Address with reason `Ownership checked` and then reads `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject={exchangeId}`
- **THEN** one action `RELEASE_HELD_REFUND_ADDRESS` with that operator and reason is listed

#### Scenario: Refusal read back
- **WHEN** an operator refuses a held Refund Address and the same request is retried
- **THEN** one action `REFUSE_HELD_REFUND_ADDRESS` is listed

### Requirement: Extra-deposit actions are read under their Exchange
A return, a close and a retry of an extra deposit SHALL be recorded as operator actions `RETURN_EXTRA_DEPOSIT`, `CLOSE_EXTRA_DEPOSIT` and `RETRY_EXTRA_DEPOSIT_STEP`, on subject type `EXCHANGE` with the Exchange ID, in the transaction of the change (ADR-0026), once per `Idempotency-Key`, with the extra deposit's ID ahead of the operator's reason (`extra deposit {id}: {reason}`; the reason is at most 200 characters, so the line fits the action's 255).

#### Scenario: Return read back
- **WHEN** an operator returns an extra deposit and then reads the Exchange's operator actions
- **THEN** one `RETURN_EXTRA_DEPOSIT` action is listed with the operator, the reason and the time

#### Scenario: Action not written
- **WHEN** the operator action cannot be written
- **THEN** the order is not saved and nothing is published

### Requirement: Cooldown deposit review actions are read under their Exchange
A review decision, re-screen and report on a cooldown deposit SHALL be recorded as operator actions `REFUND_COOLDOWN_DEPOSIT`, `KEEP_COOLDOWN_DEPOSIT`, `RESCREEN_COOLDOWN_DEPOSIT` and `RECORD_COOLDOWN_DEPOSIT_REPORT`, on subject type `EXCHANGE` with the Exchange ID. Each SHALL be recorded in the transaction of the change (ADR-0026), once per `Idempotency-Key`, with the extra deposit's ID ahead of the operator's reason (`extra deposit {id}: {reason}`). Nothing of the screening SHALL be part of the action.

#### Scenario: Keep read back
- **WHEN** operator `ops-alice` keeps a held cooldown deposit and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one `KEEP_COOLDOWN_DEPOSIT` action by `ops-alice` with the extra deposit's ID and the reason

#### Scenario: Action not written
- **WHEN** the operator action of a cooldown deposit's review decision cannot be written
- **THEN** the record is unchanged and nothing is published

### Requirement: Write-off decisions are read under their write-off
The subject types SHALL include `WRITE_OFF`, whose subject is the write-off's ID. The actions SHALL include `APPROVE_WRITE_OFF`, `REJECT_WRITE_OFF` and `RETRY_WRITE_OFF_POSTING`. Each SHALL be recorded against subject type `WRITE_OFF` and the write-off's ID with the operator, the reason and the request's `Idempotency-Key`, once per key, in the transaction of the change (ADR-0026). `GET /ops/v1/operator-actions?subjectType=WRITE_OFF&subject=<id>` SHALL read them.

#### Scenario: Approval read back
- **WHEN** operator `ops-alice` approved a write-off with reason `Checked against custody`, and an operator reads `subjectType=WRITE_OFF&subject=<its ID>`
- **THEN** the answer lists one action `APPROVE_WRITE_OFF` by `ops-alice` with that reason, subject type `WRITE_OFF` and the write-off's ID as its subject

#### Scenario: Rejection read back
- **WHEN** an operator rejected a write-off and the same request was posted again under its key
- **THEN** the trail of that write-off lists one `REJECT_WRITE_OFF` action

### Requirement: A return refused by screening is recorded
A return order whose destination screening does not clear SHALL record one operator action `RETURN_DESTINATION_REFUSED` with the ordering operator, the subject (subject type `EXCHANGE` and the Exchange ID for an extra deposit, `UNASSIGNED_DEPOSIT` and the deposit ID for an unassigned deposit), the order's reason and the time, although nothing else changes. Each refused attempt SHALL be recorded.

#### Scenario: Refused return read back
- **WHEN** a return of an unassigned deposit is refused by screening, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<depositId>`
- **THEN** the answer lists the `RETURN_DESTINATION_REFUSED` action with the operator and reason
