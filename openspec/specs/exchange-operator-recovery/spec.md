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
`POST /ops/v1/exchanges/{exchangeId}/recovery` SHALL take an operator's order for a stopped Exchange. It needs an operator's key, the `Idempotency-Key` header and a body of an `action` (`RETRY` or `RETURN`) and a `reason` (not blank, at most 255 characters, well-formed Unicode). It SHALL answer 200 with the Exchange as `GET /ops/v1/exchanges/{exchangeId}` shows it, and 404 `CSW-EXC-0019` for an unknown Exchange.

#### Scenario: Retry ordered
- **WHEN** operator `ops-alice` posts `RETRY` with reason `Ledger fixed` and `Idempotency-Key: retry-1` for an Exchange in `SWEEP_POSTING_FAILED`
- **THEN** the answer is 200 with the Exchange, and its Workflow is signalled

#### Scenario: Missing reason
- **WHEN** an operator posts an order with a blank reason, or with no action
- **THEN** the answer is 400 and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** an operator posts an order for an Exchange ID that names no Exchange
- **THEN** the answer is 404 with error code `CSW-EXC-0019`

### Requirement: An order is offered only where its action applies
A `RETRY` SHALL be offered in each Stage the stop requirement lists, and a `RETURN` where the return requirements say. Any other order, and any order while an earlier one for the same stop has not been carried out, SHALL answer 409 `CSW-EXC-0037` and change nothing.

#### Scenario: Exchange not stopped
- **WHEN** an operator orders a retry for an Exchange in `PAYOUT_TRIGGERED`, or a Finished one
- **THEN** the answer is 409 with error code `CSW-EXC-0037` and nothing changes

#### Scenario: Stop before the sweep
- **WHEN** an operator orders a retry for an Exchange in `SWEEP_FAILED` or `DEPOSIT_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037` (those stops are #167's)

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

### Requirement: The return from the Venue is offered only before any conversion
A `RETURN` SHALL be offered from `VENUE_ORDER_FAILED` only when the sweep's Posting was recorded, every Venue Order has a result, and every order failed. From `VENUE_RETURN_ADDRESS_MISSING` it SHALL be offered only while a Guest's Refund Address is held. Every other Stage SHALL answer 409 `CSW-EXC-0037`.

#### Scenario: Every order failed
- **WHEN** the sweep Posting was recorded, Venue Order 1 failed and an operator orders a return
- **THEN** the answer is 200 and the return is requested

#### Scenario: Stop at the Venue credit or the sweep Posting
- **WHEN** an operator orders a return for an Exchange in `VENUE_CREDIT_FAILED` or `SWEEP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Order with no result
- **WHEN** the last Venue Order timed out with no result and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

#### Scenario: Something converted
- **WHEN** a Venue Order sold part of the deposit, or the Exchange stopped at the cap or at its payout, and an operator orders a return
- **THEN** the answer is 409 with error code `CSW-EXC-0037`

### Requirement: The return withdraws the deposit to the Refund Address with no Margin
A return with a Refund Address on file SHALL move the Exchange to `VENUE_RETURN_TRIGGERED`, Status Failed, `failedReason` `EXCHANGE_FAILED`. It SHALL publish a `WithdrawCommand` to `venue-withdraw-commands` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, for the swept amount rounded down to the Asset's decimals and at most 8, in the send Asset, to the Refund Address.

#### Scenario: Return of a BTC deposit
- **WHEN** a swept deposit of 0.5 BTC is returned with Refund Address `bc1qrefund`
- **THEN** venue-service is sent a withdrawal of 0.5 BTC to `bc1qrefund` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, and the Exchange reads Failed with `failedReason` `EXCHANGE_FAILED`

#### Scenario: More decimals than a withdrawal takes
- **WHEN** a swept deposit of 0.123456789012 ETH is returned
- **THEN** the withdrawal is of 0.12345678 ETH, and the rest stays owed to the Guest in the Ledger

### Requirement: The return's result is applied
A completed withdrawal under the return's reference SHALL record the hash, the network fee the Venue took from the amount and the amount received, and SHALL move the Exchange to `VENUE_RETURN_COMPLETED`, Status Refunded. A failed one, or `EXCHANGE_PAYOUT_TIMEOUT` passed, SHALL move it to `VENUE_RETURN_FAILED`, Status Failed with `delayed` true, where a retry is offered.

#### Scenario: Return completed
- **WHEN** venue-service reports the return completed with hash `abc` and fee 0.0001 BTC on 0.5 BTC
- **THEN** the Exchange reads Refunded, and the guest read's `refund` is `REFUNDED` with 0.4999 BTC and hash `abc`

#### Scenario: Return failed, then retried
- **WHEN** venue-service reports the return failed and an operator's retry is carried out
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
In `VENUE_RETURN_ADDRESS_MISSING`, a Refund Address set through `POST /ops/v1/exchanges/{exchangeId}/refund-address` SHALL become the Exchange's Refund Address, replacing any held Guest address. It SHALL signal the Workflow, which SHALL request the return to it.

#### Scenario: Operator sets the address
- **WHEN** an operator sets Refund Address `bc1qrefund` on an Exchange in `VENUE_RETURN_ADDRESS_MISSING`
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
