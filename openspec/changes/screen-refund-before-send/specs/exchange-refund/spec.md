# Spec Delta

## MODIFIED Requirements

### Requirement: A deposit outside the limits is refunded to the Refund Address on file
For an Exchange with a Refund Address whose amount received is outside the pair's limits, once screening of the Refund Address proceeds (refund-screening) an Activity SHALL, in one transaction through the outbox, move the Exchange to `REFUND_TRIGGERED`, record the refund's reason and its refund transfer, and publish one transfer request to custody-service, keyed by the Exchange ID: purpose `REFUND`, the Exchange ID, the deposit's Asset, the amount to send, the Refund Address as destination, no deposit's transfer ID or Deposit Address, and the reference `{exchangeId}:REFUND_TRIGGERED`. custody-service sends a `REFUND` from the Asset's deposit wallet, where the Deposit Address is, and pays the network fee on top of the amount. For BTC and ETH, which pay their network fee in themselves, the Activity SHALL first read custody-service's network-fee estimate for the Asset, outside any transaction, and the amount to send SHALL be the deposit less that estimate, the estimate being withheld toward the fee. For USDT and USDC, whose fee is paid in ETH, no estimate SHALL be read and the whole deposit SHALL be sent, nothing withheld. No Margin SHALL be taken. Once the refund is requested, running the Activity again SHALL change nothing and ask custody-service nothing.

#### Scenario: BTC refund less the fee estimate
- **WHEN** a BTC Exchange's 0.5 BTC deposit is above the pair's maximum, screening proceeds for its Refund Address, and custody-service estimates the BTC network fee at 0.0001 BTC
- **THEN** one transfer request is published on custody-service's transfer request topic, keyed by the Exchange ID, with purpose `REFUND`, the Exchange ID, BTC, 0.4999, the Refund Address as destination, no deposit fields and the reference `{exchangeId}:REFUND_TRIGGERED`

#### Scenario: Token refunded whole
- **WHEN** a USDT Exchange's 50 USDT deposit is below the pair's minimum
- **THEN** the transfer request is for 50 USDT, and custody-service is not asked for a fee estimate

#### Scenario: Failed while the refund is in flight
- **WHEN** the refund is requested
- **THEN** the Exchange reads as Failed with `failedReason` `AMOUNT_OUTSIDE_LIMITS` and `delayed` false, and one Status change to Failed, keyed by the Exchange ID, is published in the same transaction as the transfer request

#### Scenario: custody-service unavailable for a while
- **WHEN** custody-service cannot give the fee estimate (it answers 503, or does not answer) and then gives it on a later attempt
- **THEN** no Stage changes and nothing is published until it answers, and the refund is then requested as above

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the refund runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, one transfer request was published, and custody-service is not asked again for the fee

### Requirement: An operator's Refund Address is refused once the refund is requested
The operator's Refund Address SHALL be refused with 409 and error code `CSW-EXC-0033`, calling custody-service for nothing and recording nothing, when a refund transfer is recorded, when the Exchange is in Refund Pending with a Refund Address already given (its refund is being requested), in either case other than in `REFUND_SCREENING_FAILED`, where a refund transfer on record has failed and sent nothing, when it is Finished or Expired, or when its deposit is no larger than the network fee (`REFUND_UNAVAILABLE`), unless a cooldown deposit of the Exchange waits for a Refund Address and could be told (cooldown-deposit-refund-pending), with none on file.

#### Scenario: Refund already requested
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `UNAPPROVED_REFUND_TRIGGERED` or Refunded
- **THEN** the answer is 409 with error code `CSW-EXC-0033`, custody-service is not called and nothing is recorded

#### Scenario: Refund of a given address under way
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` whose Guest has already given one
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

#### Scenario: Nothing to refund
- **WHEN** an operator sets a Refund Address on an Exchange that is Finished, Expired, or in `REFUND_UNAVAILABLE`, with no cooldown deposit waiting for one
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

#### Scenario: Finished Exchange with a deposit waiting
- **WHEN** an operator sets a Refund Address on a Finished Exchange with a cooldown deposit in `REFUND_ADDRESS_MISSING`
- **THEN** the answer is 200, the address is on file, and the deposit's return to it is requested

#### Scenario: Refund being screened
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_SCREENING_TRIGGERED`
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

### Requirement: An Exchange waiting for a Refund Address is refunded to the operator's
When the operator sets the Refund Address on an Exchange in Refund Pending that waits for one (Stage `REFUND_ADDRESS_MISSING`, or one of the holding Stages in which a Guest's address is wanted (unclaimed-funds), none on file), or in `REFUND_SCREENING_FAILED` after screening stopped the refund to the address on file (refund-screening), exchange-service SHALL tell the Workflow through the outbox in the same transaction, as for a Guest's address, and the Workflow SHALL then request the refund to that address, from the holding wallet once the deposit was moved there.

#### Scenario: Waiting Exchange refunded
- **WHEN** an operator sets a valid Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` with none on file
- **THEN** the answer is 200 with Status `REFUND_PENDING` and that Refund Address, and the Workflow requests a refund to it

#### Scenario: The Guest's form after the operator
- **WHEN** a Guest gives a Refund Address with the action secret after an operator has set one in Refund Pending
- **THEN** the answer is 409 with error code `CSW-EXC-0031` and the operator's address stays on file

#### Scenario: Another address after a refusal
- **WHEN** an operator sets a valid Refund Address on an Exchange in `REFUND_SCREENING_FAILED`
- **THEN** the answer is 200 with the new address on file, one `SET_REFUND_ADDRESS` action is recorded, and the Workflow screens the new address before any refund is sent
