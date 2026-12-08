## MODIFIED Requirements

### Requirement: A hold result holds the Exchange in Verifying
When the Workflow receives a hold decision for the reference it is waiting on, an Activity SHALL move the Exchange to `DEPOSIT_SCREENING_COMPLETED` and then to `DEPOSIT_HELD`, whose Status is Verifying, and SHALL publish one Status change to Verifying. A refuse decision SHALL be applied as a hold: nothing moves without an operator's review. The Workflow SHALL then wait for that review (exchange-review) rather than end.

#### Scenario: Flagged deposit
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` receives hold for its reference
- **THEN** the Exchange reads as Verifying with the reason `DEPOSIT_SCREENING`, its Stage history ends with `DEPOSIT_SCREENING_COMPLETED` and `DEPOSIT_HELD`, and one Status change to Verifying is published

#### Scenario: Refuse decision
- **WHEN** the Workflow receives refuse for its reference
- **THEN** the Exchange reads as Verifying, as for hold

#### Scenario: Held Exchange's Workflow keeps running
- **WHEN** the Exchange has moved to `DEPOSIT_HELD`
- **THEN** its Workflow is still running, waiting for the operator's review, and requests no sweep or refund
