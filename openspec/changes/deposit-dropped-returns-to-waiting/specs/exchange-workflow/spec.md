# Spec Delta

## MODIFIED Requirements

### Requirement: The Exchange record allows only listed Stage changes
The Exchange aggregate SHALL hold its Stage changes in one state machine table and SHALL refuse any Stage change the table does not list, with a retryable exception. The record SHALL keep every Stage it has had, with the time from the injected clock. The table lists `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMING` to `DEPOSIT_CONFIRMED` and to `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMED` to `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_TRIGGERED` to `DEPOSIT_POSTING_COMPLETED` and to `DEPOSIT_POSTING_FAILED`, `DEPOSIT_POSTING_FAILED` to `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_POSTING_COMPLETED` to `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_TRIGGERED` to `DEPOSIT_SCREENING_COMPLETED` and to `DEPOSIT_SCREENING_FAILED`, `DEPOSIT_SCREENING_FAILED` to `DEPOSIT_SCREENING_COMPLETED`, `DEPOSIT_SCREENING_COMPLETED` to `DEPOSIT_HELD`, `AWAITING_DEPOSIT` to `EXPIRED` and `EXPIRED` to `DEPOSIT_CONFIRMING`. A listed change that moves the Status publishes it.

#### Scenario: Transition test
- **WHEN** the transition test tries every pair of Stages
- **THEN** exactly the pairs the table lists are allowed and every other pair is refused

#### Scenario: Stage history
- **WHEN** an Exchange is created
- **THEN** its Stage history holds one entry, `AWAITING_DEPOSIT`, at the creation time

#### Scenario: Stage history after a confirmed deposit
- **WHEN** an Exchange's first deposit already has the confirmations its Asset needs
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING` and `DEPOSIT_CONFIRMED`, in that order

#### Scenario: Stage history after a held deposit
- **WHEN** an Exchange's confirmed deposit is screened and held
- **THEN** its Stage history ends with `DEPOSIT_CONFIRMED`, `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_HELD`, in that order

#### Scenario: Stage history after a late deposit
- **WHEN** an Expired Exchange receives its first deposit
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `EXPIRED` and `DEPOSIT_CONFIRMING`, in that order, and a Status change to Confirming is published

#### Scenario: Stage history after a dropped deposit
- **WHEN** an Exchange's deposit is dropped while it is gaining confirmations
- **THEN** its Stage history holds `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING` and `AWAITING_DEPOSIT`, in that order, and a Status change to Waiting is published
