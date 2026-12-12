# Spec Delta

## MODIFIED Requirements

### Requirement: A stop before the sweep waits for an operator
When a step before the sweep stops in `DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_FAILED`, `SWEEP_FAILED`, `HOLDING_MOVE_FAILED`, `REFUND_SCREENING_FAILED`, `REFUND_FAILED` or `REFUND_POSTING_FAILED`, the stop SHALL be logged at ERROR. The Workflow SHALL wait, with no timeout, for the step's late result or an operator's order, and SHALL NOT end. A late result SHALL be applied as #40 says, and an order not yet carried out SHALL then lapse.

#### Scenario: Refused deposit Posting
- **WHEN** ledger-service refuses the deposit Posting
- **THEN** the Exchange is in `DEPOSIT_POSTING_FAILED`, reads as Confirming with `delayed` true, and its Workflow is still running with no screening requested

#### Scenario: Failed sweep
- **WHEN** custody-service reports the sweep failed
- **THEN** the Exchange is in `SWEEP_FAILED` and its Workflow is still running days later

#### Scenario: Limits that could not be read
- **WHEN** the amount check fails for good
- **THEN** the Exchange is in `SWEEP_FAILED` with no sweep transfer and its Workflow waits for an operator

#### Scenario: Late sweep result beside a retry order
- **WHEN** the sweep timed out, an operator orders a retry, and the sweep's completed result reaches the Workflow before the order is carried out
- **THEN** the result is applied, the Venue credit is requested, and no second sweep request is published

### Requirement: A retry before the sweep requests the step the stop needs
A retry SHALL depend on how the step stopped:

- **Timed out:** requested again under its own reference, with its timeout again.
- **Refused or failed:** requested under the next attempt's reference (`:2`, `:3` and so on), built again from the Exchange, the attempt saved before the request is published.
- **Never requested** (a read failed for good): requested again from its start.

#### Scenario: Refused deposit Posting retried
- **WHEN** ledger-service refused the deposit Posting and an operator's retry is carried out
- **THEN** the Exchange is in `DEPOSIT_POSTING_TRIGGERED` and ledger-service is sent the deposit Posting under `{exchangeId}:DEPOSIT_POSTING_TRIGGERED:2`

#### Scenario: Timed-out deposit Posting retried
- **WHEN** the deposit Posting's wait timed out and an operator's retry is carried out
- **THEN** ledger-service is sent the same Posting under `{exchangeId}:DEPOSIT_POSTING_TRIGGERED`

#### Scenario: Timed-out screening retried
- **WHEN** the screening's wait timed out and an operator's retry is carried out
- **THEN** the Exchange is in `DEPOSIT_SCREENING_TRIGGERED` and compliance-service is sent the same screening request under `{exchangeId}:DEPOSIT_SCREENING_TRIGGERED`, which recovers a request that was lost

#### Scenario: Failed sweep retried
- **WHEN** custody-service reported the sweep failed and an operator's retry is carried out
- **THEN** the Exchange is in `SWEEP_TRIGGERED`, its sweep transfer is replaced by one requested under `{exchangeId}:SWEEP_TRIGGERED:2` for the same amount and funding address, and custody-service is sent that transfer request

#### Scenario: Timed-out sweep retried
- **WHEN** the sweep timed out and an operator's retry is carried out
- **THEN** custody-service is sent the same sweep request under `{exchangeId}:SWEEP_TRIGGERED`

#### Scenario: Unrequested sweep retried
- **WHEN** the Exchange stopped in `SWEEP_FAILED` with no sweep transfer and an operator's retry is carried out
- **THEN** the amount received is checked again, and the Exchange goes on to its sweep, its approval or its refund as the check decides

#### Scenario: Failed move retried
- **WHEN** custody-service reported the move to the holding wallet failed and an operator's retry is carried out
- **THEN** the Exchange is in `HOLDING_MOVE_TRIGGERED` and custody-service is sent the move for the same amount under `{exchangeId}:HOLDING_MOVE_TRIGGERED:2`

#### Scenario: Unrequested move retried
- **WHEN** the move's fee read failed for good and an operator's retry is carried out
- **THEN** the Exchange is back in `REFUND_ADDRESS_MISSING` and the move is requested again at once, reading the fee again

#### Scenario: Failed refund retried
- **WHEN** custody-service reported the refund failed and an operator's retry is carried out
- **THEN** the Refund Address is screened again first (refund-screening); once screening proceeds the Exchange is back in the refund's `_TRIGGERED` Stage and custody-service is sent the refund for the same amount and Refund Address under `{exchangeId}:REFUND_TRIGGERED:2`

#### Scenario: Unrequested refund retried
- **WHEN** the refund's fee read failed for good and an operator's retry is carried out
- **THEN** the refund is requested again from its start, reading the fee again

#### Scenario: Refused refund Posting retried
- **WHEN** ledger-service refused the refund Posting and an operator's retry is carried out
- **THEN** the Exchange is in `REFUND_POSTING_TRIGGERED` and ledger-service is sent the refund Posting under `{exchangeId}:REFUND_POSTING_TRIGGERED:2`

#### Scenario: Stopped screening retried
- **WHEN** the screening before a refund was refused or timed out and an operator's retry is carried out
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED` and compliance-service is sent a screening under the next number

### Requirement: An operator refunds a deposit that was not swept from custody
A `REFUND` SHALL be offered in `SWEEP_FAILED` once the sweep has failed or was never requested, not while it has no result. It SHALL refund the deposit from custody as a deposit outside the limits is refunded (exchange-refund), with reason `EXCHANGE_FAILED`. With no Refund Address on file it SHALL wait in `REFUND_ADDRESS_MISSING`, then go to the holding wallet (unclaimed-funds). The Refund Address on file SHALL be screened first (refund-screening).

#### Scenario: Refund of a failed sweep
- **WHEN** an Exchange with Refund Address `bc1qrefund` stopped in `SWEEP_FAILED` after its sweep of 0.5 BTC failed, an operator orders a `REFUND`, screening proceeds for `bc1qrefund`, and custody-service estimates the fee at 0.0001 BTC
- **THEN** the Exchange moves to `REFUND_TRIGGERED`, reads Failed with `failedReason` `EXCHANGE_FAILED`, and custody-service is sent a `REFUND` of 0.4999 BTC to `bc1qrefund` under `{exchangeId}:REFUND_TRIGGERED`

#### Scenario: Refund with no Refund Address
- **WHEN** an operator orders a `REFUND` for an Exchange in `SWEEP_FAILED` with no Refund Address
- **THEN** the Exchange moves to `REFUND_ADDRESS_MISSING` and reads Refund Pending

#### Scenario: Sweep still without a result
- **WHEN** the sweep timed out with no result and an operator orders a `REFUND`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Refund at another stop
- **WHEN** an operator orders a `REFUND` for an Exchange in `DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_FAILED` or `VENUE_ORDER_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`
