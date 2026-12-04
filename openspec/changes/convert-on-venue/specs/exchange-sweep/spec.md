## MODIFIED Requirements

### Requirement: The sweep Posting's result completes the step or stops the Exchange
ledger-service's result for the sweep Posting SHALL reach the Workflow through the Posting result consumer, matched by its reference. `POSTED` SHALL move the Exchange to `SWEEP_POSTING_COMPLETED`, and the conversion on the Venue follows (exchange-conversion). `REFUSED` SHALL move it to `SWEEP_POSTING_FAILED`, log at ERROR that it waits for an operator, and the guest read SHALL answer `delayed` true; no Venue Order SHALL be requested and the Workflow SHALL go no further (#40).

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `SWEEP_POSTING_TRIGGERED` receives `POSTED` for its sweep Posting reference
- **THEN** the Exchange passes `SWEEP_POSTING_COMPLETED`, reads as Exchanging with `delayed` false, and its first Venue Order is requested

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its sweep Posting reference
- **THEN** the Exchange is in `SWEEP_POSTING_FAILED`, reads as Exchanging with `delayed` true, no Venue Order is requested, and the Workflow completes

#### Scenario: Deposit Posting result does not answer the sweep Posting
- **WHEN** the Workflow waiting on its sweep Posting receives a Posting result for the deposit Posting's reference
- **THEN** it changes nothing and the Workflow keeps waiting
