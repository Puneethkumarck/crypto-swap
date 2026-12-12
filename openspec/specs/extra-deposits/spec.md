# extra-deposits Specification

## Purpose

Deposits an Exchange did not take as its own: a transfer in another Asset than the Exchange's, or a second transfer while the Exchange is in progress. Each gets a record, a Workflow, Ledger Postings, an operator's return or close, and the Verifying overlay on its Exchange, so it is never silently lost (#39).

## Requirements

### Requirement: A deposit in another Asset is an extra deposit on arrival
A deposit notification that carries an Exchange ID and an Asset other than the one the Exchange sends SHALL open an extra deposit record on that Exchange, in any Stage. It is never recorded as the Exchange's deposit and SHALL NOT change the Exchange's Stage. Transfers the custody vendor never reports are out of scope.

#### Scenario: USDT sent to a Waiting ETH Exchange
- **WHEN** a Waiting Exchange that sends ETH receives a deposit notification in USDT
- **THEN** the Exchange stays in `AWAITING_DEPOSIT`, records no deposit of its own, holds one extra deposit record for that transfer in `CONFIRMING`, and reads Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`

#### Scenario: Wrong Asset after the cooldown started
- **WHEN** a Finished Exchange that sends BTC, in its cooldown, receives a deposit notification in ETH
- **THEN** an extra deposit record is opened for it, and the cooldown's address is not released while that record counts as open

#### Scenario: Wrong Asset on an Exchange whose Workflow has closed
- **WHEN** a deposit notification in another Asset arrives for an Exchange whose own Workflow has completed
- **THEN** an extra deposit record is opened and its own Workflow is started

### Requirement: A same-Asset transfer is an extra deposit once the Exchange's deposit is confirmed
A transfer in the Exchange's own Asset, other than its recorded deposit, SHALL be an extra deposit when the Exchange's deposit has its confirmations and the Stage's own Status is Confirming, Exchanging, Sending, Awaiting Approval, Verifying, Failed or Refund Pending. Before the confirmation it SHALL stay a candidate for the Exchange's deposit, as today. Once the Stage's own Status is Finished or Refunded, or Expired after the late-deposit window, it SHALL be a cooldown deposit.

#### Scenario: Second deposit while Exchanging
- **WHEN** an Exchange in Exchanging receives a deposit notification of another transfer in its own Asset
- **THEN** an extra deposit record is opened for it, the Exchange's Stage, sweep and Venue Orders are unchanged, and it reads Verifying

#### Scenario: Second transfer while the deposit confirms
- **WHEN** an Exchange in Confirming whose deposit `T1` has not reached its confirmations receives a notification of another transfer `T2` in its own Asset
- **THEN** no extra deposit record is opened yet, `T2` is kept on the Exchange as a candidate with its confirmations, and the Exchange still reads Confirming

#### Scenario: Confirmation opens the candidates' records
- **WHEN** `T1` then reaches its confirmations
- **THEN** in the transaction that confirms `T1`, an extra deposit record is opened for `T2` with the confirmations last reported, and its Workflow is started

#### Scenario: Two transfers reported before either is recorded
- **WHEN** two transfers in the Exchange's Asset are notified for a Waiting Exchange before either is recorded, and the first reaches its confirmations at once
- **THEN** the first becomes the Exchange's deposit and the second has an extra deposit record

#### Scenario: Second transfer handled after the confirmation
- **WHEN** a transfer judged a candidate when its notification was read is applied only after the Exchange's deposit was confirmed
- **THEN** it gets an extra deposit record, and does not keep the Deposit Address for the cooldown

#### Scenario: Same-Asset deposit after Finished
- **WHEN** a Finished Exchange receives a deposit notification of another transfer in its own Asset
- **THEN** a `COOLDOWN` record is opened for it and the Exchange still reads Finished

#### Scenario: Drop of the deposit replays a candidate
- **WHEN** the Exchange's unconfirmed deposit `T1` is dropped while `T2` is a candidate
- **THEN** the Exchange returns to Waiting, `T2` is applied as its deposit, and it is no longer a candidate

### Requirement: A transfer with a record is never the Exchange's deposit
A transfer that has an extra deposit record SHALL NOT be taken as the Exchange's deposit, whatever later reports or drops say. This SHALL be decided from the Exchange record.

#### Scenario: Report of a recorded transfer to a Waiting Exchange
- **WHEN** an Exchange in Waiting receives a report of a transfer that already has an extra deposit record
- **THEN** the report updates that record's confirmations only, and the Exchange records no deposit

### Requirement: Further reports of a recorded transfer update its record
A later report of a transfer that has a record SHALL raise the record's confirmations when it reports more. It SHALL change nothing otherwise, except for a record an operator closed while it was confirming (see "A late confirmation reopens a record closed while confirming"). The confirmations a record needs SHALL be the Asset's `DEPOSIT_CONFIRMATIONS_*` in force when it was first recorded.

#### Scenario: Confirmations rise
- **WHEN** a record in `CONFIRMING` that needs 12 confirmations is reported with 12
- **THEN** it moves to `CONFIRMED` and its Workflow requests its deposit Posting

#### Scenario: Report applied twice
- **WHEN** the same report is applied again
- **THEN** the Exchange and the outbox are as after the first time

### Requirement: An extra deposit's Workflow runs beside the Exchange's
Each extra deposit SHALL have its own Temporal Workflow of type `ExtraDepositWorkflow`, Workflow ID `extra-deposit-{exchangeId}-{first 12 hex of the SHA-256 of the transfer ID}`. It is started through the outbox by signal-with-start, in the transaction that opens the record, under the reuse policy that allows a new run only after a failed one. A start that finds the Workflow running counts as done. The Workflow SHALL end only once its record is closed, and SHALL end at once when its record is already closed.

#### Scenario: Started with the record
- **WHEN** an extra deposit record is opened
- **THEN** the same transaction writes an outbox entry that starts its Workflow by signal-with-start, and the relay starts it once

#### Scenario: Start redelivered for a closed record
- **WHEN** the start is delivered again after the record was closed and its Workflow's history is no longer retained
- **THEN** the new run reads the record as closed and ends without publishing anything

### Requirement: The extra deposit is posted once confirmed
Once confirmed, the Workflow SHALL request the extra deposit's Posting: `CUSTODY` debit and `OWED_TO_GUESTS` credit of the amount in its Asset, under the Exchange ID, with reference `{exchangeId}:X{10 hex}:DEPOSIT:1`. Past `EXCHANGE_POSTING_TIMEOUT` with no result it SHALL log at ERROR and keep waiting. A refusal SHALL wait for an operator's retry, which requests it under the next number.

#### Scenario: Posting recorded
- **WHEN** ledger-service records the extra deposit's Posting
- **THEN** the record moves to `DEPOSIT_POSTING_COMPLETED` and waits for an operator

#### Scenario: Posting refused, then retried
- **WHEN** ledger-service refuses it and an operator orders a retry
- **THEN** the Posting is requested again under `…:DEPOSIT:2`

#### Scenario: Posting result late
- **WHEN** no result arrives within `EXCHANGE_POSTING_TIMEOUT`, and it arrives later
- **THEN** an ERROR line names the Exchange ID and the record, the record reads delayed, and the late result is still applied

### Requirement: Every reference fits custody-service's limit
Every reference the extra deposits use SHALL be `{exchangeId}:X{first 10 hex of the SHA-256 of the transfer ID}:{STEP}:{N}`. `{STEP}` is one of `DEPOSIT` (its Posting), `RETURN` (the return transfer), `RETURNED` (the return's Posting), `DROPPED` (the reversing Posting after a drop) `FEE` (the fee Posting of a failed return), `HOLD` (the move to the holding wallet), `HELD` (the move's Posting), `CLAIM` (the refund from the holding wallet), `CLAIMED` (its Posting), `SCREENING` (the deposit screening) and `ADDRESS` (the screening of the Refund Address before a refund). `{N}` counts the attempt. Each reference SHALL be at most 64 characters.

#### Scenario: Longest reference
- **WHEN** the reference for attempt 999 of each step is built
- **THEN** each is at most 64 characters

### Requirement: Results reach the extra deposit's Workflow
The transfer-result, Posting-result and screening-result consumers, address screening decisions included, SHALL route a result whose reference has the `:X` segment after the Exchange ID to that extra deposit's Workflow, not the Exchange's. A drop of a transfer that has a record SHALL be routed to its record. A Posting result for a record an operator closed SHALL be applied to the record by the Posting-result handler, in one transaction: for the reversal (`…:DROPPED:n`), recorded moves it to `DROP_POSTING_COMPLETED` and refused moves it to `DROP_POSTING_FAILED`; for the deposit Posting of a reopened record (`…:DEPOSIT:n`), recorded moves it to `DEPOSIT_POSTING_COMPLETED` and refused moves it to `DEPOSIT_POSTING_FAILED`. A refusal is logged at ERROR, and a result for a reference the record does not await is logged at ERROR and changes nothing. Any other result for a Workflow that has closed SHALL be logged at ERROR.

#### Scenario: Return result
- **WHEN** custody-service reports the result of a `RETURN_DEPOSIT` transfer carrying the Exchange ID and an `X` reference
- **THEN** the extra deposit's Workflow applies it and the Exchange's Workflow receives nothing

#### Scenario: Address screening decision
- **WHEN** compliance-service publishes an address screening decision keyed by the Exchange ID for `{exchangeId}:X{hash}:ADDRESS:1`
- **THEN** the extra deposit's Workflow receives it and the Exchange's Workflow receives nothing

#### Scenario: Result for a closed Workflow
- **WHEN** a Posting result arrives for an extra deposit whose Workflow has completed and that an operator did not close
- **THEN** it is logged at ERROR with the reference and the record is unchanged

#### Scenario: The reversal of a closed record is recorded
- **WHEN** ledger-service records `…:DROPPED:1` for a record that was closed
- **THEN** the record is `DROP_POSTING_COMPLETED`, and no Workflow is signalled

#### Scenario: The reversal of a closed record is refused
- **WHEN** ledger-service refuses `…:DROPPED:1` for a record that was closed
- **THEN** the record is `DROP_POSTING_FAILED`, it offers a retry, and the refusal is logged at ERROR

#### Scenario: The deposit Posting of a reopened record is recorded
- **WHEN** ledger-service records `…:DEPOSIT:1` for a record reopened by a late confirmation
- **THEN** the record is `DEPOSIT_POSTING_COMPLETED`, and no Workflow is signalled

#### Scenario: The deposit Posting of a reopened record is refused
- **WHEN** ledger-service refuses `…:DEPOSIT:1` for a record reopened by a late confirmation
- **THEN** the record is `DEPOSIT_POSTING_FAILED`, it offers a retry, and the refusal is logged at ERROR

### Requirement: A minimum returnable amount per Asset
Each Asset SHALL have a minimum returnable amount, read from `EXTRA_DEPOSIT_MINIMUM_RETURN_BTC`, `_ETH`, `_USDT_ERC20` and `_USDC_ERC20`, with defaults 0.0005, 0.005, 20 and 20. A missing or non-positive value SHALL stop the service at start. A record whose amount is below its Asset's minimum when first recorded SHALL be posted as any other, count as below the minimum, open no Verifying overlay, not keep the Deposit Address, and stay returnable.

#### Scenario: Dust
- **WHEN** a Finished BTC Exchange's own Workflow is waiting out its cooldown and a deposit of 0.0001 ETH arrives
- **THEN** a record is opened and posted, the Exchange still reads Finished, and the address is released when the cooldown ends

#### Scenario: Invalid minimum
- **WHEN** `EXTRA_DEPOSIT_MINIMUM_RETURN_USDT_ERC20` is 0
- **THEN** exchange-service does not start

### Requirement: An operator returns an extra deposit to an address they give
`POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/return` SHALL take an operator's `Idempotency-Key`, a destination address and a reason. It SHALL check the address with custody-service for the deposit's Asset. For BTC and ETH it SHALL read custody-service's fee estimate in the request and send the amount less the fee. USDT and USDC are sent whole. One transaction SHALL record the order, the `RETURN_EXTRA_DEPOSIT` operator action and the signal to the record's Workflow. The Workflow SHALL publish custody-service's `RETURN_DEPOSIT` request, carrying the Exchange ID, the transfer ID and the Deposit Address, with reference `{exchangeId}:X{hash}:RETURN:{attempt}`.

#### Scenario: Return ordered
- **WHEN** an operator orders the return of a posted ETH extra deposit of 0.2 ETH to a valid address, with a fee estimate of 0.001 ETH
- **THEN** the answer is 200 with the record and its return order, the record's Workflow moves it to `RETURN_TRIGGERED` and publishes a `RETURN_DEPOSIT` request for 0.199 ETH to that address once, and the operator action `RETURN_EXTRA_DEPOSIT` is recorded with the key and reason

#### Scenario: Same key again
- **WHEN** the same order is sent again with the same key, address and reason
- **THEN** the answer is 200 with the record as it is, and nothing more is published or recorded

#### Scenario: Same key, another address
- **WHEN** the same key is sent with another address
- **THEN** the answer is 422 and nothing changes

#### Scenario: Not returnable yet
- **WHEN** the record is still confirming, its Posting is not recorded, a return is in flight, it is dropped, or it is closed
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is published

#### Scenario: Address invalid for the Asset
- **WHEN** custody-service refuses the address for the deposit's Asset
- **THEN** the answer is 400 and nothing changes

#### Scenario: Deposit no larger than the fee
- **WHEN** a BTC record's amount is no larger than the fee estimate
- **THEN** the answer is 400 `DEPOSIT_BELOW_NETWORK_FEE`, as for an unassigned deposit, and nothing is published

#### Scenario: Unknown deposit
- **WHEN** the deposit ID names no extra deposit of that Exchange
- **THEN** the answer is 404 `CSW-EXC-0042`

### Requirement: The return and its Posting are Workflow steps with timeouts
The Workflow SHALL wait for the return's result for `EXCHANGE_REFUND_TIMEOUT`. A completed return SHALL request the return's Posting (`OWED_TO_GUESTS` debit of the deposit, `CUSTODY` credit of the amount sent, `NETWORK_FEES` credit of the amount withheld, and `NETWORK_FEES` debit with `CUSTODY` credit of the reported fee, zero figures left out, reference `…:RETURNED:{attempt}`), waited for `EXCHANGE_POSTING_TIMEOUT`. A recorded return Posting SHALL close the record. A failed return SHALL post any fee it paid (`…:FEE:{attempt}`) and wait for a new return order. Past either timeout the Workflow SHALL log at ERROR, mark the record delayed and keep waiting.

#### Scenario: Return completed and posted
- **WHEN** custody-service reports the return completed with a fee and ledger-service records its Posting
- **THEN** the record is `RETURN_POSTING_COMPLETED`, closed, and its Workflow completes

#### Scenario: Return failed
- **WHEN** custody-service reports the return failed
- **THEN** the record is `RETURN_FAILED`, stays returnable, and a new order sends attempt 2 under `…:RETURN:2`

#### Scenario: Return result late
- **WHEN** no return result arrives within `EXCHANGE_REFUND_TIMEOUT`
- **THEN** an ERROR line is logged, the record reads delayed, its Workflow keeps running, and a late result is applied

### Requirement: An operator retries a step after a timeout or refusal
`POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/retry` SHALL take an `Idempotency-Key` and a reason. It SHALL record a `RETRY_EXTRA_DEPOSIT_STEP` action and signal the Workflow. A retry after a timeout republishes the same request under the same reference. A retry after a refused Posting requests it under the next number. A record with nothing to retry SHALL answer 409 `CSW-EXC-0041`.

#### Scenario: Retry after a return timeout
- **WHEN** an operator retries a record whose return result is past its timeout
- **THEN** the same `RETURN_DEPOSIT` request is published again under the same reference

#### Scenario: Nothing to retry
- **WHEN** an operator retries a record waiting for a return order
- **THEN** the answer is 409 `CSW-EXC-0041`

### Requirement: An operator closes an extra deposit without a return
`POST /ops/v1/exchanges/{exchangeId}/extra-deposits/{depositId}/close` SHALL take an `Idempotency-Key` and a required reason. A record that is posted and has no return in flight SHALL close with the reason. A record in `CONFIRMING` that has not reached its confirmations SHALL close with the reason once the Exchange's Deposit Address cooldown has ended, whether or not the address has since been released; the close is carried out by the record's Workflow, which then completes. If the transfer reaches its confirmations before the Workflow carries the close out, the close lapses and the record is posted as any other. The `CLOSE_EXTRA_DEPOSIT` operator action SHALL be recorded in the same transaction as the order. The liability stays in `OWED_TO_GUESTS`; a record closed while confirming has none. Any other record SHALL answer 409 `CSW-EXC-0040`: a record in `CONFIRMING` before the cooldown's end, on an Exchange whose cooldown has not started, or once it has its confirmations, and a record an operator closed before, reopened by a late confirmation included.

#### Scenario: Closed by an operator
- **WHEN** an operator closes a posted record with a reason
- **THEN** the record is `CLOSED`, it no longer counts as open, its Workflow completes, and the action is recorded with the reason

#### Scenario: Closed while confirming after the cooldown
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange whose cooldown has ended
- **THEN** the answer is 200, the record is `CLOSED`, it no longer counts as open or keeps the Deposit Address, no Posting is requested, its Workflow completes, and the action is recorded with the reason

#### Scenario: Closed while confirming before the cooldown's end
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange whose cooldown has started and not ended
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Confirmed before the close is carried out
- **WHEN** a record's transfer reaches its confirmations after an operator's close of it in `CONFIRMING` was accepted and before its Workflow carried it out
- **THEN** the close lapses, the deposit Posting is requested, and the record takes a return or a close once posted

#### Scenario: Closed while confirming before the cooldown starts
- **WHEN** an operator closes a record in `CONFIRMING` of an Exchange still in progress, whose cooldown has not started
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

### Requirement: A drop of an extra deposit is handled on its record
A drop of a transfer that has a record SHALL be applied by its Workflow:
- before its confirmations: the record moves to `DROPPED` and closes;
- once its Posting is recorded, with no return sent: a reversing Posting (`OWED_TO_GUESTS` debit, `CUSTODY` credit, `…:DROPPED:1`) is requested, and the record closes once it is recorded;
- after a return went out (custody-service reported it completed): a pending write-off of the deposit is recorded (write-offs), the drop is logged at ERROR, and the record is otherwise unchanged;
- while a return is in flight: the drop is recorded (`droppedAt`); a return that then completes records the same write-off, and one that fails leaves the record posted, so the reversing Posting applies.

A drop of a record an operator closed SHALL be applied by the drop handler, since its Workflow has ended:
- closed after its Posting: the record moves from `CLOSED` to `DROP_POSTING_TRIGGERED`, the same reversing Posting is requested under `…:DROPPED:1`, and the drop is logged at ERROR for review;
- closed while confirming and not reopened: the record moves from `CLOSED` to `DROPPED` with its `droppedAt`, and no Posting is requested, since nothing was posted;
- reopened by a late confirmation: a record whose deposit Posting stands refused (`DEPOSIT_POSTING_FAILED`) moves to `DROPPED`; otherwise the drop is recorded (`droppedAt`), no Posting is requested, and the drop is logged at ERROR for an operator to reconcile by hand.

The drop log SHALL say that the deposit Posting is reversed only when the reversal is requested. A drop reported again SHALL change nothing, so the reversal is requested once.

A dropped record SHALL NOT be returnable.

#### Scenario: Dropped while confirming
- **WHEN** custody-service drops a transfer whose record is in `CONFIRMING`
- **THEN** the record is `DROPPED`, no Posting is requested, and its Workflow completes

#### Scenario: Dropped after its Posting
- **WHEN** custody-service drops a transfer whose record is `DEPOSIT_POSTING_COMPLETED`
- **THEN** the reversing Posting is requested, and a return order is answered 409

#### Scenario: Dropped after an operator closed it
- **WHEN** custody-service drops a transfer whose record is `CLOSED` after its Posting
- **THEN** the record is `DROP_POSTING_TRIGGERED` with its `droppedAt`, the reversing Posting `…:DROPPED:1` is requested through the outbox, and the drop is logged at ERROR

#### Scenario: A closed record dropped twice
- **WHEN** custody-service reports the same drop again for a record that was closed
- **THEN** nothing is saved or published

#### Scenario: Dropped after a close while confirming
- **WHEN** custody-service drops a transfer whose record an operator closed while it was confirming
- **THEN** the record is `DROPPED` with its `droppedAt`, no Posting is requested, no Workflow is signalled, and the Exchange's Status does not change

#### Scenario: Dropped after a late confirmation
- **WHEN** custody-service drops a transfer whose record was reopened by a late confirmation and is `DEPOSIT_POSTING_COMPLETED`
- **THEN** its `droppedAt` is recorded, its status stays `DEPOSIT_POSTING_COMPLETED`, no Posting is requested, and the drop is logged at ERROR

#### Scenario: Dropped after a refused late Posting
- **WHEN** custody-service drops a transfer whose reopened record is `DEPOSIT_POSTING_FAILED`
- **THEN** the record is `DROPPED` with its `droppedAt`, and no Posting is requested

#### Scenario: Business test of a close then a drop
- **WHEN** a business test closes a confirming extra deposit after the cooldown and then drops its transfer
- **THEN** the record is `DROPPED` and no Posting request is published for it

#### Scenario: Dropped after its return went out
- **WHEN** custody-service drops a transfer whose record's return custody-service reported completed
- **THEN** a pending write-off of the deposit amount is recorded for the Exchange, no Posting is requested, the drop is logged at ERROR, and the record's status does not change

#### Scenario: Dropped while its return is in flight, and the return completes
- **WHEN** custody-service drops a transfer whose record is `RETURN_TRIGGERED`, and then reports the return completed
- **THEN** the record moves on to its return Posting as before, and the pending write-off is recorded when the completion is applied

### Requirement: An open extra deposit makes the Exchange read Verifying
An `IRREGULAR` record SHALL count as open from its creation until it is closed, dropped or returned and posted, unless it is below the minimum. While any record counts as open, the Exchange's Status SHALL be Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`, whatever its Stage. A `COOLDOWN` record SHALL never count as open, but one that screening has held SHALL put the Exchange under review from the hold until it is settled (its return posted, closed or dropped): the Status SHALL then be Verifying with `verifyingReason` `DEPOSIT_REVIEW`, whatever the Stage, through a re-screen, a `KEPT` decision and a refund under way, unless an open `IRREGULAR` record gives `IRREGULAR_DEPOSIT`. The Exchange's own screening hold keeps its reason `DEPOSIT_SCREENING`. A Status change SHALL be published when the first such record opens or is held and when the last settles, and only then. A `COOLDOWN` record waiting for a Refund Address SHALL make the Exchange read Refund Pending when no Verifying overlay applies (cooldown-deposit-refund-pending); Verifying SHALL win over Refund Pending. A `COOLDOWN` record that screening never held and that does not wait for a Refund Address SHALL keep the address without an overlay. The Exchange's own flow SHALL NOT wait on any record.

#### Scenario: Exchange finishes while a record is open
- **WHEN** an Exchange with an open record completes its payout
- **THEN** its Stage is `PAYOUT_COMPLETED`, it reads Verifying with `ownStatus` Finished and its payout, the Finished email is sent, and the payout's Posting is requested

#### Scenario: Last record closes
- **WHEN** the last open record of a Finished Exchange closes
- **THEN** the Exchange reads Finished and one Finished record is published on the Status topic

#### Scenario: Cooldown deposit keeps the Status
- **WHEN** a Finished Exchange has a `COOLDOWN` record that is screening for the first time and no `IRREGULAR` one
- **THEN** it reads Finished, a search by Verifying does not find it, and no Status change is published

#### Scenario: Held cooldown deposit reads Verifying
- **WHEN** compliance-service answers `HOLD` or `REFUSE` for a Finished Exchange's cooldown deposit
- **THEN** the Exchange reads Verifying with `verifyingReason` `DEPOSIT_REVIEW` and `ownStatus` Finished, and one Verifying record is published on the Status topic

#### Scenario: Through the review
- **WHEN** a held cooldown deposit is re-screened, kept, or refunded after a review
- **THEN** the Exchange still reads Verifying and no further Status change is published until the record settles

#### Scenario: Refunded after the review
- **WHEN** the refund of a held cooldown deposit is posted
- **THEN** the Exchange reads Finished again and one Finished record is published on the Status topic, and no second Finished email is sent

#### Scenario: Waiting deposit under a Verifying overlay
- **WHEN** a Finished Exchange has a `COOLDOWN` record waiting for a Refund Address and an open `IRREGULAR` record
- **THEN** it reads Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`, and once the `IRREGULAR` record closes it reads Refund Pending and one Refund Pending record is published

### Requirement: The address held for a record is released after the last close
While a record keeps the address (an open `IRREGULAR` record, or a `COOLDOWN` record not yet settled and not below the minimum), the cooldown's end SHALL hold the Deposit Address for that record instead of releasing it. When the last such record closes after the cooldown ended, no settled `COOLDOWN` record restarted the cooldown, and the address is held for a record, the deposit's Workflow SHALL, in one transaction, release the hold and request the address's release, once. A hold for a transfer that has no record SHALL NOT be released this way.

#### Scenario: Record closes after the cooldown
- **WHEN** an `IRREGULAR` record that held the address through the cooldown's end is returned and posted
- **THEN** one release request is published on `custody.deposit-address-releases.v1` for the Exchange

#### Scenario: Record closes during the cooldown
- **WHEN** the last open record closes before the cooldown ends
- **THEN** no release is requested by the deposit's Workflow, and the Exchange's own Workflow releases the address at the cooldown's end

#### Scenario: Another record still open
- **WHEN** one of two open records closes after the cooldown ended
- **THEN** no release is requested

#### Scenario: Cooldown deposit open at the end
- **WHEN** the cooldown ends while a `COOLDOWN` record is screening
- **THEN** the address is held for it and no release request is published

### Requirement: Every extra-deposit Activity and consumer changes state once
Every Activity of the extra deposit's Workflow, and each consumer path that opens or updates a record, SHALL change the Exchange and the outbox once when run twice with the same input.

#### Scenario: Activity run twice
- **WHEN** any extra-deposit Activity runs again with the same input
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: The extra deposit's Workflow replays its recorded histories
The replay test SHALL replay each committed history of `ExtraDepositWorkflow` against it from its first commit, as ADR-0030 requires of the Exchange Workflow.

#### Scenario: Replay
- **WHEN** the replay test runs
- **THEN** every committed `ExtraDepositWorkflow` history replays without a non-determinism error

### Requirement: A same-Asset deposit after the Exchange is done is a cooldown deposit
A transfer in the Exchange's own Asset, other than its recorded deposit and with no record yet, SHALL open an extra deposit record of the kind `COOLDOWN` when the Stage's own Status is Finished or Refunded, or Expired with its cooldown started. The kind SHALL be fixed when the record opens: a record opened as `IRREGULAR` stays so, and a transfer in another Asset SHALL open an `IRREGULAR` record at any time. The record SHALL be opened by the consumer of the deposit notification, whether or not the Exchange's Workflow runs.

#### Scenario: Same-Asset deposit during the cooldown
- **WHEN** a Finished BTC Exchange in its cooldown receives a deposit notification of another transfer of 0.01 BTC
- **THEN** a `COOLDOWN` record is opened for it, its Workflow is started, and the Exchange still reads Finished

#### Scenario: Deposit later than 7 days after expiry
- **WHEN** an Expired Exchange whose cooldown ended with its address held receives a deposit notification in its own Asset
- **THEN** a `COOLDOWN` record is opened for it and the Exchange still reads Expired

#### Scenario: Another Asset during the cooldown
- **WHEN** a Finished BTC Exchange in its cooldown receives a deposit notification in ETH
- **THEN** an `IRREGULAR` record is opened for it, as #39 does

#### Scenario: Record held open when the cooldown starts
- **WHEN** an `IRREGULAR` record opened while the Exchange was Sending is still open when the Exchange finishes
- **THEN** it stays `IRREGULAR`

#### Scenario: Expired inside the late-deposit window
- **WHEN** an Expired Exchange inside its late-deposit window receives its first deposit in its own Asset
- **THEN** no record is opened and the Exchange takes it as its deposit, as before

### Requirement: A cooldown deposit is screened once posted
Once its deposit Posting is recorded, a `COOLDOWN` record that is not below the minimum SHALL be screened: its Workflow SHALL publish compliance-service's deposit screening request with the record's transaction hash, amount, Asset and Deposit Address and the reference `{exchangeId}:X{hash}:SCREENING:{n}`, and wait `EXCHANGE_SCREENING_TIMEOUT` for the decision. `PROCEED` SHALL let the refund go on; `HOLD` and `REFUSE` SHALL stop the record in `SCREENING_HELD`, log at ERROR with the Exchange ID and the transfer ID, and keep the address until an operator's review decision. Past the timeout the Workflow SHALL log at ERROR, mark the record delayed and keep waiting; an operator's retry SHALL request the screening again under the next number, since compliance-service answers a repeated reference with nothing. A decision on an earlier request of the record SHALL still be applied while it awaits screening, unless the request was made before the record's latest hold.

#### Scenario: Screening lets it proceed
- **WHEN** compliance-service answers `PROCEED` for a posted cooldown deposit
- **THEN** the record leaves screening and its refund is ordered

#### Scenario: Screening refuses it
- **WHEN** compliance-service answers `REFUSE`
- **THEN** no refund is ordered: the record stops in `SCREENING_HELD`, logs at ERROR and keeps the address, as an Exchange's own refused deposit reads as Verifying like a held one

#### Scenario: Screening holds it
- **WHEN** compliance-service answers `HOLD`
- **THEN** the record is `SCREENING_HELD`, an ERROR line names the Exchange ID and the transfer ID, no refund is requested, and the Exchange reads Verifying

#### Scenario: Screening decision late
- **WHEN** no decision arrives within `EXCHANGE_SCREENING_TIMEOUT`, and one arrives later
- **THEN** an ERROR line names the Exchange and the record, the record reads delayed, and the late decision is still applied

#### Scenario: Below the minimum
- **WHEN** a cooldown deposit below its Asset's minimum is posted
- **THEN** it is not screened or refunded, does not keep the address, and stays returnable by an operator

### Requirement: A screened cooldown deposit is refunded to the Refund Address on file
After screening lets it go on, or an operator's `REFUND` decision without a re-screen, the record's next step SHALL screen the Refund Address on file afresh (refund-screening). Once that screening proceeds, the Activity that applies it SHALL read custody-service's fee estimate for BTC and ETH outside the transaction and, in one transaction, order a refund to the address screened: the amount less the fee estimate for BTC and ETH, the whole amount for USDT and USDC, published as #39's `RETURN_DEPOSIT` request with reference `{exchangeId}:X{hash}:RETURN:{attempt}` and followed by #39's return Posting, timeouts and retries. With no Refund Address on the Exchange the record SHALL wait in `REFUND_ADDRESS_MISSING` for one (cooldown-deposit-refund-pending), with no ERROR line; with a fee estimate at least the amount, or one custody-service refuses or cannot give, in `REFUND_UNAVAILABLE`. That stop SHALL log at ERROR with the Exchange ID and the transfer ID and keep the address.

#### Scenario: Refund of a BTC cooldown deposit
- **WHEN** a screened cooldown deposit of 0.01 BTC has a fee estimate of 0.0001 BTC, the Exchange's Refund Address is on file, and its refund screening proceeds
- **THEN** a return of 0.0099 BTC to the Refund Address is requested with 0.0001 BTC withheld, and once it completes and its Posting is recorded the record is settled

#### Scenario: Refund of a USDT cooldown deposit
- **WHEN** a screened cooldown deposit of 50 USDT is refunded
- **THEN** 50 USDT is sent to the Refund Address and no fee estimate is read

#### Scenario: Refund after a review decision
- **WHEN** an operator's `REFUND` moves a held BTC record to `REFUND_DECIDED`
- **THEN** its Workflow screens the Refund Address, and once screening proceeds reads the fee estimate and requests the return to the Refund Address, as after a `PROCEED`

#### Scenario: No Refund Address
- **WHEN** a screened cooldown deposit's Exchange has no Refund Address
- **THEN** the record is `REFUND_ADDRESS_MISSING`, the Exchange reads Refund Pending, no ERROR line is written, and nothing is sent to custody-service

#### Scenario: Fee at least the amount
- **WHEN** the fee estimate for a screened BTC cooldown deposit is at least its amount when its refund screening proceeds
- **THEN** the record is `REFUND_UNAVAILABLE`, an ERROR line names the Exchange ID and the transfer ID, and no transfer is published

#### Scenario: Next step run twice
- **WHEN** the Activity that orders the refund runs again for the same record
- **THEN** one return request was published and the record is as after its first run

### Requirement: Operator orders on a cooldown deposit
An operator's return and close (#39) SHALL be accepted for a `COOLDOWN` record in `REFUND_ADDRESS_MISSING` or `REFUND_UNAVAILABLE`, and in the posted states #39 accepts them in. A close SHALL also be accepted in `HOLDING_MOVE_FAILED`. A record in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, one of the `HOLDING_POSTING_*` states or one of the `HOLDING_REFUND_*` states SHALL refuse a return or a close with 409 `CSW-EXC-0040`, since its coins are moving or in the holding wallet; a record settled in `NOTHING_TO_REFUND` SHALL refuse them as a settled record does. A record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `KEPT`, `REFUND_DECIDED` or one of the `REFUND_SCREENING_*` states SHALL refuse a return or a close with 409 `CSW-EXC-0040`. A retry SHALL be offered after a screening timeout, as after a Posting's, in `HOLDING_MOVE_FAILED`, `HOLDING_REFUND_FAILED`, `HOLDING_REFUND_POSTING_FAILED` and `REFUND_SCREENING_FAILED` (the step again under the next reference), and never for a `KEPT` record.

#### Scenario: Return while held by screening
- **WHEN** an operator orders the return of a record in `SCREENING_HELD`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Close of a kept deposit
- **WHEN** an operator closes a record in `KEPT`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Close when no Refund Address is on file
- **WHEN** an operator closes a record in `REFUND_ADDRESS_MISSING` with a reason
- **THEN** the record is closed, its Workflow completes, and the action is in the audit trail

#### Scenario: Return while in the holding wallet
- **WHEN** an operator orders the return of a record in `HOLDING_POSTING_COMPLETED`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Return while the refund screening stopped
- **WHEN** an operator orders the return of a record in `REFUND_SCREENING_FAILED`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Retry while the refund screening stopped
- **WHEN** an operator orders a retry of a record in `REFUND_SCREENING_FAILED`
- **THEN** the answer is 200 and the record's refund screening is requested again under the next number

### Requirement: A drop of a screened cooldown deposit reverses its Posting
A drop reported for a `COOLDOWN` record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `KEPT`, `REFUND_DECIDED`, `REFUND_ADDRESS_MISSING`, `REFUND_UNAVAILABLE` or `HOLDING_MOVE_FAILED`, or in one of the `REFUND_SCREENING_*` states of a record never moved to the holding wallet (its coins never left the Deposit Address), SHALL request #39's drop Posting, as for a posted record. A drop reported once a move was requested and has not failed SHALL be recorded on the record (`droppedAt`), shown to an operator, with no Posting.

#### Scenario: Drop while held by screening
- **WHEN** custody-service drops the transfer of a record in `SCREENING_HELD`
- **THEN** the drop Posting `…:DROPPED:1` is requested

#### Scenario: Drop while its refund is screened
- **WHEN** custody-service drops the transfer of a record in `REFUND_SCREENING_TRIGGERED` that was never moved
- **THEN** the drop Posting `…:DROPPED:1` is requested, and a later proceed sends nothing

### Requirement: Each settled cooldown deposit restarts the cooldown
When a `COOLDOWN` record not below the minimum is settled (its return posted or closed) while the cooldown has started and the address is not released, the cooldown's end SHALL move to the later of its end and the settlement time plus `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, in the transaction that settles it. A record an operator closed while it was confirming SHALL NOT move the cooldown's end, at the close or after a late confirmation reopens it. The record's Workflow SHALL wait until that end and then run an Activity that, once: does nothing when the address is released or the end has moved later again; holds the address for an open record that keeps it; and otherwise releases the address and publishes the release request.

#### Scenario: Refund settles during the cooldown
- **WHEN** a cooldown deposit's refund is posted on day 3 of a 7-day cooldown
- **THEN** the cooldown ends 7 days after that, and the Exchange's Workflow's release at the old end publishes nothing

#### Scenario: Release after the restarted end
- **WHEN** the restarted end passes with no record keeping the address
- **THEN** the record's Workflow publishes one release request and completes

#### Scenario: Two refunds settle in turn
- **WHEN** a second cooldown deposit settles after the first, moving the end later
- **THEN** only the second record's Workflow releases the address, once

#### Scenario: Irregular record open at the restarted end
- **WHEN** an `IRREGULAR` record is still open at the restarted end
- **THEN** the address is held for it and released when it closes

#### Scenario: Cooldown deposit closed while confirming
- **WHEN** an operator closes a `COOLDOWN` record in `CONFIRMING` that holds the address after the cooldown's end
- **THEN** the cooldown's end does not move, the hold is released and one release request is published, and the record's Workflow completes without waiting

### Requirement: A refused fee Posting is recorded before a return, a close or a drop moves the record on
An extra deposit in `RETURN_FEE_POSTING_FAILED` SHALL NOT count as posted with no return in flight. A return order or a close SHALL be answered 409 `CSW-EXC-0040` until the fee Posting is recorded, and the operator's retry (`…:FEE:{attempt}:{n}`) SHALL stay offered, a drop recorded since included. A drop SHALL be recorded on such a record, and its reversing Posting SHALL be requested once the fee Posting is recorded.

#### Scenario: Return or close while the fee Posting is refused
- **WHEN** an operator orders a return, or a close, of a record in `RETURN_FEE_POSTING_FAILED`
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Return once the retried fee Posting is recorded
- **WHEN** an operator retries the fee Posting and ledger-service answers `POSTED`
- **THEN** the record is `RETURN_FEE_POSTING_COMPLETED`, and a return order is accepted under `…:RETURN:2`

#### Scenario: Dropped while the fee Posting is refused
- **WHEN** custody-service drops the transfer of a record in `RETURN_FEE_POSTING_FAILED`
- **THEN** the drop is recorded, no reversing Posting is requested, and a retry is still offered. Once the retried fee Posting is recorded, the reversing Posting (`…:DROPPED:1`) is requested

#### Scenario: Business test of a drop while the fee Posting is refused
- **WHEN** a business test fails an extra deposit's return with a network fee, refuses its fee Posting, drops the transfer, retries the fee Posting and answers `POSTED`
- **THEN** the reversing Posting request is published under `…:DROPPED:1`, and after its `POSTED` the record is `DROP_POSTING_COMPLETED`

### Requirement: An operator retries the refused reversal of a closed extra deposit
The retry route SHALL be offered for a record that was closed while its reversal stands refused (`DROP_POSTING_FAILED`), as for any record, and SHALL be carried out in the same transaction as the order and its `RETRY_EXTRA_DEPOSIT_STEP` operator action: the record moves to `DROP_POSTING_TRIGGERED` and the reversal is requested again under the next numbered reference (`…:DROPPED:2`, then `:3`). While such a record awaits its reversal's result (`DROP_POSTING_TRIGGERED`), the retry SHALL also be offered, since no Workflow times the Posting out, and SHALL request the same reference again. A return or a close of such a record SHALL be answered 409 `CSW-EXC-0040`.

#### Scenario: Retry after a refusal
- **WHEN** an operator retries a closed record in `DROP_POSTING_FAILED`
- **THEN** the answer is 200, the reversal is requested under `…:DROPPED:2`, and the action is in the audit trail

#### Scenario: Retry while the result has not come
- **WHEN** an operator retries a closed record in `DROP_POSTING_TRIGGERED`
- **THEN** the answer is 200 and the reversal is requested again under `…:DROPPED:1`

#### Scenario: Return of a dropped closed record
- **WHEN** an operator orders a return of a closed record that was dropped
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is published

### Requirement: A closed record stays settled for its Exchange
A record an operator closed SHALL count as settled for its Exchange whatever its later drop Posting status: it SHALL not count as open, keep the Deposit Address, hold a review, or restart the cooldown again. The Exchange's Status SHALL not change because of the drop or its Posting.

#### Scenario: Exchange Status through the reversal
- **WHEN** an `IRREGULAR` record of an Expired Exchange is closed, then dropped, then its reversal is recorded
- **THEN** the Exchange reads Expired throughout and no Status change is published for the drop

### Requirement: The Ops Console shows the drop of a closed record
The extra deposit in the Ops view of an Exchange SHALL carry `closed`, true once an operator has closed the record, beside its status, `droppedAt` and `retryOffered`.

#### Scenario: A closed record after its drop
- **WHEN** an operator reads the Exchange of a record closed and then dropped
- **THEN** the record reads `closed` true, its status `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED`, and its `droppedAt`

### Requirement: A late confirmation reopens a record closed while confirming
A report that a transfer has reached the confirmations its record needs SHALL, for a record an operator closed while it was confirming and that is still `CLOSED`, be applied by the deposit report's handler, since its Workflow has ended, in one transaction: the record's confirmations are raised, it moves from `CLOSED` to `DEPOSIT_POSTING_TRIGGERED`, the deposit Posting (`CUSTODY` debit, `OWED_TO_GUESTS` credit) is requested under `…:DEPOSIT:1` through the outbox, and the reopen is logged at ERROR. No Workflow SHALL be signalled. A report with fewer confirmations, and a report applied again, SHALL change nothing, so the Posting is requested once.

A reopened record SHALL still count as settled for its Exchange: it SHALL NOT count as open, keep or hold the Deposit Address again, restart the cooldown, or change the Exchange's Status, and the Guest's status page SHALL NOT list it. While it awaits its deposit Posting's result, and once that Posting is refused, an operator's retry SHALL be offered and carried out in the same transaction as the order and its `RETRY_EXTRA_DEPOSIT_STEP` operator action: from `DEPOSIT_POSTING_TRIGGERED` it requests the same reference again, and from `DEPOSIT_POSTING_FAILED` it moves to `DEPOSIT_POSTING_TRIGGERED` under the next numbered reference (`…:DEPOSIT:2`). A return or a close SHALL be answered 409 `CSW-EXC-0040`; an operator reconciles a reopened record by hand until #194. The Ops view SHALL show it with `closed` true, its status and `retryOffered`.

#### Scenario: Late confirmation
- **WHEN** custody-service reports with the confirmations it needs a transfer whose record an operator closed while it was confirming
- **THEN** the record is `DEPOSIT_POSTING_TRIGGERED`, one Posting request under `…:DEPOSIT:1` is published, the reopen is logged at ERROR, and no Workflow is signalled

#### Scenario: Late confirmation reported again
- **WHEN** the same report, or a later one with more confirmations, is applied again
- **THEN** nothing is saved or published

#### Scenario: Confirmations still short
- **WHEN** a record closed while confirming is reported with fewer confirmations than it needs
- **THEN** nothing is saved or published

#### Scenario: A record closed after its Posting is reported again
- **WHEN** a transfer whose record was closed after its Posting is reported again
- **THEN** nothing is saved or published

#### Scenario: The address is not held again
- **WHEN** a reopened record's deposit Posting is recorded after the Deposit Address was released
- **THEN** no hold, release or Status change is published, and the Exchange reads as before the reopen

#### Scenario: Retry of a refused late Posting
- **WHEN** an operator retries a reopened record in `DEPOSIT_POSTING_FAILED`
- **THEN** the answer is 200, the Posting is requested under `…:DEPOSIT:2`, and the action is in the audit trail

#### Scenario: Return or close of a reopened record
- **WHEN** an operator orders a return, or a close, of a reopened record in `DEPOSIT_POSTING_COMPLETED`
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Business test of a close then a late confirmation
- **WHEN** a business test holds the Deposit Address for a confirming extra deposit at the cooldown's end, closes it, then reports its transfer confirmed and answers `POSTED`
- **THEN** one release request is published at the close, one Posting request under `…:DEPOSIT:1` after the report, and the record is `DEPOSIT_POSTING_COMPLETED` with no second release

### Requirement: An extra deposit's return destination is screened before the return is ordered
A return order of an extra deposit SHALL have its destination screened by compliance-service on the deposit's Asset after the order's own checks (replay, returnable, custody-service's validation) and before anything is recorded, under the reference `<exchangeId>:RETURN_DESTINATION:X` followed by the first 16 hex characters of the SHA-256 of the deposit ID, the key and the address joined by newlines. Any decision but proceed SHALL be answered 400 `CSW-EXC-0049` with the message "The return destination cannot be used; give another address or contact support", logged, and recorded as the operator action `RETURN_DESTINATION_REFUSED` against the Exchange; no order SHALL be recorded and nothing SHALL be published.

#### Scenario: Destination clears
- **WHEN** an operator orders the return of a posted extra deposit and screening answers proceed
- **THEN** the return is ordered as before

#### Scenario: Destination refused
- **WHEN** screening answers hold or refuse for the destination
- **THEN** the answer is 400 `CSW-EXC-0049`, the record has no return order, nothing is published, and one `RETURN_DESTINATION_REFUSED` action is recorded with the operator and reason

#### Scenario: Replay not screened
- **WHEN** an order already recorded is sent again with the same key, address and reason
- **THEN** the answer is 200 with the record as it is and nothing is screened

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service gives no answer
- **THEN** the answer is 503 `CSW-EXC-0020` and nothing is recorded
