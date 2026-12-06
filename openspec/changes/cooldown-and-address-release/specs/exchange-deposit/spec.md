# Spec Delta

## MODIFIED Requirements

### Requirement: The expiry applies again after a drop
Once a drop returns an Exchange to Waiting, its Workflow SHALL wait for a deposit until the Exchange's original deposit deadline, and SHALL then expire it as any Waiting Exchange, with its late-deposit window measured from that deadline.

#### Scenario: Drop before the deadline, no new deposit
- **WHEN** a deposit is dropped 2 hours after the start of a Workflow whose deadline is 24 hours away, on Temporal's time-skipping test environment, and no other deposit comes
- **THEN** the Exchange is Waiting 23 hours after the start and Expired 24 hours after it

#### Scenario: Drop after the deadline
- **WHEN** a deposit made before the deadline is dropped after the deadline has passed
- **THEN** the Exchange moves to Waiting and at once to Expired, and the Status changes to Waiting and then Expired are published

#### Scenario: Drop of a late deposit
- **WHEN** an Expired Exchange's late deposit, received 3 days after its deadline, is dropped a day later
- **THEN** the Exchange is Expired again, its Stage history ends with `EXPIRED`, `DEPOSIT_CONFIRMING`, `AWAITING_DEPOSIT` and `EXPIRED`, and its cooldown starts 7 days after the deadline if no other deposit comes

#### Scenario: New deposit after the drop
- **WHEN** a deposit of another transfer arrives after a drop returned the Exchange to Waiting
- **THEN** it is recorded as the Exchange's deposit and the Exchange moves to Confirming
