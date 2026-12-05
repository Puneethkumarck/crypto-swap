## MODIFIED Requirements

### Requirement: A proceed result completes screening
When the Workflow receives a proceed decision for the reference it is waiting on, an Activity SHALL move the Exchange to `DEPOSIT_SCREENING_COMPLETED`. Its Status SHALL stay Confirming, and that Activity SHALL publish no Status change. The Workflow SHALL then check the amount received against the pair's limits (exchange-refund): within them it SHALL sweep the deposit to the Venue (exchange-sweep), which moves the Exchange to Exchanging; outside them it SHALL refund the deposit (exchange-refund), which moves the Exchange to Failed.

#### Scenario: Clear deposit
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` whose amount received is within the pair's limits receives proceed for its reference
- **THEN** the Exchange passes `DEPOSIT_SCREENING_COMPLETED`, the Activity that applies the decision publishes no Status change, and the Workflow requests the sweep

#### Scenario: Clear deposit outside the limits
- **WHEN** the Workflow of an Exchange in `DEPOSIT_SCREENING_TRIGGERED` whose amount received is above the pair's maximum receives proceed for its reference
- **THEN** the Exchange passes `DEPOSIT_SCREENING_COMPLETED` and the Workflow requests the refund, not the sweep
