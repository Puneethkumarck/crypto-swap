## ADDED Requirements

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
Once its deposit Posting is recorded, a `COOLDOWN` record that is not below the minimum SHALL be screened: its Workflow SHALL publish compliance-service's deposit screening request with the record's transaction hash, amount, Asset and Deposit Address and the reference `{exchangeId}:X{hash}:SCREENING:{n}`, and wait `EXCHANGE_SCREENING_TIMEOUT` for the decision. `PROCEED` and `REFUSE` SHALL let the refund go on; `HOLD` SHALL stop the record in `SCREENING_HELD`, log at ERROR with the Exchange ID and the transfer ID, and keep the address until a decision (#169). Past the timeout the Workflow SHALL log at ERROR, mark the record delayed and keep waiting; an operator's retry SHALL request the screening again under the next number, since compliance-service answers a repeated reference with nothing. A decision on an earlier request of the record SHALL still be applied while it awaits screening.

#### Scenario: Screening lets it proceed
- **WHEN** compliance-service answers `PROCEED` for a posted cooldown deposit
- **THEN** the record leaves screening and its refund is ordered

#### Scenario: Screening refuses it
- **WHEN** compliance-service answers `REFUSE`
- **THEN** the record's refund is ordered, as for an Exchange's own refused deposit

#### Scenario: Screening holds it
- **WHEN** compliance-service answers `HOLD`
- **THEN** the record is `SCREENING_HELD`, an ERROR line names the Exchange ID and the transfer ID, no refund is requested, and the Exchange keeps its Status

#### Scenario: Screening decision late
- **WHEN** no decision arrives within `EXCHANGE_SCREENING_TIMEOUT`, and one arrives later
- **THEN** an ERROR line names the Exchange and the record, the record reads delayed, and the late decision is still applied

#### Scenario: Below the minimum
- **WHEN** a cooldown deposit below its Asset's minimum is posted
- **THEN** it is not screened or refunded, does not keep the address, and stays returnable by an operator

### Requirement: A screened cooldown deposit is refunded to the Refund Address on file
After screening lets it go on, the record's next step SHALL read custody-service's fee estimate for BTC and ETH outside the transaction and, in one transaction, order a refund to the Exchange's Refund Address: the amount less the fee estimate for BTC and ETH, the whole amount for USDT and USDC, published as #39's `RETURN_DEPOSIT` request with reference `{exchangeId}:X{hash}:RETURN:{attempt}` and followed by #39's return Posting, timeouts and retries. With no Refund Address on the Exchange the record SHALL stop in `REFUND_ADDRESS_MISSING`; with a fee estimate at least the amount, or one custody-service refuses or cannot give, in `REFUND_UNAVAILABLE`. Each stop SHALL log at ERROR with the Exchange ID and the transfer ID and keep the address.

#### Scenario: Refund of a BTC cooldown deposit
- **WHEN** a screened cooldown deposit of 0.01 BTC has a fee estimate of 0.0001 BTC and the Exchange's Refund Address is on file
- **THEN** a return of 0.0099 BTC to the Refund Address is requested with 0.0001 BTC withheld, and once it completes and its Posting is recorded the record is settled

#### Scenario: Refund of a USDT cooldown deposit
- **WHEN** a screened cooldown deposit of 50 USDT is refunded
- **THEN** 50 USDT is sent to the Refund Address and no fee estimate is read

#### Scenario: No Refund Address
- **WHEN** a screened cooldown deposit's Exchange has no Refund Address
- **THEN** the record is `REFUND_ADDRESS_MISSING`, an ERROR line names the Exchange ID and the transfer ID, and nothing is published

#### Scenario: Fee at least the amount
- **WHEN** the fee estimate for a screened BTC cooldown deposit is at least its amount
- **THEN** the record is `REFUND_UNAVAILABLE`, an ERROR line names the Exchange ID and the transfer ID, and nothing is published

#### Scenario: Next step run twice
- **WHEN** the Activity that orders the refund runs again for the same record
- **THEN** one return request was published and the record is as after its first run

### Requirement: Operator orders on a cooldown deposit
An operator's return and close (#39) SHALL be accepted for a `COOLDOWN` record in `REFUND_ADDRESS_MISSING` or `REFUND_UNAVAILABLE`, and in the posted states #39 accepts them in. A record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED` or `SCREENING_HELD` SHALL refuse a return or a close with 409 `CSW-EXC-0040`. A retry SHALL be offered after a screening timeout, as after a Posting's.

#### Scenario: Return while held by screening
- **WHEN** an operator orders the return of a record in `SCREENING_HELD`
- **THEN** the answer is 409 `CSW-EXC-0040` and nothing is recorded

#### Scenario: Close when no Refund Address is on file
- **WHEN** an operator closes a record in `REFUND_ADDRESS_MISSING` with a reason
- **THEN** the record is closed, its Workflow completes, and the action is in the audit trail

### Requirement: A drop of a screened cooldown deposit reverses its Posting
A drop reported for a `COOLDOWN` record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `REFUND_ADDRESS_MISSING` or `REFUND_UNAVAILABLE` SHALL request #39's drop Posting, as for a posted record.

#### Scenario: Drop while held by screening
- **WHEN** custody-service drops the transfer of a record in `SCREENING_HELD`
- **THEN** the drop Posting `…:DROPPED:1` is requested

### Requirement: Each settled cooldown deposit restarts the cooldown
When a `COOLDOWN` record not below the minimum is settled (its return posted or closed) while the cooldown has started and the address is not released, the cooldown's end SHALL move to the later of its end and the settlement time plus `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, in the transaction that settles it. The record's Workflow SHALL wait until that end and then run an Activity that, once: does nothing when the address is released or the end has moved later again; holds the address for an open record that keeps it; and otherwise releases the address and publishes the release request.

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

## MODIFIED Requirements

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

### Requirement: An open extra deposit makes the Exchange read Verifying
An `IRREGULAR` record SHALL count as open from its creation until it is closed, dropped or returned and posted, unless it is below the minimum. While any record counts as open, the Exchange's Status SHALL be Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`, whatever its Stage. A Status change SHALL be published when the first such record opens and when the last closes. A `COOLDOWN` record SHALL never count as open: it keeps the address without the overlay. The Exchange's own flow SHALL NOT wait on any record.

#### Scenario: Exchange finishes while a record is open
- **WHEN** an Exchange with an open record completes its payout
- **THEN** its Stage is `PAYOUT_COMPLETED`, it reads Verifying with `ownStatus` Finished and its payout, the Finished email is sent, and the payout's Posting is requested

#### Scenario: Last record closes
- **WHEN** the last open record of a Finished Exchange closes
- **THEN** the Exchange reads Finished and one Finished record is published on the Status topic

#### Scenario: Cooldown deposit keeps the Status
- **WHEN** a Finished Exchange has an open `COOLDOWN` record and no `IRREGULAR` one
- **THEN** it reads Finished, a search by Verifying does not find it, and no Status change is published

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
