## MODIFIED Requirements

### Requirement: A recorded Posting completes the step; a refused or missing one stops the Exchange for an operator
The Workflow SHALL apply the first Posting result for the reference it is waiting on, once, through an Activity. `POSTED` SHALL move the Exchange to `DEPOSIT_POSTING_COMPLETED`, and the Workflow SHALL then have the deposit screened (exchange-deposit-screening). `REFUSED` SHALL move it to `DEPOSIT_POSTING_FAILED`, record the refused reference, log at ERROR that it waits for an operator, and the deposit SHALL NOT be screened. The Workflow SHALL then wait for the operator's retry (exchange-operator-recovery). A `REFUSED` for the current reference that arrives in `DEPOSIT_POSTING_FAILED`, after a timeout, SHALL be recorded with no change of Stage. While in `DEPOSIT_POSTING_FAILED` the guest read SHALL answer `delayed` true. Every Posting Stage SHALL read as Confirming.

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `DEPOSIT_POSTING_TRIGGERED` receives `POSTED` for its reference
- **THEN** the Exchange moves to `DEPOSIT_POSTING_COMPLETED` and then to `DEPOSIT_SCREENING_TRIGGERED`, and reads as Confirming

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its reference
- **THEN** the Exchange is in `DEPOSIT_POSTING_FAILED`, reads as Confirming with `delayed` true, no screening request is published, and the Workflow is still running

#### Scenario: Refusal after a timeout
- **WHEN** the deposit Posting's wait timed out and ledger-service then refuses that Posting
- **THEN** the Exchange stays in `DEPOSIT_POSTING_FAILED` and the operator's retry uses `{exchangeId}:DEPOSIT_POSTING_TRIGGERED:2`

#### Scenario: Same result twice
- **WHEN** the Workflow receives the same Posting result twice
- **THEN** its Activity runs once for it, and one screening request is published
