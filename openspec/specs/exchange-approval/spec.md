# exchange-approval Specification

## Purpose

How exchange-service keeps a Guest from being converted at a rate much worse than the one they saw (ADR-0003): before the sweep a fresh Estimate on the amount received is compared with the original, and one worse than the configured threshold waits in Awaiting Approval for the Guest's answer, with a refund when they decline or do not answer in time.

## Requirements

### Requirement: A fresh Estimate is compared with the original before the sweep
When the amount received is within the pair's limits (exchange-refund), the same terms read SHALL give a fresh Estimate of the receive amount for the amount received, as the Estimate API computes it. The expected receive amount SHALL be the original Estimate's receive amount times the amount received divided by the original amount to send. A fresh receive amount below the expected one less the threshold SHALL count as drifted; at the threshold or better the sweep SHALL be requested.

#### Scenario: Within the threshold
- **WHEN** an Exchange created to send 1 BTC for an Estimate of 60000 USDT receives 1 BTC, screening lets it proceed, and the fresh Estimate for 1 BTC is 59000 USDT with a threshold of 0.02
- **THEN** the sweep is requested and the Exchange does not enter Awaiting Approval

#### Scenario: Exactly at the threshold
- **WHEN** the fresh Estimate is exactly 2% below the expected receive amount, with a threshold of 0.02
- **THEN** the sweep is requested

#### Scenario: Better than the original
- **WHEN** the fresh Estimate is above the original Estimate
- **THEN** the sweep is requested

#### Scenario: Beyond the threshold
- **WHEN** an Exchange created to send 1 BTC for an Estimate of 60000 USDT receives 1 BTC and the fresh Estimate is 58700 USDT, with a threshold of 0.02
- **THEN** no sweep is requested and the Exchange is in `AWAITING_APPROVAL`

#### Scenario: Amount received differs from the amount entered
- **WHEN** an Exchange created to send 1 BTC for an Estimate of 60000 USDT receives 0.9 BTC and the fresh Estimate for 0.9 BTC is 52800 USDT, with a threshold of 0.02
- **THEN** the expected receive amount is 54000 USDT, the fresh one is more than 2% below it, and the Exchange is in `AWAITING_APPROVAL`

#### Scenario: One terms read for both checks
- **WHEN** the amount received is checked against the limits and the original Estimate
- **THEN** venue-service is asked for the pair's quote once

### Requirement: A drifted Exchange waits in Awaiting Approval
On a drift, an Activity SHALL, in one transaction through the outbox, move the Exchange to `AWAITING_APPROVAL`, which reads as Awaiting Approval, store the fresh Estimate and the deadline for the Guest's answer (now plus the answer timeout, from the injected clock), and publish the Status change to Awaiting Approval. Run again, it SHALL change nothing and ask venue-service nothing.

#### Scenario: Awaiting Approval entered
- **WHEN** a screened Exchange's fresh Estimate is beyond the threshold
- **THEN** the Exchange is in `AWAITING_APPROVAL` with the fresh Estimate and a deadline 24 hours from now, one Status change to Awaiting Approval is published, and no transfer request is published

#### Scenario: Activity run twice
- **WHEN** the Activity that checks the amount runs again for an Exchange in `AWAITING_APPROVAL`
- **THEN** it answers drifted, venue-service is not asked, and the Exchange and the outbox are as after its first run

### Requirement: A late deposit is checked against the original Estimate
A deposit that returned an Expired Exchange to Confirming SHALL go through the same checks before the sweep, comparing its fresh Estimate with the Estimate made at creation.

#### Scenario: Late deposit drifted
- **WHEN** an Expired Exchange receives a late deposit whose fresh Estimate is more than the threshold below the one made at creation
- **THEN** the Exchange is in `AWAITING_APPROVAL` and no sweep is requested

#### Scenario: Late deposit within the threshold
- **WHEN** an Expired Exchange receives a late deposit whose fresh Estimate is within the threshold
- **THEN** the sweep is requested

### Requirement: The threshold and the answer timeout are configuration
The drift threshold (`application.exchange.approval-threshold`, a fraction above 0 and below 1, 0.02 by default) and the answer timeout (`application.exchange.approval-timeout`, a positive duration, 24 hours by default) SHALL be configuration. exchange-service SHALL refuse to start without them or with values outside those bounds.

#### Scenario: Defaults
- **WHEN** exchange-service starts with its shipped configuration
- **THEN** the threshold is 0.02 and the answer timeout is 24 hours

#### Scenario: Threshold out of bounds
- **WHEN** the threshold is 0, negative, 1 or more, or absent
- **THEN** exchange-service does not start and says which property is wrong

#### Scenario: Timeout not positive
- **WHEN** the answer timeout is zero, negative or absent
- **THEN** exchange-service does not start and says which property is wrong

### Requirement: The Guest answers with the action secret
exchange-service SHALL answer `POST /v1/guest/exchanges/{exchangeId}/approval`, a public route, with a body of the answer (`APPROVE` or `DECLINE`) and the action secret, and a required `Idempotency-Key` header, a random UUID. It SHALL check the secret, then whether this key already gave an answer, then that an answer is wanted. It SHALL then save the answer with its key and answer 200 with the Exchange as the guest read does.

#### Scenario: Approved
- **WHEN** a Guest posts `APPROVE` with the Exchange's action secret for an Exchange in Awaiting Approval
- **THEN** the answer is 200 with Status `AWAITING_APPROVAL` and `approval` answer `APPROVED`, and the Exchange holds the answer

#### Scenario: Declined
- **WHEN** a Guest posts `DECLINE` with the Exchange's action secret for an Exchange in Awaiting Approval
- **THEN** the answer is 200 with `approval` answer `DECLINED`, and the Exchange holds the answer

#### Scenario: Retry with the same key
- **WHEN** the Guest's first answer was saved but its response was lost, and the Guest sends the same answer with the same `Idempotency-Key`
- **THEN** the answer is 200 with the Exchange as it is, nothing more is published, and the Workflow receives one answer

#### Scenario: Same key, another answer
- **WHEN** a request carries the `Idempotency-Key` of the answer on file with the other answer
- **THEN** the answer is 422 with `CSW-EXC-0018` and the Exchange is unchanged

#### Scenario: No key
- **WHEN** the request carries no `Idempotency-Key`, or one that is not a random UUID
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

#### Scenario: No answer wanted
- **WHEN** the action secret is right and the Exchange is not in `AWAITING_APPROVAL`, or an answer is already on file given with another key, or the answer's deadline passed
- **THEN** the answer is 409 with `CSW-EXC-0032` and the Exchange is unchanged

#### Scenario: Unknown Exchange
- **WHEN** the Exchange ID names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Malformed body
- **WHEN** the answer is missing or neither `APPROVE` nor `DECLINE`
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

### Requirement: An answer is refused without the Exchange's action secret
A request with no action secret SHALL answer 400 with `CSW-EXC-0001`, and one whose secret neither hashes to the Exchange's action secret nor to one of its action tokens (action-tokens) SHALL answer 403 with `CSW-EXC-0030`, whatever its Stage, the hashes compared in constant time. A refused request SHALL change nothing and publish nothing. No answer and no log line SHALL carry the secret, a token or their hashes.

#### Scenario: Wrong action secret
- **WHEN** a request for an Exchange in Awaiting Approval carries an action secret that is not the Exchange's
- **THEN** the answer is 403 with `CSW-EXC-0030`, the Exchange is unchanged and nothing is published

#### Scenario: No action secret
- **WHEN** the request carries no action secret
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

#### Scenario: Wrong secret on an Exchange that wants no answer
- **WHEN** a request with a wrong action secret names an Exchange in Exchanging
- **THEN** the answer is 403 with `CSW-EXC-0030`, not 409

#### Scenario: Wrong secret end to end
- **WHEN** a business test answers an Exchange in Awaiting Approval with an action secret that is not the Exchange's
- **THEN** the answer is 403, the public API still answers Awaiting Approval with no answer, and no transfer request is published

#### Scenario: An action token of the Exchange
- **WHEN** a request for an Exchange in Awaiting Approval carries one of the Exchange's action tokens in place of the secret
- **THEN** the answer is recorded as with the secret

### Requirement: An answer reaches the Workflow as a signal through the outbox
The answer SHALL be saved in one transaction with an outbox entry keyed by the Exchange ID. After it commits, the outbox relay SHALL signal the Exchange's Workflow that an answer was given, retrying until delivered. Of two answers that race, one SHALL be saved and the other refused with 409. A signal to a closed Workflow SHALL be dropped and logged at ERROR for an operator.

#### Scenario: Signal relayed
- **WHEN** an answer is saved
- **THEN** the Exchange's Workflow receives one answer signal

#### Scenario: Workflow already closed
- **WHEN** the answer signal is relayed for an Exchange whose Workflow has closed
- **THEN** the signal is dropped and an ERROR line names the Exchange ID and says an operator must act on the answer

### Requirement: Approve continues to the sweep
In `AWAITING_APPROVAL` the Workflow SHALL wait for the answer signal until the deadline. On an approval it SHALL request the sweep of the amount received as from a screened Exchange (exchange-sweep): the funding-address read and its bound, the Status change to Exchanging, and everything after. No second drift check SHALL be made.

#### Scenario: Approved and swept
- **WHEN** the Workflow of an Exchange in `AWAITING_APPROVAL` receives the answer signal and the Exchange holds `APPROVED`
- **THEN** the sweep is requested, the Exchange is in `SWEEP_TRIGGERED`, reads as Exchanging, and one Status change to Exchanging is published

#### Scenario: Approved, funding address unreadable
- **WHEN** an approved Exchange's funding-address read fails for good
- **THEN** the Exchange stops for an operator in `SWEEP_FAILED`, as from a screened Exchange

### Requirement: Decline or no answer refunds the deposit
On a decline the Workflow SHALL refund the deposit with the reason `ESTIMATE_DECLINED`. When the deadline passes with no answer, an Activity SHALL record that the time ran out, unless an answer was saved first, which it SHALL follow, and the deposit SHALL be refunded with the reason `APPROVAL_TIMED_OUT`. The deadline SHALL be a durable Workflow timer.

#### Scenario: Declined and refunded
- **WHEN** the Workflow of a BTC Exchange in `AWAITING_APPROVAL` with a Refund Address receives the answer signal, the Exchange holds `DECLINED`, and custody-service estimates the fee at 0.0001 BTC for a 0.5 BTC deposit
- **THEN** one transfer request is published for 0.4999 BTC to the Refund Address with the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, and the Exchange is in `UNAPPROVED_REFUND_TRIGGERED` with `failedReason` `ESTIMATE_DECLINED`

#### Scenario: No answer in time
- **WHEN** no answer signal arrives, on Temporal's time-skipping test environment 24 hours after Awaiting Approval was entered
- **THEN** the deposit is refunded with the reason `APPROVAL_TIMED_OUT` and the answer can no longer be given

#### Scenario: Answer saved as the timer fires
- **WHEN** the deadline passes and the Exchange already holds `APPROVED` whose signal the Workflow has not yet received
- **THEN** the sweep is requested and no refund is requested

#### Scenario: No answer before the deadline
- **WHEN** no answer signal arrives, on Temporal's time-skipping test environment, an hour before the deadline
- **THEN** the Exchange is still in `AWAITING_APPROVAL` and nothing is requested

#### Scenario: Timeout Activity run twice
- **WHEN** the Activity that records the time ran out runs again
- **THEN** it answers the same as its first run and the Exchange is unchanged

### Requirement: A refund after Awaiting Approval reads Refund Pending while in flight
A refund after a decline or timeout SHALL move the Exchange to `UNAPPROVED_REFUND_TRIGGERED`, which reads as Refund Pending, with the refund transfer and request as for any refund (exchange-refund). With no Refund Address on file it SHALL wait in `REFUND_ADDRESS_MISSING` and, once given, go to `UNAPPROVED_REFUND_TRIGGERED`. Confirmation, failure, timeout, nothing to refund and the Posting SHALL be as for any refund.

#### Scenario: Refund in flight
- **WHEN** a Guest reads an Exchange whose declined deposit's refund of 0.4999 BTC is requested
- **THEN** the answer is Status `REFUND_PENDING`, `failedReason` `ESTIMATE_DECLINED`, `refund` state `REFUNDING` with amount 0.4999 BTC, and `delayed` false

#### Scenario: Declined with no Refund Address
- **WHEN** an Exchange created without a Refund Address is declined
- **THEN** no transfer request is published, the Exchange is in `REFUND_ADDRESS_MISSING`, reads as Refund Pending with refund state `NO_REFUND_ADDRESS` and `failedReason` `ESTIMATE_DECLINED`, and the Workflow waits for the Refund Address

#### Scenario: Refund Address given after a decline
- **WHEN** that Guest then gives a Refund Address
- **THEN** the refund is requested with the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED` and the Exchange is in `UNAPPROVED_REFUND_TRIGGERED`, reading as Refund Pending

#### Scenario: Refund confirmed
- **WHEN** the refund after a decline is confirmed and its Posting recorded
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and the Workflow completes

#### Scenario: Refund failed
- **WHEN** custody-service reports the refund after a decline failed
- **THEN** the Exchange is in `REFUND_FAILED`, reads as Failed with `delayed` true, and waits for an operator

#### Scenario: Nothing to refund
- **WHEN** a declined deposit is no larger than the fee estimate
- **THEN** no transfer request is published and the Exchange is in `REFUND_UNAVAILABLE`, reading as Failed with refund state `NOTHING_TO_REFUND`

### Requirement: Business tests play Awaiting Approval as events
Business tests SHALL run against the Temporal dev server with the other services stubbed and their results played as Kafka events: a drifted Exchange approved through the public route going on to the sweep, and one declined through the route going on to its refund. The timeout is proved on Temporal's time-skipping test environment.

#### Scenario: Approve end to end
- **WHEN** a business test drifts the quote of a screened Exchange and approves it through `exchange-service-client`
- **THEN** the public API answers Awaiting Approval, then Exchanging, and the sweep's transfer request is published

#### Scenario: Decline end to end
- **WHEN** a business test declines a drifted Exchange through `exchange-service-client`
- **THEN** the public API answers Refund Pending with `failedReason` `ESTIMATE_DECLINED`, and a refund transfer request is published
