## MODIFIED Requirements

### Requirement: Every reference fits custody-service's limit
Every reference the extra deposits use SHALL be `{exchangeId}:X{first 10 hex of the SHA-256 of the transfer ID}:{STEP}:{N}`. `{STEP}` is one of `DEPOSIT` (its Posting), `RETURN` (the return transfer), `RETURNED` (the return's Posting), `DROPPED` (the reversing Posting after a drop) `FEE` (the fee Posting of a failed return), `HOLD` (the move to the holding wallet), `HELD` (the move's Posting), `CLAIM` (the refund from the holding wallet) and `CLAIMED` (its Posting). `{N}` counts the attempt. Each reference SHALL be at most 64 characters.

#### Scenario: Longest reference
- **WHEN** the reference for attempt 999 of each step is built
- **THEN** each is at most 64 characters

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

### Requirement: A screened cooldown deposit is refunded to the Refund Address on file
After screening lets it go on, or an operator's `REFUND` decision without a re-screen, the record's next step SHALL read custody-service's fee estimate for BTC and ETH outside the transaction and, in one transaction, order a refund to the Exchange's Refund Address: the amount less the fee estimate for BTC and ETH, the whole amount for USDT and USDC, published as #39's `RETURN_DEPOSIT` request with reference `{exchangeId}:X{hash}:RETURN:{attempt}` and followed by #39's return Posting, timeouts and retries. With no Refund Address on the Exchange the record SHALL wait in `REFUND_ADDRESS_MISSING` for one (cooldown-deposit-refund-pending), with no ERROR line; with a fee estimate at least the amount, or one custody-service refuses or cannot give, in `REFUND_UNAVAILABLE`. That stop SHALL log at ERROR with the Exchange ID and the transfer ID and keep the address.

#### Scenario: Refund of a BTC cooldown deposit
- **WHEN** a screened cooldown deposit of 0.01 BTC has a fee estimate of 0.0001 BTC and the Exchange's Refund Address is on file
- **THEN** a return of 0.0099 BTC to the Refund Address is requested with 0.0001 BTC withheld, and once it completes and its Posting is recorded the record is settled

#### Scenario: Refund of a USDT cooldown deposit
- **WHEN** a screened cooldown deposit of 50 USDT is refunded
- **THEN** 50 USDT is sent to the Refund Address and no fee estimate is read

#### Scenario: Refund after a review decision
- **WHEN** an operator's `REFUND` moves a held BTC record to `REFUND_DECIDED`
- **THEN** its Workflow reads the fee estimate and requests the return to the Refund Address, as after a `PROCEED`

#### Scenario: No Refund Address
- **WHEN** a screened cooldown deposit's Exchange has no Refund Address
- **THEN** the record is `REFUND_ADDRESS_MISSING`, the Exchange reads Refund Pending, no ERROR line is written, and nothing is sent to custody-service

#### Scenario: Fee at least the amount
- **WHEN** the fee estimate for a screened BTC cooldown deposit is at least its amount
- **THEN** the record is `REFUND_UNAVAILABLE`, an ERROR line names the Exchange ID and the transfer ID, and nothing is published

#### Scenario: Next step run twice
- **WHEN** the Activity that orders the refund runs again for the same record
- **THEN** one return request was published and the record is as after its first run

### Requirement: Operator orders on a cooldown deposit
An operator's return and close (#39) SHALL be accepted for a `COOLDOWN` record in `REFUND_ADDRESS_MISSING` or `REFUND_UNAVAILABLE`, and in the posted states #39 accepts them in. A close SHALL also be accepted in `HOLDING_MOVE_FAILED`. A record in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, one of the `HOLDING_POSTING_*` states or one of the `HOLDING_REFUND_*` states SHALL refuse a return or a close with 409 `CSW-EXC-0040`, since its coins are moving or in the holding wallet; a record settled in `NOTHING_TO_REFUND` SHALL refuse them as a settled record does. A record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `KEPT` or `REFUND_DECIDED` SHALL refuse a return or a close with 409 `CSW-EXC-0040`. A retry SHALL be offered after a screening timeout, as after a Posting's, in `HOLDING_MOVE_FAILED`, `HOLDING_REFUND_FAILED` and `HOLDING_REFUND_POSTING_FAILED` (the step again under the next reference), and never for a `KEPT` record.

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

### Requirement: A drop of a screened cooldown deposit reverses its Posting
A drop reported for a `COOLDOWN` record in `SCREENING_TRIGGERED`, `SCREENING_COMPLETED`, `SCREENING_HELD`, `KEPT`, `REFUND_DECIDED`, `REFUND_ADDRESS_MISSING`, `REFUND_UNAVAILABLE` or `HOLDING_MOVE_FAILED` (its coins never left the Deposit Address) SHALL request #39's drop Posting, as for a posted record. A drop reported once a move was requested and has not failed SHALL be recorded on the record (`droppedAt`), shown to an operator, with no Posting.

#### Scenario: Drop while held by screening
- **WHEN** custody-service drops the transfer of a record in `SCREENING_HELD`
- **THEN** the drop Posting `…:DROPPED:1` is requested
