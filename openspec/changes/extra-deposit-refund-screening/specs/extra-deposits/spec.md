## MODIFIED Requirements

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
