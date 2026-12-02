# exchange-workflow Specification

## Purpose

Defines the Exchange's internal Stage and Guest-facing Status, the table of Stage changes the Exchange record allows, and the Exchange Workflow on Temporal that drives the lifecycle from creation (ADR-0005, ADR-0011, ADR-0024).

## Requirements

### Requirement: Every Stage maps to exactly one Status
The Exchange SHALL have an internal Stage and a Guest-facing Status. Every Stage SHALL map to exactly one Status. An Exchange is created in Stage `AWAITING_DEPOSIT`, whose Status is `WAITING`. `DEPOSIT_CONFIRMING` (a deposit is seen and gaining confirmations), `DEPOSIT_CONFIRMED` (it has the confirmations its Asset needs), `DEPOSIT_POSTING_TRIGGERED` (its Posting in the Ledger is requested), `DEPOSIT_POSTING_COMPLETED` (ledger-service recorded it), `DEPOSIT_POSTING_FAILED` (refused, or no result in time; an operator is waited for), `DEPOSIT_SCREENING_TRIGGERED` (its screening is requested), `DEPOSIT_SCREENING_COMPLETED` (a decision arrived) and `DEPOSIT_SCREENING_FAILED` (no decision in time; an operator is waited for) all map to `CONFIRMING`. `DEPOSIT_HELD` (screening held the deposit for an operator's review) maps to `VERIFYING`. The Status SHALL be one of `WAITING`, `CONFIRMING`, `EXCHANGING`, `SENDING`, `FINISHED`, `AWAITING_APPROVAL`, `VERIFYING`, `FAILED`, `REFUND_PENDING`, `REFUNDED` and `EXPIRED`. Only the Status SHALL leave exchange-service's guest routes.

#### Scenario: Stage-to-Status test
- **WHEN** the Stage-to-Status test runs over every Stage
- **THEN** each Stage maps to exactly one Status, `AWAITING_DEPOSIT` maps to `WAITING`, `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMED`, the three `DEPOSIT_POSTING_*` Stages, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_SCREENING_FAILED` map to `CONFIRMING`, and `DEPOSIT_HELD` maps to `VERIFYING`

### Requirement: The Exchange record allows only listed Stage changes
The Exchange aggregate SHALL hold its Stage changes in one state machine table and SHALL refuse any Stage change the table does not list, with a retryable exception. The record SHALL keep every Stage it has had, with the time from the injected clock. The table lists `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMING` to `DEPOSIT_CONFIRMED`, `DEPOSIT_CONFIRMED` to `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_TRIGGERED` to `DEPOSIT_POSTING_COMPLETED` and to `DEPOSIT_POSTING_FAILED`, `DEPOSIT_POSTING_FAILED` to `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_POSTING_COMPLETED` to `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_TRIGGERED` to `DEPOSIT_SCREENING_COMPLETED` and to `DEPOSIT_SCREENING_FAILED`, `DEPOSIT_SCREENING_FAILED` to `DEPOSIT_SCREENING_COMPLETED`, and `DEPOSIT_SCREENING_COMPLETED` to `DEPOSIT_HELD`; #29 adds the expiry.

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

### Requirement: The Exchange Workflow is started through the outbox
Creating an Exchange SHALL write the Exchange record and a Workflow start entry to exchange-service's transactional outbox in one transaction, keyed by the Exchange ID (ADR-0024). After that transaction commits, the outbox relay SHALL start the Exchange Workflow on Temporal with the Exchange ID as its Workflow ID. The relay SHALL retry until the start succeeds. A start that finds a Workflow with that ID already started, whether running or closed, SHALL count as done and SHALL NOT start a second one. A creation that does not commit SHALL start no Workflow.

#### Scenario: Workflow running after creation
- **WHEN** an Exchange is created
- **THEN** a Workflow whose ID is the Exchange ID is soon running on Temporal

#### Scenario: Start retried
- **WHEN** the first attempt to start the Workflow fails
- **THEN** the relay tries again and the Workflow is started once

#### Scenario: Workflow already started
- **WHEN** the start entry is relayed again after its Workflow was started
- **THEN** the relay counts the start as done, and one Workflow with that ID exists

#### Scenario: Refused creation starts nothing
- **WHEN** creation is refused
- **THEN** no start entry is written and no Workflow is started

### Requirement: The Workflow starts in Waiting and arms the expiry timer
The Exchange Workflow SHALL start with the Exchange in Status Waiting. It SHALL wait for a deposit signal or for a durable timer that fires at the Exchange's deposit deadline, whichever comes first, the deadline taken from the start entry rather than from when the start ran, so a start that lags creation does not move the deadline. Once a deposit is seen, the deadline SHALL no longer end the Workflow's wait. Workflow code SHALL take its time from Temporal. What the Workflow does when the timer fires is #29.

#### Scenario: Timer armed to the deadline
- **WHEN** a Workflow starts for an Exchange whose deadline is 24 hours away, on Temporal's time-skipping test environment
- **THEN** the Workflow is still running 23 hours later and has completed its wait 24 hours later

#### Scenario: Start that lags creation
- **WHEN** a Workflow starts 1 hour after its Exchange was created
- **THEN** its timer fires at the Exchange's deadline, 23 hours after the start

#### Scenario: Deadline already passed
- **WHEN** a Workflow starts after its Exchange's deadline
- **THEN** its wait ends at once

#### Scenario: Deposit before the deadline
- **WHEN** a deposit is signalled 2 hours after the start of a Workflow whose deadline is 24 hours away, and its confirmations are not yet reached
- **THEN** the Workflow is still running 30 hours after its start, waiting for confirmations

### Requirement: The Workflow applies each deposit signal once, in order
The Workflow SHALL apply deposit signals one at a time, in the order received, each through an Activity that records it. It SHALL ignore a signal for the transfer it last applied whose confirmations are not above those applied. It SHALL end its wait for deposits once an Activity reports the deposit confirmed, and SHALL then have the deposit recorded in the Ledger (exchange-deposit) and, once recorded, screened (exchange-deposit-screening). Once a screening result, or a refused Posting, is applied the Workflow completes; the operator's retry of a refused Posting is #40, the sweep is #24 and the operator's review of a held Exchange is #38.

#### Scenario: Confirmations reached
- **WHEN** a Workflow receives deposit signals with 0 and then 2 confirmations for a BTC Exchange
- **THEN** its Activity records each, reports the deposit confirmed after the second, and the Workflow requests the deposit's Posting and waits for its result

#### Scenario: Redelivered signal
- **WHEN** a Workflow receives the same deposit signal twice
- **THEN** its Activity runs once for it

#### Scenario: Screening applied
- **WHEN** the Workflow of a confirmed deposit receives the screening result for its reference
- **THEN** its Activity applies the result and the Workflow completes
