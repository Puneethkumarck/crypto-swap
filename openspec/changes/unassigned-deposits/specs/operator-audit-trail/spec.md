## ADDED Requirements

### Requirement: An unassigned deposit's return is read under its ID
The subject types SHALL include `UNASSIGNED_DEPOSIT`, whose subject is the unassigned deposit's ID, and the actions SHALL include `RETURN_UNASSIGNED_DEPOSIT`. `GET /ops/v1/operator-actions?subjectType=UNASSIGNED_DEPOSIT&subject=<id>` SHALL read the returns operators asked for that deposit, as for any other subject.

#### Scenario: Return read back
- **WHEN** operator `ops-alice` returned an unassigned deposit with the reason `Sender asked for it back`, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<its ID>`
- **THEN** the answer lists one action `RETURN_UNASSIGNED_DEPOSIT` by `ops-alice` with that reason, subject type `UNASSIGNED_DEPOSIT` and the deposit's ID as its subject

#### Scenario: Deposit no operator acted on
- **WHEN** an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<an ID>` for a deposit nobody returned
- **THEN** the answer is 200 with no entries and a total of 0
