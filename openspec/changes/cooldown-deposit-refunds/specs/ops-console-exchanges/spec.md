## MODIFIED Requirements

### Requirement: The Exchange view lists its extra deposits
The Ops Console's Exchange view SHALL list each extra deposit with its ID, kind (`IRREGULAR` or `COOLDOWN`), transfer ID, transaction hash, amount and Asset, confirmations reached and needed, state, whether it counts as open, whether it is below the minimum, whether it is delayed, and its return when one was ordered: attempt, destination, amount sent, amount withheld, state and hash. The view SHALL also answer the Exchange's own Status beside its Status.

#### Scenario: Exchange with an extra deposit
- **WHEN** an operator views an Exchange that has one extra deposit waiting for a return order
- **THEN** the answer lists it with its kind `IRREGULAR`, its state `DEPOSIT_POSTING_COMPLETED`, counting as open, and no return

#### Scenario: Exchange with a cooldown deposit
- **WHEN** an operator views a Finished Exchange whose cooldown deposit is screening
- **THEN** the answer lists it with its kind `COOLDOWN`, its state `SCREENING_TRIGGERED`, not counting as open, and the Exchange's Status is Finished
