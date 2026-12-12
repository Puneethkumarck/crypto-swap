# exchange-refund Specification

## Purpose

How exchange-service refunds an Exchange whose amount received is outside the pair's limits: the Exchange moves to Failed, the deposit less the network fee for BTC and ETH, and whole for tokens, is sent to the Refund Address through custody-service with no Margin taken, the result reaches the Exchange Workflow as a signal, and the refund and its network fee are recorded in the Ledger (ADR-0002, ADR-0014, ADR-0024).

## Requirements

### Requirement: The amount received is checked against the pair's fresh limits before the sweep
After a proceed decision, and before the sweep is requested, an Activity SHALL read the pair's current terms from venue-service, as the Estimate does (ADR-0024, "a fresh Estimate before the sweep"), and SHALL compare the amount received with the pair's minimum and maximum, both bounds included. Within them the same read's fresh Estimate SHALL be compared with the original (exchange-approval), and the Exchange SHALL go on to the sweep on the amount received (exchange-sweep) unless it drifted. Outside them it SHALL be refunded with the reason `AMOUNT_OUTSIDE_LIMITS`. The check SHALL change nothing on the Exchange but the move to Awaiting Approval on a drift (exchange-approval). Run again once the sweep is requested, it SHALL answer within the limits, once Awaiting Approval was entered, drifted, and once a refund is due for the amount, outside them, without asking venue-service.

#### Scenario: Within the limits
- **WHEN** a BTC Exchange's 0.5 BTC deposit is screened clear and venue-service quotes the pair with limits 0.0001 to 100 BTC
- **THEN** the sweep of 0.5 BTC is requested and no refund is requested

#### Scenario: Equal to the minimum
- **WHEN** the amount received equals the pair's minimum
- **THEN** it is within the limits and the sweep is requested

#### Scenario: Equal to the maximum
- **WHEN** the amount received equals the pair's maximum
- **THEN** it is within the limits and the sweep is requested

#### Scenario: Below the minimum
- **WHEN** the amount received is below the pair's minimum
- **THEN** no sweep is requested and the deposit is refunded with the reason `AMOUNT_OUTSIDE_LIMITS`

#### Scenario: Above the maximum
- **WHEN** a BTC Exchange's 0.5 BTC deposit is screened clear and venue-service now quotes the pair with a maximum of 0.1 BTC
- **THEN** no sweep is requested and the deposit is refunded with the reason `AMOUNT_OUTSIDE_LIMITS`

#### Scenario: Limits read for the Exchange's pair
- **WHEN** the amount received of an Exchange that sends USDT for BTC is checked
- **THEN** venue-service is asked for the quote of USDT to BTC

#### Scenario: Check run again after the sweep was requested
- **WHEN** the Activity that checks the amount runs again for an Exchange whose sweep is requested
- **THEN** it answers within the limits, venue-service is not asked, and the Exchange is unchanged

#### Scenario: Check run again after Awaiting Approval was entered
- **WHEN** the Activity that checks the amount runs again for an Exchange that entered `AWAITING_APPROVAL`
- **THEN** it answers drifted, venue-service is not asked, and the Exchange is unchanged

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

### Requirement: A deposit no larger than the network fee is not refunded
When the deposit of a BTC or ETH Exchange is no larger than custody-service's fee estimate for returning it, the Activity SHALL publish no transfer request and SHALL move the Exchange to `REFUND_UNAVAILABLE`, a Stage it does not leave, with the refund's reason and no refund transfer, publishing the Status change to Failed and logging at INFO the deposit and the estimate. No Posting SHALL be requested: the deposit stays owed to the Guest in the Ledger. The guest read SHALL answer `refund` with state `NOTHING_TO_REFUND` and `delayed` false, and the Workflow SHALL complete.

#### Scenario: Deposit below the fee
- **WHEN** a BTC Exchange's 0.00005 BTC deposit is below the pair's minimum and custody-service estimates the fee at 0.0001 BTC
- **THEN** no transfer request and no Posting request is published, the Exchange is in `REFUND_UNAVAILABLE`, reads as Failed with refund state `NOTHING_TO_REFUND`, one Status change to Failed is published, and the Workflow completes

#### Scenario: Deposit equal to the fee
- **WHEN** the deposit equals the fee estimate
- **THEN** nothing is refunded and the Exchange is in `REFUND_UNAVAILABLE`

#### Scenario: Deposit just above the fee
- **WHEN** a 0.00010001 BTC deposit is outside the limits and the fee estimate is 0.0001 BTC
- **THEN** a refund of 0.00000001 BTC is requested

### Requirement: exchange-service keeps its own copy of the refund transfer
The Exchange SHALL keep why its refund is due and, once requested, its refund transfer: the reference, the amount sent, the amount withheld toward the network fee (zero for a token), the destination, its state (`REQUESTED`, `COMPLETED` or `FAILED`), and, once custody-service reports them, the transaction hash and the network fee with its Asset. Both SHALL be written in the transaction that changes them.

#### Scenario: Requested
- **WHEN** the refund of a 0.5 BTC deposit is requested with a fee estimate of 0.0001 BTC
- **THEN** the stored refund transfer holds the reference `{exchangeId}:REFUND_TRIGGERED`, 0.4999 BTC sent, 0.0001 BTC withheld, the Refund Address and state `REQUESTED`, with no hash

#### Scenario: Completed with an ETH fee for a token
- **WHEN** custody-service reports a USDT refund completed with hash `H` and a network fee of 0.002 ETH
- **THEN** the stored refund transfer is in state `COMPLETED` with hash `H` and the fee 0.002 ETH

#### Scenario: Failed
- **WHEN** custody-service reports the refund failed
- **THEN** the stored refund transfer is in state `FAILED`, with the hash if the result carries one

### Requirement: A confirmed refund moves the Exchange to Refunded
custody-service's result for the refund SHALL reach the Workflow through the transfer result consumer (exchange-sweep), matched by its reference. A completed result SHALL record the hash and fee, move the Exchange to `REFUND_COMPLETED`, which reads as Refunded, and publish the Status change to Refunded. The guest read SHALL then answer `refund` with state `REFUNDED`, the amount sent and the hash.

#### Scenario: Refund confirmed
- **WHEN** the Workflow of an Exchange in `REFUND_TRIGGERED` receives a completed result for its refund reference with hash `H`
- **THEN** the Exchange is in `REFUND_COMPLETED` and reads as Refunded with the hash `H`, one Status change to Refunded is published, and the refund's Posting is requested

#### Scenario: Sweep result does not answer the refund
- **WHEN** the Workflow waiting on its refund receives a transfer result with the sweep's reference
- **THEN** it changes nothing and keeps waiting

### Requirement: A failed refund stops the Exchange for an operator
When the Workflow receives a failed result for the refund's reference, an Activity SHALL move the Exchange to `REFUND_FAILED`, record the transfer as failed, and log at ERROR that it waits for an operator. The Exchange SHALL read as Failed with `delayed` true, no Posting SHALL be requested, and the Workflow SHALL wait for the operator's retry (exchange-operator-recovery).

#### Scenario: Refund refused
- **WHEN** the Workflow of an Exchange in `REFUND_TRIGGERED` receives a failed result for its refund reference
- **THEN** the Exchange is in `REFUND_FAILED`, reads as Failed with `delayed` true, publishes no Status change, requests no Posting, and the Workflow is still running

### Requirement: The refund wait has a timeout, then an operator
The wait for the refund's result SHALL end after `EXCHANGE_REFUND_TIMEOUT`, 2 hours by default. Past it, an Activity SHALL move the Exchange to `REFUND_FAILED` and log at ERROR that it waits for an operator; the guest read SHALL answer `delayed` true. The Workflow SHALL keep waiting and apply a later result as before it.

#### Scenario: No refund result in time
- **WHEN** no transfer result arrives within the refund timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `REFUND_FAILED`, reads as Failed with `delayed` true, its refund transfer is still `REQUESTED`, and the Workflow is still running

#### Scenario: Late completed refund
- **WHEN** a completed result for the refund reference arrives after the timeout
- **THEN** the Exchange moves to `REFUND_COMPLETED`, reads as Refunded with `delayed` false, and the refund's Posting is requested

#### Scenario: Late failed refund
- **WHEN** a failed result for the refund reference arrives after the timeout
- **THEN** the Exchange stays in `REFUND_FAILED`, its refund transfer becomes `FAILED`, and no Posting is requested

#### Scenario: Invalid timeout
- **WHEN** `EXCHANGE_REFUND_TIMEOUT` is zero or negative
- **THEN** the service does not start

### Requirement: The refund and its network fee are recorded in the Ledger, with no Margin
Once the refund is confirmed, an Activity SHALL move the Exchange to `REFUND_POSTING_TRIGGERED` and publish through the outbox, keyed by the Exchange ID, a Posting request `{exchangeId}:REFUND_POSTING_TRIGGERED`, `Refund to the Guest`: `OWED_TO_GUESTS` debit of the deposit, `CUSTODY` credit of the amount sent, `NETWORK_FEES` credit of the amount withheld when it is positive, and, for a reported fee above zero, `NETWORK_FEES` debit and `CUSTODY` credit in the fee's Asset. It SHALL hold no `MARGIN` entry. A gap between the amount withheld and the fee paid stays in `NETWORK_FEES`.

#### Scenario: BTC refund Posting
- **WHEN** a 0.5 BTC deposit's refund of 0.4999 BTC, 0.0001 BTC withheld, is confirmed with a fee of 0.00008 BTC
- **THEN** one Posting request is published with the reference `{exchangeId}:REFUND_POSTING_TRIGGERED`, a debit of `OWED_TO_GUESTS` 0.5 BTC, a credit of `CUSTODY` 0.4999 BTC, a credit of `NETWORK_FEES` 0.0001 BTC, a debit of `NETWORK_FEES` 0.00008 BTC and a credit of `CUSTODY` 0.00008 BTC, and no `MARGIN` entry

#### Scenario: Token refund Posting with an ETH fee
- **WHEN** a 50 USDT refund is confirmed with a fee of 0.002 ETH
- **THEN** the Posting request debits `OWED_TO_GUESTS` and credits `CUSTODY` 50 USDT, and debits `NETWORK_FEES` and credits `CUSTODY` 0.002 ETH, so it balances per Asset

#### Scenario: No fee reported
- **WHEN** the refund's result carried no network fee
- **THEN** the Posting request holds only the `OWED_TO_GUESTS`, `CUSTODY` and, when something was withheld, `NETWORK_FEES` credit entries

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the refund's Posting runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one Posting request was published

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

### Requirement: Refund results are applied once
The Workflow SHALL apply only the first result whose reference is the one it is waiting on; a result for another reference, a redelivered result, or a result after one was applied SHALL change nothing. The Activity that applies a result SHALL change nothing when the Exchange has already left that step.

#### Scenario: Same refund result consumed twice
- **WHEN** the same completed refund result is consumed twice
- **THEN** the Exchange passes `REFUND_COMPLETED` once, one Status change to Refunded and one refund Posting request are published

#### Scenario: Apply Activity run twice
- **WHEN** the Activity that applies a refund result or a refund Posting result runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: Business tests play the refund as events
The business tests SHALL take an Exchange through deposit, Posting and a proceed decision with venue-service's quote and custody-service's fee estimate answered by stubs, read the refund request exchange-service publishes, publish custody-service's result and ledger-service's result as those services would, and assert on what the public API answers, on the Status topic and on every request published.

#### Scenario: Refunded end to end
- **WHEN** a business test plays a 0.5 BTC deposit above the pair's maximum through the refund and its Posting
- **THEN** the refund request is for 0.5 BTC less the fee estimate, to the Refund Address, the public API answers Failed while it is in flight and Refunded with the hash once confirmed, the refund Posting request holds the entries above, and the Status topic carries Confirming, Failed and Refunded, in that order

#### Scenario: Nothing to refund end to end
- **WHEN** a business test plays a deposit no larger than the fee estimate, outside the limits
- **THEN** the public API answers Failed with refund state `NOTHING_TO_REFUND`, and no transfer request and no refund Posting request are published

#### Scenario: No Refund Address end to end
- **WHEN** a business test creates an Exchange with no Refund Address, plays a deposit outside the limits, gives a Refund Address through the public route with the action secret, and plays custody-service's and ledger-service's results
- **THEN** the public API answers Refund Pending with refund state `NO_REFUND_ADDRESS` and `delayed` false and no transfer request is published until the address is given; then the refund request is for the deposit less the fee estimate, to the address given, the public API answers Refunded with the hash once confirmed, and the Status topic carries Confirming, Refund Pending, Failed and Refunded, in that order

#### Scenario: Wrong action secret end to end
- **WHEN** a business test gives a Refund Address to an Exchange in Refund Pending with an action secret that is not the Exchange's
- **THEN** the answer is 403, the public API still answers Refund Pending with refund state `NO_REFUND_ADDRESS`, and no transfer request is published

### Requirement: An Exchange with no Refund Address waits in Refund Pending
When the amount received is outside the pair's limits and no Refund Address is on file, the Activity SHALL request no refund and read no fee estimate. It SHALL move the Exchange to `REFUND_ADDRESS_MISSING`, which reads as Refund Pending, with the refund's reason and no refund transfer, publish the Status change to Refund Pending, and log at INFO that it waits for the Guest's Refund Address. The guest read SHALL answer `refund` state `NO_REFUND_ADDRESS` and `delayed` false.

#### Scenario: No Refund Address
- **WHEN** an Exchange created without a Refund Address receives a deposit above the pair's maximum and screening lets it proceed
- **THEN** no transfer request is published, custody-service is not asked for a fee estimate, the Exchange is in `REFUND_ADDRESS_MISSING`, reads as Refund Pending with refund state `NO_REFUND_ADDRESS` and `delayed` false, one Status change to Refund Pending is published, and the Workflow is still running

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the refund runs again for an Exchange in `REFUND_ADDRESS_MISSING` with no Refund Address on file
- **THEN** the Exchange and the outbox are as after its first run and custody-service is not asked for a fee estimate

### Requirement: The Guest gives a Refund Address with the action secret
exchange-service SHALL answer `POST /v1/guest/exchanges/{exchangeId}/refund-address`, a public route, with a body of the Refund Address and the action secret and a required `Idempotency-Key` header, a random (version 4) UUID as at creation, since the address starts the refund (Architecture standard, Idempotency keys). It SHALL check, in this order: the action secret against the stored hash; whether this key already gave a Refund Address; that a Refund Address is wanted (Stage `REFUND_ADDRESS_MISSING`, or after the move to the holding wallet `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` or one of the three `HOLDING_POSTING_*` Stages (unclaimed-funds), none on file and none held; or, whatever the Stage, while a cooldown deposit of the Exchange waits for a Refund Address and could be told (cooldown-deposit-refund-pending), none on file and none held); the address for the Asset sent, through custody-service, as at creation. It SHALL then save the address with the key and answer 200 with the Exchange as the guest read does; after the move to the holding wallet, or after any move of a deposit of the Exchange (cooldown-deposit-refund-pending), the address SHALL instead be held for an operator with the key (unclaimed-funds), the Workflow not told, and the answer SHALL carry refund state `ADDRESS_HELD`. A repeat with the same key and address SHALL answer 200 with the Exchange as it is, ask custody-service nothing and publish nothing; the same key with another address SHALL answer 422 with `CSW-EXC-0018`.

#### Scenario: Refund Address given
- **WHEN** a Guest posts a valid BTC address and the Exchange's action secret for a BTC Exchange in Refund Pending
- **THEN** the answer is 200 with Status `REFUND_PENDING`, `refund` state `REFUNDING` with no amount, `delayed` false and no Refund Address in the body, and the Exchange holds the address

#### Scenario: Address not valid for the Asset sent
- **WHEN** custody-service judges the posted address not valid for the Asset sent
- **THEN** the answer is 400 with `CSW-EXC-0016`, the Exchange is unchanged and nothing is published

#### Scenario: custody-service unavailable
- **WHEN** custody-service cannot answer the address check
- **THEN** the answer is 503 with `CSW-EXC-0020`, and the Exchange is unchanged

#### Scenario: Retry with the same key
- **WHEN** the Guest's first request saved the address but its answer was lost, and the Guest sends the same address with the same `Idempotency-Key`
- **THEN** the answer is 200 with the Exchange as it is, custody-service is asked once in all, and one refund transfer is requested

#### Scenario: Same key, another address
- **WHEN** a request carries the `Idempotency-Key` of the address on file with another address
- **THEN** the answer is 422 with `CSW-EXC-0018` and the Exchange is unchanged

#### Scenario: No key
- **WHEN** the request carries no `Idempotency-Key`, or one that is not a random UUID
- **THEN** the answer is 400 with `CSW-EXC-0001`, custody-service is not asked, and the Exchange is unchanged

#### Scenario: No Refund Address wanted
- **WHEN** the action secret is right and the Exchange is in none of those Stages (`HOLDING_MOVE_FAILED` among them), or a Refund Address is already on file or held there, given with another key
- **THEN** the answer is 409 with `CSW-EXC-0031`, custody-service is not asked, and the Exchange is unchanged

#### Scenario: Unknown Exchange
- **WHEN** the Exchange ID names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Malformed body
- **WHEN** the Refund Address is blank or longer than 128 characters
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

### Requirement: A Refund Address is refused without the Exchange's action secret
A request to give a Refund Address with no action secret SHALL answer 400 with `CSW-EXC-0001`, and one whose action secret neither hashes to the Exchange's action secret nor to one of its action tokens (action-tokens) SHALL answer 403 with `CSW-EXC-0030`, whatever its Stage. The hashes SHALL be compared in constant time. A refused request SHALL change nothing, publish nothing and ask custody-service nothing. No answer and no log line SHALL carry the secret, a token, their hashes or the address.

#### Scenario: Wrong action secret
- **WHEN** a request for an Exchange in Refund Pending carries an action secret that is not the Exchange's
- **THEN** the answer is 403 with `CSW-EXC-0030`, custody-service is not asked, the Exchange is unchanged and nothing is published

#### Scenario: No action secret
- **WHEN** the request carries no action secret
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

#### Scenario: Wrong secret on an Exchange that wants no address
- **WHEN** a request with a wrong action secret names an Exchange in Exchanging
- **THEN** the answer is 403 with `CSW-EXC-0030`, not 409

#### Scenario: An action token of the Exchange
- **WHEN** a request for an Exchange in Refund Pending carries one of the Exchange's action tokens in place of the secret
- **THEN** the address is checked and recorded as with the secret

### Requirement: A given Refund Address reaches the Workflow through the outbox
The Refund Address SHALL be saved in one transaction with an outbox entry keyed by the Exchange ID. After it commits, the outbox relay SHALL signal the Exchange's Workflow that a Refund Address was given, and SHALL retry until the signal is delivered. Two requests for one Exchange that race SHALL save one address; the other SHALL be refused with 409. A signal to a Workflow that has closed SHALL be dropped and logged at ERROR, for an operator to send the refund.

#### Scenario: Signal relayed
- **WHEN** a Refund Address is saved
- **THEN** the Exchange's Workflow receives one Refund Address signal

#### Scenario: Signal retried
- **WHEN** Temporal does not answer the first signal
- **THEN** the relay tries again and the Workflow receives the signal

#### Scenario: Workflow already closed
- **WHEN** the Refund Address signal is relayed for an Exchange whose Workflow has closed
- **THEN** the signal is dropped and an ERROR line names the Exchange ID and says an operator must send the refund (`Signal dropped: the Exchange Workflow has closed, so an operator must send the refund exchangeId=...`)

### Requirement: The Workflow waits for the Refund Address, then refunds
In `REFUND_ADDRESS_MISSING` the Workflow SHALL wait for the Refund Address signal until the holding-move timer fires, and then moves the deposit to the holding wallet and goes on waiting with no deadline, as the Guest's claim does not expire (ADR-0004, unclaimed-funds). On the signal it SHALL request the refund again, now reading the fee estimate: the refund is sent, or the Exchange moves to `REFUND_UNAVAILABLE` or `REFUND_FAILED`, as for an Exchange with a Refund Address at creation, each publishing the Status change to Failed. A refund after a decline or a timeout in Awaiting Approval (exchange-approval) is sent in `UNAPPROVED_REFUND_TRIGGERED` instead, which stays Refund Pending and publishes no Status change; its other ways out are as above. A second signal SHALL change nothing.

#### Scenario: Refund sent once the address is given
- **WHEN** the Workflow of a BTC Exchange in `REFUND_ADDRESS_MISSING` receives the Refund Address signal and custody-service estimates the fee at 0.0001 BTC for a 0.5 BTC deposit
- **THEN** one transfer request is published for 0.4999 BTC to the address given with the reference `{exchangeId}:REFUND_TRIGGERED`, the Exchange is in `REFUND_TRIGGERED` and reads as Failed, and one Status change to Failed is published

#### Scenario: Refunded after the address is given
- **WHEN** that refund is then confirmed and its Posting recorded
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and its cooldown starts

#### Scenario: Nothing to refund once the address is given
- **WHEN** the deposit is no larger than the fee estimate read once the address is given
- **THEN** no transfer request is published, the Exchange is in `REFUND_UNAVAILABLE`, reads as Failed with refund state `NOTHING_TO_REFUND`, and the Workflow completes

#### Scenario: Waiting with no signal
- **WHEN** no Refund Address signal arrives, on Temporal's time-skipping test environment, until one hour before the holding-move timer fires
- **THEN** the Exchange is still in `REFUND_ADDRESS_MISSING`, no move is requested, and the Workflow is still running

#### Scenario: Signal received twice
- **WHEN** the Workflow receives the Refund Address signal twice
- **THEN** one refund is requested

#### Scenario: Other stops still complete
- **WHEN** the refund request ends the Exchange in `REFUND_UNAVAILABLE` or `REFUND_FAILED` before any Refund Address was asked for
- **THEN** the Workflow completes without waiting for a signal

#### Scenario: Refund after a decline sent once the address is given
- **WHEN** the Workflow of an Exchange declined in Awaiting Approval and waiting in `REFUND_ADDRESS_MISSING` receives the Refund Address signal
- **THEN** one transfer request is published with the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, the Exchange is in `UNAPPROVED_REFUND_TRIGGERED` and reads as Refund Pending, and no Status change is published

### Requirement: An operator sets the Refund Address until the refund is requested
`POST /ops/v1/exchanges/{exchangeId}/refund-address` SHALL take an operator's `Idempotency-Key` (3 to 36 visible ASCII characters), a Refund Address and a reason. It SHALL check the address with custody-service for the Asset sent and put it on file in place of any address there. In the change's transaction it SHALL record operator action `SET_REFUND_ADDRESS` against the Exchange, with the reason. It SHALL answer 200 with the Exchange as operators view it.

#### Scenario: Address set before a refund
- **WHEN** operator `ops-alice` sets a valid Refund Address with reason `Guest lost the link` on an Exchange in `AWAITING_DEPOSIT` that has another Refund Address on file
- **THEN** the answer is 200 with the new address as the Refund Address, the Stage is unchanged, no refund is requested, and one operator action `SET_REFUND_ADDRESS` by `ops-alice` with that reason is recorded against the Exchange

#### Scenario: Address not valid for the Asset sent
- **WHEN** an operator sets an address custody-service judges not valid for the Asset sent
- **THEN** the answer is 400 with error code `CSW-EXC-0016`, nothing changes and no operator action is recorded

#### Scenario: custody-service cannot answer
- **WHEN** custody-service gives no answer when the address is checked
- **THEN** the answer is 503 with error code `CSW-EXC-0020` and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** an operator sets a Refund Address for an ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`

#### Scenario: Invalid request
- **WHEN** an operator sets a Refund Address without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with an address or reason that is missing, blank, longer than its bound (128 and 255) or not well-formed Unicode, or with an address that holds whitespace
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Without an operator's key
- **WHEN** the route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the Exchange keeps its Refund Address and no refund is requested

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

### Requirement: An operator's Refund Address changes state once per key
A request posted again with the same `Idempotency-Key`, address and reason for the same Exchange, whether for its latest or an earlier one, SHALL answer 200 with the Exchange as it stands. It SHALL record nothing, publish nothing and call no other service. The same key with another address or reason SHALL be refused with 422 and error code `CSW-EXC-0018`.

#### Scenario: Replayed request
- **WHEN** an operator posts the same Refund Address twice with the same key on an Exchange waiting for one
- **THEN** both answers are 200, one refund is requested and one operator action is recorded

#### Scenario: Key reused with another address
- **WHEN** an operator posts a Refund Address with a key already used on this Exchange but another address
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

### Requirement: Business tests play an operator's Refund Address to the refund
A business test SHALL drive an Exchange with no Refund Address to Refund Pending, set the Refund Address through the Ops Console route with an operator's key, and assert that the refund is requested to that address.

#### Scenario: Refund after the operator's address
- **WHEN** a business test drives an Exchange with no Refund Address to Refund Pending and an operator sets one
- **THEN** the answer is 200 and custody-service receives a refund transfer request to that address

### Requirement: A Refund Address is screened before it is accepted
A Refund Address given by the Guest, set by an operator, or released by an operator from hold SHALL be screened by compliance-service on the send Asset before anything is recorded, after the request's own checks (action secret, replay, state, and custody-service's validation). The reference SHALL be `<exchangeId>:REFUND_ADDRESS:` followed by `G`, `O` or `R` (Guest, operator, release) and the first 16 hex characters of the SHA-256 of the request's idempotency key, a newline and the address, so that a replay repeats it and the same key retried with another address after a refusal is screened afresh. Any decision but proceed SHALL be answered 400 with `CSW-EXC-0048` and the message "The Refund Address cannot be used for an Exchange; give another address or contact support", and nothing SHALL be recorded on the Exchange or in the operator audit trail. A replayed request SHALL be answered as before without a new screening. compliance-service unavailable SHALL be retried and then answered 503 `CSW-EXC-0020`, with nothing recorded. An operator's refusal of a held address SHALL NOT be screened.

#### Scenario: Guest's address refused by screening
- **WHEN** a Guest gives a Refund Address with the action secret and compliance-service answers refuse or hold
- **THEN** the answer is 400 with `CSW-EXC-0048`, no Refund Address is recorded, and the Exchange keeps waiting for one

#### Scenario: Guest's address cleared
- **WHEN** a Guest gives a Refund Address and compliance-service answers proceed
- **THEN** the address is recorded as today, held or refunded

#### Scenario: Operator's address refused by screening
- **WHEN** an operator sets a Refund Address and compliance-service answers refuse or hold
- **THEN** the answer is 400 with `CSW-EXC-0048`, no Refund Address is recorded, and no operator action is in the audit trail

#### Scenario: Release refused by screening
- **WHEN** an operator releases a held Refund Address and compliance-service answers refuse or hold for it
- **THEN** the answer is 400 with `CSW-EXC-0048`, the address stays held, no refund is requested, and no operator action is in the audit trail

#### Scenario: Held address changed during the release
- **WHEN** the Guest gives another address while an operator's release of the held one is being screened
- **THEN** the release answers 409 with `CSW-EXC-0039`, and the new address is not released

#### Scenario: Refusal of a held address
- **WHEN** an operator refuses a held Refund Address
- **THEN** compliance-service is not called

#### Scenario: Same key retried with another address after a refusal
- **WHEN** screening refuses a Refund Address given with an idempotency key, and the same key is sent again with another address
- **THEN** the other address is screened under its own reference, and is accepted when screening answers proceed

#### Scenario: Replayed request
- **WHEN** a Guest gives the same Refund Address again with the same idempotency key
- **THEN** the answer is the first one, and compliance-service is not called

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service answers 503 on every try while a Guest gives a Refund Address
- **THEN** the answer is 503 with `CSW-EXC-0020`, and no Refund Address is recorded
