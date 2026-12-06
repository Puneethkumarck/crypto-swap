# Spec Delta

## MODIFIED Requirements

### Requirement: The payout Posting's result completes the Exchange or alerts an operator
ledger-service's result for the payout Posting SHALL reach the Workflow by its reference, within `EXCHANGE_POSTING_TIMEOUT`. `POSTED` SHALL move the Exchange to `PAYOUT_POSTING_COMPLETED`. `REFUSED`, or no result in time, SHALL move it to `PAYOUT_POSTING_FAILED` and log at ERROR for an operator; a later `POSTED` still completes the step. The Guest's coins have arrived, so every payout Posting Stage SHALL read as Finished with `delayed` false. Once the result is applied, `POSTED` or `REFUSED`, the Deposit Address cooldown SHALL start (deposit-address-cooldown).

#### Scenario: Recorded
- **WHEN** the Workflow waiting on the payout Posting receives `POSTED` for its reference
- **THEN** the Exchange is in `PAYOUT_POSTING_COMPLETED`, reads as Finished with `delayed` false, and its cooldown starts

#### Scenario: Refused
- **WHEN** it receives `REFUSED` for that reference
- **THEN** the Exchange is in `PAYOUT_POSTING_FAILED`, reads as Finished with `delayed` false, an ERROR line names the Exchange, and its cooldown starts

#### Scenario: No result in time
- **WHEN** no result for the payout Posting arrives within the Posting timeout
- **THEN** the Exchange is in `PAYOUT_POSTING_FAILED`, and a later `POSTED` moves it to `PAYOUT_POSTING_COMPLETED`
