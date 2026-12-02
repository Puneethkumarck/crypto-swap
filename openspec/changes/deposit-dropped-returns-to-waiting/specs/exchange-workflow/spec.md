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

### Requirement: The Workflow starts in Waiting and arms the expiry timer
The Exchange Workflow SHALL start with the Exchange in Status Waiting. It SHALL wait for a deposit signal or for a durable timer that fires at the Exchange's deposit deadline, whichever comes first, the deadline taken from the start entry rather than from when the start ran, so a start that lags creation does not move the deadline. Once a deposit is recorded, the deadline SHALL no longer apply, unless a drop of that deposit returns the Exchange to Waiting; the deadline then applies again from the start (exchange-deposit). Workflow code SHALL take its time from Temporal.

#### Scenario: Timer armed to the deadline
- **WHEN** a Workflow starts for an Exchange whose deadline is 24 hours away, on Temporal's time-skipping test environment
- **THEN** the Exchange is not expired 23 hours later and is expired 24 hours later

#### Scenario: Start that lags creation
- **WHEN** a Workflow starts 1 hour after its Exchange was created
- **THEN** its timer fires at the Exchange's deadline, 23 hours after the start

#### Scenario: Deadline already passed
- **WHEN** a Workflow starts after its Exchange's deadline
- **THEN** the Exchange is expired at once

#### Scenario: Deposit before the deadline
- **WHEN** a deposit is signalled 2 hours after the start of a Workflow whose deadline is 24 hours away, and its confirmations are not yet reached
- **THEN** the Exchange is not expired, and the Workflow is still running 30 hours after its start, waiting for confirmations
