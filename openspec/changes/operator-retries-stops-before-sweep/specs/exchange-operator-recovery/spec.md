## MODIFIED Requirements

### Requirement: An operator orders a retry or a return
`POST /ops/v1/exchanges/{exchangeId}/recovery` SHALL take an operator's order for a stopped Exchange. It needs an operator's key, the `Idempotency-Key` header and a body of an `action` (`RETRY`, `RETURN` or `REFUND`) and a `reason` (not blank, at most 255 characters, well-formed Unicode). It SHALL answer 200 with the Exchange as `GET /ops/v1/exchanges/{exchangeId}` shows it, and 404 `CSW-EXC-0019` for an unknown Exchange.

#### Scenario: Retry ordered
- **WHEN** operator `ops-alice` posts `RETRY` with reason `Ledger fixed` and `Idempotency-Key: retry-1` for an Exchange in `SWEEP_POSTING_FAILED`
- **THEN** the answer is 200 with the Exchange, and its Workflow is signalled

#### Scenario: Refund ordered
- **WHEN** operator `ops-alice` posts `REFUND` with reason `Sweep cannot be sent` for an Exchange in `SWEEP_FAILED` whose sweep failed
- **THEN** the answer is 200 with the Exchange, and its Workflow is signalled

#### Scenario: Missing reason
- **WHEN** an operator posts an order with a blank reason, or with no action
- **THEN** the answer is 400 and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** an operator posts an order for an Exchange ID that names no Exchange
- **THEN** the answer is 404 with error code `CSW-EXC-0019`

### Requirement: An order is offered only where its action applies
A `RETRY` SHALL be offered in each Stage the stop requirements list, after the sweep and before it. A `RETURN` SHALL be offered where the return requirements say, and a `REFUND` where the refund from custody requirement says. Any other order, and any order while an earlier one for the same stop has not been carried out, SHALL answer 409 `CSW-EXC-0037` and change nothing.

#### Scenario: Exchange not stopped
- **WHEN** an operator orders a retry for an Exchange in `PAYOUT_TRIGGERED`, or a Finished one
- **THEN** the answer is 409 with error code `CSW-EXC-0037` and nothing changes

#### Scenario: Stop before the sweep
- **WHEN** an operator orders a retry for an Exchange in `SWEEP_FAILED` or `DEPOSIT_POSTING_FAILED`
- **THEN** the answer is 200 and the Workflow carries the retry out

#### Scenario: Return before the sweep
- **WHEN** an operator orders a `RETURN` for an Exchange in `SWEEP_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Second order before the first is carried out
- **WHEN** an operator orders a retry under `retry-2` while a retry ordered under `retry-1` for the same stop has not yet been carried out
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

## ADDED Requirements

### Requirement: A stop before the sweep waits for an operator
When a step before the sweep stops in `DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_FAILED`, `SWEEP_FAILED`, `HOLDING_MOVE_FAILED`, `REFUND_FAILED` or `REFUND_POSTING_FAILED`, the stop SHALL be logged at ERROR. The Workflow SHALL wait, with no timeout, for the step's late result or an operator's order, and SHALL NOT end. A late result SHALL be applied as #40 says, and an order not yet carried out SHALL then lapse.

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
- **THEN** the Exchange is back in the refund's `_TRIGGERED` Stage and custody-service is sent the refund for the same amount and Refund Address under `{exchangeId}:REFUND_TRIGGERED:2`

#### Scenario: Unrequested refund retried
- **WHEN** the refund's fee read failed for good and an operator's retry is carried out
- **THEN** the refund is requested again from its start, reading the fee again

#### Scenario: Refused refund Posting retried
- **WHEN** ledger-service refused the refund Posting and an operator's retry is carried out
- **THEN** the Exchange is in `REFUND_POSTING_TRIGGERED` and ledger-service is sent the refund Posting under `{exchangeId}:REFUND_POSTING_TRIGGERED:2`

### Requirement: An operator refunds a deposit that was not swept from custody
A `REFUND` SHALL be offered in `SWEEP_FAILED` once the sweep has failed or was never requested, not while it has no result. It SHALL refund the deposit from custody as a deposit outside the limits is refunded (exchange-refund), with reason `EXCHANGE_FAILED`. With no Refund Address on file it SHALL wait in `REFUND_ADDRESS_MISSING`, then go to the holding wallet (unclaimed-funds). No Refund Address screening applies until #183 lands.

#### Scenario: Refund of a failed sweep
- **WHEN** an Exchange with Refund Address `bc1qrefund` stopped in `SWEEP_FAILED` after its sweep of 0.5 BTC failed, an operator orders a `REFUND`, and custody-service estimates the fee at 0.0001 BTC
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

### Requirement: Each order before the sweep is in the operator audit trail
Each order SHALL be recorded as an operator action with its key, in the transaction that records the order (ADR-0026). A retry SHALL be recorded as `RETRY_STEP`, and a refund as `REFUND_FROM_CUSTODY`.

#### Scenario: Refund recorded
- **WHEN** operator `ops-alice` orders a `REFUND` under `Idempotency-Key: refund-1`
- **THEN** one operator action `REFUND_FROM_CUSTODY` by `ops-alice` for the Exchange is recorded with that key and the reason

### Requirement: Business tests play a retry, a refund and a released address before the sweep
Business tests SHALL play each of these through the Ops Console route, with other services' answers played as Kafka events:

- a refused deposit Posting, retried and recorded under `:2`, which goes on to screening;
- a failed sweep refunded from custody to the Refund Address;
- a move to the holding wallet that failed while a Guest's late address was held, released by an operator and refunded from the Deposit Address.

#### Scenario: Retry, refund and release
- **WHEN** the business tests run
- **THEN**:
  - ledger-service received the deposit Posting under `:2`;
  - custody-service received a `REFUND` request for the deposit that was not swept;
  - custody-service received a `REFUND` request to the released address, not a `REFUND_FROM_HOLDING`;
  - the guest read no longer answers `ADDRESS_HELD`.
