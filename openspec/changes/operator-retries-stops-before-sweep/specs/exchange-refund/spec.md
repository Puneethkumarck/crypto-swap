## MODIFIED Requirements

### Requirement: The limits read is retried within a bound, then the Exchange stops for an operator
The Activity that checks the amount received SHALL NOT be retried when venue-service refuses the quote (a 4xx) or answers something that is not a quote for the pair asked for. Any other failure (venue-service answering 5xx or not answering, the Venue unavailable, no amount between the pair's minimum and maximum) SHALL be retried at most 10 times in all, at most a minute apart. Once it has failed for good, the Exchange SHALL stop for an operator as when the funding address cannot be read (exchange-sweep): in `SWEEP_FAILED` with no sweep transfer, reading as Exchanging with `delayed` true, logged at ERROR with the failure, and the Workflow SHALL wait for an operator's retry or refund (exchange-operator-recovery). No refund SHALL be requested until one is ordered.

#### Scenario: venue-service refuses the quote
- **WHEN** venue-service answers the quote for the Exchange's pair with a 4xx
- **THEN** the check is tried once, the Exchange is in `SWEEP_FAILED` with no sweep transfer, reads as Exchanging with `delayed` true, no transfer request is published and the Workflow is still running

#### Scenario: Quote for another pair
- **WHEN** venue-service answers the quote for BTC to ETH with a quote for ETH to BTC
- **THEN** the check is tried once and the Exchange stops for an operator in `SWEEP_FAILED`

#### Scenario: venue-service unavailable past the bound
- **WHEN** venue-service answers 503 to every quote, on Temporal's time-skipping test environment
- **THEN** the check is tried 10 times, then the Exchange stops for an operator in `SWEEP_FAILED`

#### Scenario: Venue unavailable for a while
- **WHEN** venue-service answers 503 and then the quote on a later attempt
- **THEN** no Stage changes until it answers, and the sweep or the refund then follows as the amount decides

### Requirement: The fee-estimate read is retried within a bound, then the Exchange stops for an operator
The Activity that requests the refund SHALL NOT be retried when custody-service refuses the fee estimate (a 4xx) or answers something that cannot be used: no fee, a fee that is not positive, one for another Asset or paid in another Asset, or one with more decimals than the Asset has. A body cut off while it was read is custody-service unavailable, not an unusable answer. Any other failure SHALL be retried at most 10 times in all, at most a minute apart. Once the Activity has failed for good and no refund was requested, an Activity SHALL move the Exchange to `REFUND_FAILED` with the refund's reason and no refund transfer, publish the Status change to Failed, and log at ERROR, with the failure, that it waits for an operator; the guest read SHALL answer `delayed` true and the Workflow SHALL wait for an operator's retry (exchange-operator-recovery). When an earlier attempt did request the refund, that Activity SHALL change nothing and the Workflow SHALL wait for the refund's result as usual. When an earlier attempt ended the Exchange in `REFUND_UNAVAILABLE`, it SHALL change nothing and the Workflow SHALL go no further; when one ended it in `REFUND_ADDRESS_MISSING` with no Refund Address on file, it SHALL change nothing and the Workflow SHALL wait for the Refund Address. When the request made once the Guest gave a Refund Address fails for good, the Exchange SHALL move from `REFUND_ADDRESS_MISSING` to `REFUND_FAILED` as above. When an operator's retry fails for good the same way, the Exchange SHALL stay in `REFUND_FAILED`, logged at ERROR, and wait for the next order.

#### Scenario: custody-service refuses the estimate
- **WHEN** custody-service answers the fee estimate for BTC with a 4xx
- **THEN** the Activity is tried once, the Exchange is in `REFUND_FAILED` with no refund transfer, reads as Failed with `failedReason` `AMOUNT_OUTSIDE_LIMITS` and `delayed` true, one Status change to Failed is published, no transfer request is published, and the Workflow is still running

#### Scenario: Unusable estimate
- **WHEN** custody-service answers the fee estimate for BTC with a fee in ETH
- **THEN** the Activity is tried once and the Exchange stops for an operator in `REFUND_FAILED`

#### Scenario: custody-service unavailable past the bound
- **WHEN** custody-service answers 503 to every fee estimate, on Temporal's time-skipping test environment
- **THEN** the Activity is tried 10 times, then the Exchange stops for an operator in `REFUND_FAILED`

#### Scenario: Refund requested by an attempt that then failed
- **WHEN** the Activity has failed for good but an earlier attempt moved the Exchange to `REFUND_TRIGGERED`
- **THEN** the Exchange is unchanged, and the Workflow waits for the refund's result and applies it

#### Scenario: Refund already found unavailable
- **WHEN** the Activity has failed for good but an earlier attempt ended the Exchange in `REFUND_UNAVAILABLE`
- **THEN** the Exchange is unchanged and the Workflow completes

#### Scenario: Stop run twice
- **WHEN** the Activity that stops the Exchange runs again
- **THEN** the Exchange and the outbox are as after its first run

#### Scenario: Fee read fails for good after the Refund Address is given
- **WHEN** an Exchange in `REFUND_ADDRESS_MISSING` was given a Refund Address and custody-service then answers the fee estimate for BTC with a 4xx
- **THEN** the Exchange moves to `REFUND_FAILED` with no refund transfer, reads as Failed with `delayed` true, one Status change to Failed is published, and the Workflow waits for an operator

### Requirement: A failed refund stops the Exchange for an operator
When the Workflow receives a failed result for the refund's reference, an Activity SHALL move the Exchange to `REFUND_FAILED`, record the transfer as failed, and log at ERROR that it waits for an operator. The Exchange SHALL read as Failed with `delayed` true, no Posting SHALL be requested, and the Workflow SHALL wait for the operator's retry (exchange-operator-recovery).

#### Scenario: Refund refused
- **WHEN** the Workflow of an Exchange in `REFUND_TRIGGERED` receives a failed result for its refund reference
- **THEN** the Exchange is in `REFUND_FAILED`, reads as Failed with `delayed` true, publishes no Status change, requests no Posting, and the Workflow is still running

### Requirement: The refund Posting's result completes the Exchange or alerts an operator
ledger-service's result for the refund Posting SHALL reach the Workflow through the Posting result consumer, matched by its reference, and SHALL be waited for with `EXCHANGE_POSTING_TIMEOUT`. `POSTED` SHALL move the Exchange to `REFUND_POSTING_COMPLETED`. `REFUSED`, or no result in time, SHALL move it to `REFUND_POSTING_FAILED` and log at ERROR that an operator must record it; the Guest has the coins, so it SHALL stay Refunded with `delayed` false. A refusal SHALL record the refused reference, including one for the current reference that arrives in `REFUND_POSTING_FAILED`. Once the Exchange is in `REFUND_POSTING_COMPLETED` or `REFUND_POSTING_FAILED`, the Deposit Address cooldown SHALL start (deposit-address-cooldown). In `REFUND_POSTING_FAILED` the Workflow SHALL stay open until a later `POSTED` for the current reference completes the step, or an operator's retry does (exchange-operator-recovery).

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `REFUND_POSTING_TRIGGERED` receives `POSTED` for its refund Posting reference
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and its cooldown starts

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its refund Posting reference
- **THEN** the Exchange is in `REFUND_POSTING_FAILED`, reads as Refunded with `delayed` false, its cooldown starts, and the Workflow is still running once the cooldown has ended

#### Scenario: No result in time
- **WHEN** no result for the refund Posting arrives within the Posting timeout
- **THEN** the Exchange is in `REFUND_POSTING_FAILED`, reads as Refunded, its cooldown starts, and a later `POSTED` moves it to `REFUND_POSTING_COMPLETED`

#### Scenario: Retried after a refusal
- **WHEN** an operator's retry of the refused refund Posting is carried out and ledger-service answers `POSTED` for `{exchangeId}:REFUND_POSTING_TRIGGERED:2`
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED` and the Workflow completes once its cooldown has ended
