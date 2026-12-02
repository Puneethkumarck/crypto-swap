# Spec Delta

## MODIFIED Requirements

### Requirement: A proceed result completes screening
When the Workflow receives a proceed decision for the reference it is waiting on, an Activity SHALL move the Exchange to `DEPOSIT_SCREENING_COMPLETED`. Its Status SHALL stay Confirming, and that Activity SHALL publish no Status change. The Workflow SHALL then sweep the deposit to the Venue (exchange-sweep), which moves the Exchange to Exchanging.

#### Scenario: Clear deposit
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` receives proceed for its reference
- **THEN** the Exchange passes `DEPOSIT_SCREENING_COMPLETED`, the Activity that applies the decision publishes no Status change, and the Workflow requests the sweep

### Requirement: Business tests play screening results as events
The business tests SHALL read the deposit screening request exchange-service publishes, publish compliance-service's result on its result topic as compliance-service would, and assert on what the public API answers and on the records on the Status topic.

#### Scenario: Clear deposit end to end
- **WHEN** a business test confirms an Exchange's deposit, publishes ledger-service's recorded result, reads its screening request and publishes proceed for its reference
- **THEN** a sweep request for the Exchange is published, the public API answers Exchanging, and the Status topic carries no Verifying record

#### Scenario: Flagged deposit end to end
- **WHEN** a business test confirms an Exchange's deposit, publishes ledger-service's recorded result, reads its screening request and publishes hold for its reference
- **THEN** the public API answers Verifying with the reason `DEPOSIT_SCREENING`, and the Status topic carries a Verifying record keyed by the Exchange ID
