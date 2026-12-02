# exchange-workflow Specification

## Purpose

Defines the Exchange's internal Stage and Guest-facing Status, the table of Stage changes the Exchange record allows, and the Exchange Workflow on Temporal that drives the lifecycle from creation (ADR-0005, ADR-0011, ADR-0024).

## Requirements

### Requirement: Every Stage maps to exactly one Status
The Exchange SHALL have an internal Stage and a Guest-facing Status. Every Stage SHALL map to exactly one Status. An Exchange is created in Stage `AWAITING_DEPOSIT`, whose Status is `WAITING`. The Status SHALL be one of `WAITING`, `CONFIRMING`, `EXCHANGING`, `SENDING`, `FINISHED`, `AWAITING_APPROVAL`, `VERIFYING`, `FAILED`, `REFUND_PENDING`, `REFUNDED` and `EXPIRED`. Only the Status SHALL leave exchange-service's guest routes.

#### Scenario: Stage-to-Status test
- **WHEN** the Stage-to-Status test runs over every Stage
- **THEN** each Stage maps to exactly one Status, and `AWAITING_DEPOSIT` maps to `WAITING`

### Requirement: The Exchange record allows only listed Stage changes
The Exchange aggregate SHALL hold its Stage changes in one state machine table and SHALL refuse any Stage change the table does not list, with a retryable exception. The record SHALL keep every Stage it has had, with the time from the injected clock. This change lists no transition out of `AWAITING_DEPOSIT`; #18 and #29 add them.

#### Scenario: Transition test
- **WHEN** the transition test tries every pair of Stages
- **THEN** exactly the pairs the table lists are allowed and every other pair is refused

#### Scenario: Stage history
- **WHEN** an Exchange is created
- **THEN** its Stage history holds one entry, `AWAITING_DEPOSIT`, at the creation time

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
The Exchange Workflow SHALL start with the Exchange in Status Waiting. It SHALL arm a durable timer that fires at the Exchange's deposit deadline, taken from the start entry rather than from when the start ran, so a start that lags creation does not move the deadline. Workflow code SHALL take its time from Temporal. What the Workflow does when the timer fires is #29.

#### Scenario: Timer armed to the deadline
- **WHEN** a Workflow starts for an Exchange whose deadline is 24 hours away, on Temporal's time-skipping test environment
- **THEN** the Workflow is still running 23 hours later and has completed its wait 24 hours later

#### Scenario: Start that lags creation
- **WHEN** a Workflow starts 1 hour after its Exchange was created
- **THEN** its timer fires at the Exchange's deadline, 23 hours after the start

#### Scenario: Deadline already passed
- **WHEN** a Workflow starts after its Exchange's deadline
- **THEN** its wait ends at once
