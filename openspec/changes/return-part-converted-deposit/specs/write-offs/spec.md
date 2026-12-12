## MODIFIED Requirements

### Requirement: A converted return's shortfall write-off signals its Exchange
When a write-off whose origin is a converted return's shortfall (`{exchangeId}:VENUE_RETURN_SHORTFALL`, numbered or not) is posted or rejected, exchange-service SHALL signal that Exchange's Workflow through the outbox, in the transaction that records the change, with the origin and whether it was posted or rejected. A Posting recorded after an operator retried a refused one SHALL signal it as posted, under the same origin. A refused Posting SHALL NOT signal it. No other write-off SHALL signal a Workflow.

#### Scenario: Shortfall write-off posted
- **WHEN** ledger-service records the Posting of the write-off with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`
- **THEN** the Exchange's Workflow receives one signal that it was posted

#### Scenario: Shortfall write-off posted after a refused Posting is retried
- **WHEN** ledger-service refuses the shortfall write-off's Posting, an operator retries it, and ledger-service records the Posting under `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:2`
- **THEN** no signal follows the refusal, the Exchange's Workflow receives one signal that it was posted with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, and the return goes on to the withdrawal

#### Scenario: Other write-off
- **WHEN** the write-off of a deposit dropped after its return is posted
- **THEN** no Workflow is signalled
