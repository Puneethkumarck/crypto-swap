## MODIFIED Requirements

### Requirement: A funding address that cannot be read stops the Exchange for an operator
When the Activity that requests the sweep has failed for good and the sweep was not requested, an Activity SHALL move the Exchange to `SWEEP_FAILED` with no sweep transfer, publish the Status change to Exchanging, and log at ERROR, with the failure, that it waits for an operator. The guest read SHALL answer `delayed` true, and the Workflow SHALL wait for an operator's order (exchange-operator-recovery). When the Exchange is already in `SWEEP_FAILED` with no sweep transfer, because an operator's retry failed the same way, it SHALL stay there, logged at ERROR, and wait for the next order. When an earlier attempt did request the sweep, that Activity SHALL change nothing and the Workflow SHALL wait for the sweep's result as usual.

#### Scenario: Exchange stopped
- **WHEN** venue-service refuses the funding-address read of an Exchange whose deposit screening let it proceed
- **THEN** the Exchange is in `SWEEP_FAILED` with no sweep transfer, reads as Exchanging with `delayed` true, one Status change to Exchanging is published, no transfer request is published, and the Workflow is still running

#### Scenario: Retry fails the same way
- **WHEN** an operator's retry of that Exchange meets the same refusal
- **THEN** the Exchange stays in `SWEEP_FAILED` with no sweep transfer, an ERROR line names it, and the Workflow waits for the next order

#### Scenario: Sweep requested by an attempt that then failed
- **WHEN** the Activity has failed for good but an earlier attempt moved the Exchange to `SWEEP_TRIGGERED`
- **THEN** the Exchange is unchanged, and the Workflow waits for the sweep's result and applies it

#### Scenario: Stop run twice
- **WHEN** the Activity that stops the Exchange runs again
- **THEN** the Exchange and the outbox are as after its first run
