# exchange-operator-recovery Specification

## Purpose

How an Exchange that stopped after its deposit was swept to the Venue waits for an operator, and how the operator's retry and return orders move it on: the references a retry uses, the return of the deposit from the Venue with its Posting, and a return that waits for a Refund Address.

## Requirements

### Requirement: A stop after the sweep waits for an operator
When a step after the sweep fails, is refused or times out, the Exchange SHALL stop in that step's `_FAILED` Stage: `VENUE_CREDIT_FAILED`, `SWEEP_POSTING_FAILED`, `VENUE_ORDER_FAILED`, `VENUE_ORDER_POSTING_FAILED`, `PAYOUT_FAILED` or `VENUE_RETURN_FAILED`. The stop SHALL be logged at ERROR. The Workflow SHALL then wait, with no timeout, for the step's late result or an operator's order, and SHALL NOT end.

#### Scenario: Failed payout
- **WHEN** venue-service reports the payout's withdrawal failed
- **THEN** the Exchange is in `PAYOUT_FAILED`, reads as Sending with `delayed` true, and its Workflow is still running days later with no further request published

#### Scenario: Refused sweep Posting
- **WHEN** ledger-service refuses the sweep's Posting
- **THEN** the Exchange is in `SWEEP_POSTING_FAILED`, reads as Exchanging with `delayed` true, and waits for an operator

#### Scenario: Venue Order cap reached
- **WHEN** the next Venue Order would pass `EXCHANGE_MAX_VENUE_ORDERS`
- **THEN** the Exchange is in `VENUE_ORDER_FAILED` and waits for an operator

### Requirement: A late result after a timeout is still applied
After a timeout, a result for the reference the Exchange last requested SHALL be applied when it arrives, as ADR-0024 says, and the Workflow SHALL go on from it. A success SHALL move the Exchange on as if it had arrived in time. An operator's order still waiting to be carried out SHALL then lapse and change nothing.

#### Scenario: Late Venue credit
- **WHEN** the Venue credit's wait timed out (`VENUE_CREDIT_FAILED`) and the credit for its reference then arrives
- **THEN** the Exchange moves to `VENUE_CREDIT_COMPLETED` and its sweep Posting is requested

#### Scenario: Late credit beside a retry order
- **WHEN** an operator orders a retry of the timed-out Venue credit, and the credit's result reaches the Workflow before the order is carried out
- **THEN** the result is applied, the Exchange goes on to its sweep Posting, and no second credit request is published

### Requirement: The cause of a stop is recorded and follows a late refusal or failure
The Exchange SHALL record whether a stop came from a timeout or from a refusal or failure. A refusal or failure for the step's current reference that arrives after a timeout SHALL be recorded as the cause, with no change of Stage.

#### Scenario: Refusal after a Posting timeout
- **WHEN** the sweep Posting's wait timed out and ledger-service then refuses that Posting
- **THEN** the Exchange stays in `SWEEP_POSTING_FAILED` and its stop is recorded as a refusal

#### Scenario: Failed withdrawal after a payout timeout
- **WHEN** the payout's wait timed out and venue-service then reports the withdrawal failed
- **THEN** the Exchange stays in `PAYOUT_FAILED` and its payout transfer is recorded as failed with the reason given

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

### Requirement: An order is replayed by its key
A second order with an `Idempotency-Key` already used for the Exchange SHALL change nothing. When its action and reason are the same, the route SHALL answer 200 with the Exchange as it is. When they differ, it SHALL answer 422 with error code `CSW-EXC-0018`.

#### Scenario: Same order again
- **WHEN** an operator posts the same `RETRY` with the same reason and `Idempotency-Key: retry-1` twice
- **THEN** both answers are 200, one order is recorded, one operator action is recorded and the step is requested once

#### Scenario: Same key, another action
- **WHEN** an operator posts `RETURN` under a key already used for a `RETRY` of that Exchange
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

### Requirement: An order commits with its operator action and the Workflow's signal
The order, its operator action and an outbox entry that signals the Exchange's Workflow SHALL be saved in one transaction (ADR-0026). After the commit, the outbox relay SHALL signal the Workflow. A Workflow that has closed SHALL drop the signal, logged at ERROR.

#### Scenario: Operator action cannot be written
- **WHEN** the operator action of an order cannot be written
- **THEN** no order is recorded and no signal is scheduled

#### Scenario: Signal relayed
- **WHEN** an order commits
- **THEN** the Exchange's Workflow receives one operator signal

### Requirement: A retry after a timeout keeps the reference
When the stop came from a timeout, the retry SHALL move the Exchange back to the step's `_TRIGGERED` Stage and publish the same request under the same reference, so the acting service does not act twice. The wait SHALL then have its timeout again.

#### Scenario: Timed-out sweep Posting retried
- **WHEN** the sweep Posting timed out and an operator's retry is carried out
- **THEN** the Exchange is in `SWEEP_POSTING_TRIGGERED` and ledger-service is sent the same Posting request with reference `{exchangeId}:SWEEP_POSTING_TRIGGERED`

#### Scenario: Timed-out Venue credit retried
- **WHEN** the Venue credit timed out and an operator's retry is carried out
- **THEN** the Exchange is in `VENUE_CREDIT_TRIGGERED` and venue-service is sent the same watch request with reference `{exchangeId}:VENUE_CREDIT_TRIGGERED`

#### Scenario: Timed out again
- **WHEN** a retried step's wait passes its timeout again with no result
- **THEN** the Exchange stops again in the step's `_FAILED` Stage and waits for an operator

### Requirement: A retry after a refusal or failure takes a new numbered reference
When the stop came from a refusal or failure, the retry SHALL publish the step's request under the next attempt's reference: the first attempt's reference followed by `:2`, `:3` and so on. The request SHALL be built again from the Exchange as it is now. The attempt number SHALL be saved before the request is published.

#### Scenario: Refused sweep Posting retried
- **WHEN** ledger-service refused the sweep Posting and an operator's retry is carried out
- **THEN** ledger-service is sent the sweep Posting under `{exchangeId}:SWEEP_POSTING_TRIGGERED:2`, and a later refusal of that one makes the next retry use `:3`

#### Scenario: Refused Venue Order Posting retried
- **WHEN** ledger-service refused the Posting of Venue Order 1 and an operator's retry is carried out
- **THEN** ledger-service is sent that order's Posting under `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:1:2`

#### Scenario: Failed payout retried
- **WHEN** venue-service reported the payout failed and an operator's retry is carried out
- **THEN** the Exchange is in `PAYOUT_TRIGGERED`, its payout transfer is replaced by one requested under `{exchangeId}:PAYOUT_TRIGGERED:2`, and venue-service is sent that withdrawal

### Requirement: A Venue Order retry places the order the stop needs
A retry from `VENUE_ORDER_FAILED` SHALL depend on how the last order stopped. A timed-out order SHALL be requested again under its own reference. A failed order SHALL be followed by the next order number for the same amount. At the cap, the next order SHALL be placed for the tradable remainder, one order past the cap.

#### Scenario: Failed order retried
- **WHEN** Venue Order 1 of 0.5 BTC failed and an operator's retry is carried out
- **THEN** Venue Order 2 of 0.5 BTC is requested under `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

#### Scenario: Retry at the cap
- **WHEN** the Exchange stopped at a cap of 5 with a tradable remainder of 0.01 BTC and an operator's retry is carried out
- **THEN** Venue Order 6 of 0.01 BTC is requested, and if it too leaves a tradable remainder the Exchange stops again at the cap

#### Scenario: Timed-out order retried
- **WHEN** Venue Order 2 timed out and an operator's retry is carried out
- **THEN** the same order is requested again under `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

### Requirement: A payout retry requests the payout the stop needs
A retry from `PAYOUT_FAILED` SHALL depend on how the payout stopped. A timed-out payout SHALL be requested again under its own reference. A failed payout SHALL be requested under the next numbered reference, for the amount worked out again. When nothing could be paid out, the payout SHALL be worked out again under the first reference.

#### Scenario: Nothing to pay out, retried
- **WHEN** the Exchange stopped because the payout would not be positive, and an operator's retry is carried out
- **THEN** the payout amount is worked out again and either requested under `{exchangeId}:PAYOUT_TRIGGERED` or, still not positive, the Exchange stops again

#### Scenario: Timed-out payout retried
- **WHEN** the payout timed out and an operator's retry is carried out
- **THEN** venue-service is sent the same withdrawal under `{exchangeId}:PAYOUT_TRIGGERED`

### Requirement: The Venue credit retry only sends its watch again
`VENUE_CREDIT_FAILED` SHALL be reached only by a timeout, so its retry SHALL always use the same reference. It recovers a watch request that was lost. A watch venue-service has given up on publishes nothing, so the Exchange SHALL time out again and wait for an operator.

#### Scenario: Watch given up by venue-service
- **WHEN** the Venue credit is retried and venue-service publishes no credit for the reference
- **THEN** past `EXCHANGE_VENUE_CREDIT_TIMEOUT` the Exchange is in `VENUE_CREDIT_FAILED` again and waits for an operator

### Requirement: The return withdraws the deposit to the Refund Address with no Margin
A return with a Refund Address on file SHALL first screen that address (refund-screening). Once screening proceeds, it SHALL move the Exchange to `VENUE_RETURN_TRIGGERED`, Status Failed, `failedReason` `EXCHANGE_FAILED`. It SHALL publish a `WithdrawCommand` to `venue-withdraw-commands` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, for the swept amount rounded down to the Asset's decimals and at most 8, in the send Asset, to the Refund Address. A Workflow started before the screening was added SHALL request the return at once, as before.

#### Scenario: Return of a BTC deposit
- **WHEN** a swept deposit of 0.5 BTC is returned with Refund Address `bc1qrefund`, and screening proceeds
- **THEN** venue-service is sent a withdrawal of 0.5 BTC to `bc1qrefund` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, and the Exchange reads Failed with `failedReason` `EXCHANGE_FAILED`

#### Scenario: More decimals than a withdrawal takes
- **WHEN** a swept deposit of 0.123456789012 ETH is returned
- **THEN** the withdrawal is of 0.12345678 ETH, and the rest stays owed to the Guest in the Ledger

### Requirement: The return's result is applied
A completed withdrawal under the return's reference SHALL record the hash, the network fee the Venue took from the amount and the amount received, and SHALL move the Exchange to `VENUE_RETURN_COMPLETED`, Status Refunded. A failed one, or `EXCHANGE_PAYOUT_TIMEOUT` passed, SHALL move it to `VENUE_RETURN_FAILED`, Status Failed with `delayed` true, where a retry is offered. The retry of a failed return SHALL screen the Refund Address on file first and send to it under the next attempt's reference (refund-screening); the retry of a timed-out return SHALL repeat the same withdrawal.

#### Scenario: Return completed
- **WHEN** venue-service reports the return completed with hash `abc` and fee 0.0001 BTC on 0.5 BTC
- **THEN** the Exchange reads Refunded, and the guest read's `refund` is `REFUNDED` with 0.4999 BTC and hash `abc`

#### Scenario: Return failed, then retried
- **WHEN** venue-service reports the return failed, an operator's retry is carried out and screening proceeds
- **THEN** venue-service is sent the withdrawal again under `{exchangeId}:VENUE_RETURN_TRIGGERED:2`

### Requirement: A completed return is posted with the payout's legs
A completed return SHALL request its Posting under `{exchangeId}:VENUE_RETURN_POSTING_TRIGGERED`, in the send Asset. It debits `OWED_TO_GUESTS` and credits `VENUE` for the amount received, and debits `NETWORK_FEES` and credits `VENUE` for the fee. It also debits `OWED_TO_GUESTS` and credits `NETWORK_FEES` for the fee, and debits `OWED_TO_GUESTS` and credits `MARGIN` for what rounding the return down to the Venue's decimals left at the Venue, as the payout does. Zero figures SHALL be left out.

#### Scenario: Rounding left at the Venue
- **WHEN** 1.123456789012 ETH was swept and 1.12345678 ETH is returned
- **THEN** the return's Posting also debits `OWED_TO_GUESTS` and credits `MARGIN` for 0.000000009012 ETH

#### Scenario: Return posted
- **WHEN** ledger-service records the return's Posting
- **THEN** the Exchange moves to `VENUE_RETURN_POSTING_COMPLETED`, still Refunded, and its Deposit Address cooldown starts

#### Scenario: Return Posting refused or timed out
- **WHEN** ledger-service refuses the return's Posting, or `EXCHANGE_POSTING_TIMEOUT` passes with no result
- **THEN** the Exchange moves to `VENUE_RETURN_POSTING_FAILED`, still Refunded, logged at ERROR, and its Deposit Address cooldown starts; a late result is still applied

### Requirement: A return with no Refund Address waits on the Venue
A return with no Refund Address on file SHALL move the Exchange to `VENUE_RETURN_ADDRESS_MISSING`, Status Refund Pending, `failedReason` `EXCHANGE_FAILED`, refund state `NO_REFUND_ADDRESS` and `delayed` false. The coins SHALL stay on the Venue: there is no move to the holding wallet and no deadline.

#### Scenario: No Refund Address
- **WHEN** an operator orders the return of an Exchange that has no Refund Address
- **THEN** the Exchange reads Refund Pending, no withdrawal is published, and nothing is moved to the holding wallet however long it waits

### Requirement: An operator's Refund Address sends the waiting return at once
In `VENUE_RETURN_ADDRESS_MISSING`, a Refund Address set through `POST /ops/v1/exchanges/{exchangeId}/refund-address` SHALL become the Exchange's Refund Address, replacing any held Guest address. It SHALL signal the Workflow, which SHALL screen it (refund-screening) and, once screening proceeds, request the return to it.

#### Scenario: Operator sets the address
- **WHEN** an operator sets Refund Address `bc1qrefund` on an Exchange in `VENUE_RETURN_ADDRESS_MISSING`, and screening proceeds
- **THEN** the return is requested to `bc1qrefund` and the Exchange reads Failed

### Requirement: A Guest's Refund Address for a waiting return is held for the operator
In `VENUE_RETURN_ADDRESS_MISSING`, a Guest's Refund Address SHALL be checked as any Refund Address is and recorded as held. It SHALL NOT become the Exchange's Refund Address, and no return SHALL be requested. The guest read SHALL answer refund state `ADDRESS_HELD`. An operator's `RETURN` order SHALL release it.

#### Scenario: Guest gives an address
- **WHEN** a Guest gives Refund Address `bc1qguest` with the action secret for an Exchange in `VENUE_RETURN_ADDRESS_MISSING`
- **THEN** the answer is 200, the Exchange stays Refund Pending with refund state `ADDRESS_HELD`, and no withdrawal is published

#### Scenario: Same address given again
- **WHEN** the Guest posts the same address under the same `Idempotency-Key` again
- **THEN** the answer is 200 and nothing changes

#### Scenario: Operator releases the held address
- **WHEN** an operator orders `RETURN` for that Exchange
- **THEN** `bc1qguest` becomes the Refund Address and the return is requested to it

#### Scenario: Second Guest address
- **WHEN** a Guest gives another address while one is held
- **THEN** the answer is 409 with error code `CSW-EXC-0031` and the held address is kept

### Requirement: Recovery steps change state once when run twice
Each Activity that carries out an order, requests the return or applies its result, Posting or timeout SHALL change the Exchange once when run twice, as every Activity's handler does (ADR-0011).

#### Scenario: Retry carried out twice
- **WHEN** the Activity that carries out a retry runs twice for one order
- **THEN** the step's request is published once

#### Scenario: Return requested twice
- **WHEN** the Activity that requests the return runs twice
- **THEN** one withdrawal request is published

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

### Requirement: The return from the Venue is offered before any conversion, after a part conversion, or after a payout that cannot land
A `RETURN` SHALL be offered from `VENUE_ORDER_FAILED` only when the sweep's Posting was recorded and every forward Venue Order has a result, and then either every order failed (the return before any conversion) or at least one forward order sold part of the deposit while the completed forward orders' proceeds less their Venue fees are positive (the return of a part-converted deposit, which sells back as after the payout). From `PAYOUT_FAILED` it SHALL be offered only when the payout failed (venue-service reported it failed, also after a timeout) or was never requested because the payout amount was not positive, and in either case only while the completed forward orders' proceeds less their Venue fees are positive, so a sell-back can be placed; after a payout timeout with no result it SHALL NOT be offered, since a late payout could still land. From `VENUE_RETURN_ADDRESS_MISSING` it SHALL be offered only while a Guest's Refund Address is held. Every other Stage, including every Stage of a return already ordered, SHALL answer 409 `CSW-EXC-0037`. The order SHALL be recorded in the operator audit trail as `RETURN_FROM_VENUE`.

#### Scenario: Every order failed
- **WHEN** the sweep Posting was recorded, Venue Order 1 failed and an operator orders a return
- **THEN** the answer is 200 and the return is requested with no sell-back

#### Scenario: Part converted
- **WHEN** Venue Order 1 sold 0.3 BTC of 0.5 BTC, Venue Order 2 for the 0.19 BTC tradable remainder failed, and an operator orders a return
- **THEN** the answer is 200, the order is recorded as `RETURN_FROM_VENUE`, and Venue Order 3 selling the proceeds back is requested

#### Scenario: Stopped at the cap
- **WHEN** the Exchange stopped at the cap with a tradable remainder after its orders sold part of the deposit, and an operator orders a return
- **THEN** the answer is 200 and the sell-back is requested

#### Scenario: Orders that sold nothing
- **WHEN** the Exchange stopped at the cap and no forward order sold anything
- **THEN** a return answers 409 with error code `CSW-EXC-0037`

#### Scenario: Sold, but nothing to sell back
- **WHEN** a forward order sold part of the deposit, its proceeds are no more than its Venue fee, and the next order failed
- **THEN** a return answers 409 with error code `CSW-EXC-0037`

#### Scenario: Payout failed
- **WHEN** venue-service reported the payout of a fully converted Exchange failed and an operator orders a return
- **THEN** the answer is 200, the order is recorded as `RETURN_FROM_VENUE`, and the sell-back is requested

#### Scenario: Nothing to pay out
- **WHEN** the Exchange stopped because the payout amount was not positive and an operator orders a return
- **THEN** the answer is 200 and the sell-back is requested

#### Scenario: Nothing to sell back
- **WHEN** the completed forward orders' proceeds are no more than their Venue fees and an operator orders a return from `PAYOUT_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Payout timed out
- **WHEN** the payout passed `EXCHANGE_PAYOUT_TIMEOUT` with no result and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`, and once venue-service reports that payout failed a return is offered

#### Scenario: Stop at the Venue credit or the sweep Posting
- **WHEN** an operator orders a return for an Exchange in `VENUE_CREDIT_FAILED` or `SWEEP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Order with no result
- **WHEN** the last Venue Order timed out with no result and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Return already under way
- **WHEN** an operator orders a return while the sell-back or its write-off is under way or stopped
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

### Requirement: A converted deposit's return reads as a refund from the order on
From an operator's `RETURN` after the payout or after a part conversion, the Exchange SHALL read `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` with the swept amount in the send Asset in every Stage before the withdrawal, stops included. In the Stages of the sell-back, the shortfall and the surplus it SHALL read Failed, with `delayed` true while stopped for an operator; in the Refund Address's screening it SHALL read Refund Pending, as #40's return does. That amount SHALL NOT move with the sell-back's yield. With no Refund Address on file, the order SHALL move the Exchange to `VENUE_RETURN_ADDRESS_MISSING` as #40's return does: Refund Pending, refund state `NO_REFUND_ADDRESS`, a Guest's address held for the operator; and the sell-back SHALL start once an operator sets a Refund Address or releases the held one with a `RETURN`.

#### Scenario: Return ordered with a Refund Address
- **WHEN** an operator orders the return of an Exchange that swept 0.5 BTC and whose payout failed, with a Refund Address on file
- **THEN** the guest read answers Failed with `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` of 0.5 BTC

#### Scenario: Part-converted return ordered with a Refund Address
- **WHEN** an operator orders the return of an Exchange that swept 0.5 BTC and sold 0.3 BTC of it before its next order failed, with a Refund Address on file
- **THEN** the guest read answers Failed with `failedReason` `EXCHANGE_FAILED` and refund `REFUNDING` of 0.5 BTC

#### Scenario: Return ordered with no Refund Address
- **WHEN** an operator orders the return of such an Exchange with no Refund Address on file
- **THEN** the Exchange reads Refund Pending with refund state `NO_REFUND_ADDRESS`, no sell-back is requested, and an operator's Refund Address starts it

### Requirement: The sell-back is a Venue Order in the reverse direction
The return SHALL sell the receive Asset back for the send Asset with a Venue Order for the completed forward orders' proceeds less their Venue fees, numbered after the forward orders and requested under `{exchangeId}:VENUE_ORDER_TRIGGERED:{n}` on `venue-order-commands`, with its result applied as any Venue Order's. A completed sell-back SHALL request its Posting under `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:{n}`, with the legs of any Venue Order's Posting (`OWED_TO_GUESTS` debit and `VENUE` credit for the amount sold, `VENUE` debit and `OWED_TO_GUESTS` credit for the proceeds, `VENUE_FEES` debit and `VENUE` credit for its fee, `OWED_TO_GUESTS` debit and `MARGIN` credit for an unsellable leftover). The first sell-back's Posting SHALL also withhold the forward orders' Venue fees: `OWED_TO_GUESTS` debit and `VENUE_FEES` credit in the receive Asset. Zero figures SHALL be left out.

#### Scenario: Sell-back of a BTC→USDT Exchange
- **WHEN** an operator orders the return of an Exchange whose one forward order sold 1 BTC for 50 000 USDT with a 50 USDT fee
- **THEN** venue-service is sent Venue Order 2 selling 49 950 USDT for BTC under `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

#### Scenario: Sell-back posted
- **WHEN** Venue Order 2 sold 49 950 USDT for 0.98 BTC with a fee of 0.001 BTC
- **THEN** ledger-service is sent the Posting under `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:2` with `OWED_TO_GUESTS`→`VENUE` 49 950 USDT, `VENUE`→`OWED_TO_GUESTS` 0.98 BTC, `VENUE_FEES`←`VENUE` 0.001 BTC and `OWED_TO_GUESTS`→`VENUE_FEES` 50 USDT

### Requirement: A stopped sell-back waits for an operator's retry
A rejected sell-back, a sell-back that leaves a tradable remainder once its Posting is recorded, a sell-back with no result by `EXCHANGE_VENUE_ORDER_TIMEOUT`, and a refused or timed-out sell-back Posting SHALL stop the return in `VENUE_SELL_BACK_FAILED` or `VENUE_SELL_BACK_POSTING_FAILED`, logged at ERROR. A `RETRY` SHALL request a timed-out sell-back again under its own reference, place the next numbered sell-back for the same amount after a rejection, and for the tradable remainder after a remainder; a refused Posting is retried under the next numbered reference and a timed-out one under its own. A late result after a timeout SHALL still be applied.

#### Scenario: Remainder retried
- **WHEN** Venue Order 2 sold 40 000 USDT of 49 950 and left a tradable remainder of 9 950 USDT, its Posting is recorded and an operator's retry is carried out
- **THEN** Venue Order 3 selling 9 950 USDT is requested under `{exchangeId}:VENUE_ORDER_TRIGGERED:3`

#### Scenario: Sell-back that sold nothing
- **WHEN** Venue Order 2 completed having sold nothing and left a tradable remainder of 49 950 USDT
- **THEN** the return stops in `VENUE_SELL_BACK_FAILED` with no Posting requested, and a retry requests Venue Order 3 selling 49 950 USDT

#### Scenario: Rejected sell-back retried
- **WHEN** Venue Order 2 failed and an operator's retry is carried out
- **THEN** Venue Order 3 for the same amount is requested

### Requirement: The sell-back's yield settles the shortfall or the surplus
Once the last sell-back's Posting is recorded with no tradable remainder, the yield SHALL be the sum of the sell-backs' proceeds before their own fees, plus the send Asset still owed to the Guest: the swept amount less what the forward orders sold and less any leftover they posted to `MARGIN`. A forward leftover already posted to `MARGIN` SHALL stay there and so be part of the shortfall. A shortfall (the swept amount less the yield) SHALL be recorded as a pending write-off for the Exchange through the outbox: `LOSSES` debit and `OWED_TO_GUESTS` credit in the send Asset, origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, reason `Converted deposit returned for less than it was swept`, logged at ERROR, and the Exchange SHALL move to `VENUE_RETURN_SHORTFALL_TRIGGERED` and wait, with no timeout. A surplus (the yield less the swept amount) SHALL be posted under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED` (`OWED_TO_GUESTS` debit, `MARGIN` credit, send Asset), with a refusal or `EXCHANGE_POSTING_TIMEOUT` stopping the return in `VENUE_RETURN_SURPLUS_POSTING_FAILED` for an operator's retry. With neither, the return SHALL go on at once.

#### Scenario: Shortfall
- **WHEN** 1 BTC was swept and the sell-back yielded 0.98 BTC
- **THEN** one write-off of 0.02 BTC is `PENDING` for the Exchange with origin `{exchangeId}:VENUE_RETURN_SHORTFALL`, and no withdrawal is requested

#### Scenario: Surplus
- **WHEN** 1 BTC was swept and the sell-back yielded 1.01 BTC
- **THEN** ledger-service is sent `OWED_TO_GUESTS`→`MARGIN` 0.01 BTC under `{exchangeId}:VENUE_RETURN_SURPLUS_POSTING_TRIGGERED`, and once it is recorded the return goes on

#### Scenario: Part-converted shortfall with a forward leftover
- **WHEN** 0.5 BTC was swept, Venue Order 1 sold 0.3 BTC and posted a 0.01 BTC leftover to `MARGIN`, Venue Order 2 failed, and the sell-back yielded 0.29 BTC
- **THEN** the yield is 0.48 BTC (0.29 sold back and 0.19 never sold), one write-off of 0.02 BTC is `PENDING`, and the 0.01 BTC stays in `MARGIN`

### Requirement: The shortfall's write-off result moves the return on
A posted shortfall write-off SHALL signal the Exchange's Workflow, which SHALL move the Exchange to `VENUE_RETURN_SHORTFALL_COMPLETED` and go on to the withdrawal. A rejected one SHALL signal it too and stop the return in `VENUE_RETURN_SHORTFALL_FAILED`, logged at ERROR; a `RETRY` SHALL record a new write-off for the same amount under `{exchangeId}:VENUE_RETURN_SHORTFALL:{n}`, the next number, and wait again. A refused write-off Posting SHALL NOT stop the Exchange: it waits while an operator retries the write-off's Posting (write-offs).

#### Scenario: Write-off rejected, then retried
- **WHEN** an operator rejects the shortfall write-off and then orders a retry of the return
- **THEN** a new write-off is `PENDING` with origin `{exchangeId}:VENUE_RETURN_SHORTFALL:2`, and once it is approved and posted the return goes on

### Requirement: The converted deposit is withdrawn to the Refund Address
Once nothing is left to settle, the return SHALL screen the Refund Address (refund-screening) and withdraw the swept amount under `{exchangeId}:VENUE_RETURN_TRIGGERED`, with its result, retry and Posting as the return before any conversion. A balance refusal at Binance SHALL be a failed return, which waits for an operator's retry once the Venue is funded.

#### Scenario: Returned after the write-off
- **WHEN** the shortfall write-off is posted and screening proceeds
- **THEN** venue-service is sent a withdrawal of the swept 1 BTC to the Refund Address under `{exchangeId}:VENUE_RETURN_TRIGGERED`, and the completed return posts `OWED_TO_GUESTS` down to zero in both Assets

### Requirement: The converted return replays recorded histories
Each return branch of the Workflow SHALL record a `Workflow.getVersion` marker on entry and SHALL replay every recorded history (ADR-0030); a recorded history takes the branch its recorded Activity results chose. New histories SHALL cover a return with a shortfall, a sell-back retried, a write-off rejected then retried, a part-converted deposit returned after a rejected order, and a deposit returned after a stop at the cap. The recorded returns before any conversion SHALL still replay into the return with no sell-back. Each Activity of the return SHALL change state once when run twice (ADR-0011).

#### Scenario: Replay
- **WHEN** `ExchangeWorkflowReplayTest` runs
- **THEN** every recorded history replays, the new ones included

### Requirement: Business tests return a converted or part-converted deposit
Business tests SHALL return a fully converted deposit whose shortfall is written off through the Ops Console, a part-filled sell-back retried, and a part-converted deposit whose shortfall is written off.

#### Scenario: Shortfall written off
- **WHEN** a payout fails, an operator orders the return, the sell-back yields less than the swept amount, and an operator approves the write-off
- **THEN** the swept amount is withdrawn to the Refund Address and the Exchange reads Refunded

#### Scenario: Part-converted deposit returned
- **WHEN** a forward order part-fills, the next order is rejected, an operator orders the return, the sell-back yields less than the swept amount, and an operator approves the write-off
- **THEN** the swept amount is withdrawn to the Refund Address and the Exchange reads Refunded
