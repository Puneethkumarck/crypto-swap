## MODIFIED Requirements

### Requirement: The cooldown starts when the Exchange is finished with its address
The Workflow SHALL start the cooldown once the payout's Posting result is applied (Finished), once the refund's Posting result is applied (Refunded), when an Expired Exchange's late-deposit window ends with no deposit recorded, once the Posting result of an unclaimed deposit's move to the holding wallet is applied, and when the holding-move timer finds the deposit too small to move (`REFUND_UNAVAILABLE`, unclaimed-funds). A refund from the holding wallet SHALL start no second cooldown. An Activity SHALL record when the cooldown ends, the time of its injected clock plus the configured cooldown, and SHALL answer that time. No Stage SHALL change and no Status change SHALL be published.

#### Scenario: Cooldown from Finished
- **WHEN** the Workflow of an Exchange applies `POSTED` for its payout Posting at 10:00, with a cooldown of 7 days
- **THEN** the Exchange records a cooldown ending 7 days after 10:00, stays in `PAYOUT_POSTING_COMPLETED` and reads as Finished, and no Status change is published

#### Scenario: Cooldown from a refused payout Posting
- **WHEN** the Workflow applies `REFUSED` for the payout Posting
- **THEN** the Exchange stays in `PAYOUT_POSTING_FAILED`, reads as Finished, and records a cooldown

#### Scenario: Cooldown from Refunded
- **WHEN** the Workflow applies the result of the refund's Posting
- **THEN** the Exchange stays in `REFUND_POSTING_COMPLETED` or `REFUND_POSTING_FAILED`, reads as Refunded, and records a cooldown

#### Scenario: Cooldown from the end of the late-deposit window
- **WHEN** 7 days pass after an Exchange's deposit deadline with no deposit, on Temporal's time-skipping test environment
- **THEN** the Exchange stays Expired and records a cooldown, and the Workflow is still running

#### Scenario: No cooldown while the Exchange stops for an operator or waits
- **WHEN** a Workflow ends because a Posting was refused, screening held the deposit, the sweep, a Venue Order, the payout or the refund failed or could not be requested, or there is nothing to refund other than at the holding-move timer, or it waits for a Refund Address before the holding-move timer
- **THEN** no cooldown is recorded and no release is requested

#### Scenario: Start Activity run twice
- **WHEN** the Activity that starts the cooldown runs again for the same Exchange, a day later
- **THEN** the Exchange is as after its first run and the Activity answers the same end

#### Scenario: Start refused in another Stage
- **WHEN** the Activity that starts the cooldown runs for an Exchange in `SWEEP_TRIGGERED`, or for an Expired Exchange whose late-deposit window has not ended
- **THEN** it records nothing and fails, and is retried

#### Scenario: Cooldown after the move to the holding wallet
- **WHEN** the Workflow applies the result of the Posting of an unclaimed deposit's move to the holding wallet
- **THEN** the Exchange stays in `HOLDING_POSTING_COMPLETED` or `HOLDING_POSTING_FAILED`, reads as Refund Pending, records a cooldown, and the Workflow still waits for the Refund Address

#### Scenario: Cooldown when the deposit is too small to move
- **WHEN** the holding-move timer finds the deposit no larger than twice the fee estimate
- **THEN** the Exchange is in `REFUND_UNAVAILABLE` and records a cooldown
