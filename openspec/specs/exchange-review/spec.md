# exchange-review Specification

## Purpose

An operator's review of an Exchange that deposit screening held in Verifying: the decision to release it or refund its deposit, taken in the Ops Console, recorded in compliance-service and then applied by the Exchange Workflow, and the KYC documents linked to it on the way.

## Requirements

### Requirement: An operator decides the review of a held Exchange
`POST /ops/v1/exchanges/{exchangeId}/review-decision` SHALL take an operator's decision on an Exchange in `DEPOSIT_HELD`. It needs an operator's key (ops-console-access), the `Idempotency-Key` header and a body of an `outcome` (`RELEASE` or `REFUND`) and a `reason` (not blank, at most 255 characters, well-formed Unicode). It SHALL answer 200 with the Exchange as `GET /ops/v1/exchanges/{exchangeId}` shows it. A release SHALL move the Exchange to `DEPOSIT_RELEASED`, and a refund to `DEPOSIT_REFUSED`. Both map to Verifying, so the decision publishes no Status change.

#### Scenario: Release
- **WHEN** operator `ops-alice` posts `RELEASE` with reason `Source of funds checked` and `Idempotency-Key: review-1` for an Exchange in `DEPOSIT_HELD`
- **THEN** the answer is 200 with the Exchange in Stage `DEPOSIT_RELEASED` and Status Verifying, and no Status change is published

#### Scenario: Refund
- **WHEN** an operator posts `REFUND` for an Exchange in `DEPOSIT_HELD`
- **THEN** the answer is 200 with the Exchange in Stage `DEPOSIT_REFUSED` and Status Verifying

#### Scenario: Exchange not held
- **WHEN** an operator posts a decision for an Exchange in any Stage but `DEPOSIT_HELD`, such as Confirming, or one already released
- **THEN** the answer is 409 with error code `CSW-EXC-0036`, compliance-service is not called, and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** an operator posts a decision for an Exchange ID nobody has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`, and compliance-service is not called

#### Scenario: Invalid request
- **WHEN** a decision is posted with no `Idempotency-Key`, with an outcome other than `RELEASE` or `REFUND`, or with a blank reason
- **THEN** the answer is 400 with error code `CSW-EXC-0001`, and nothing is called or changed

#### Scenario: No operator's key
- **WHEN** a decision is posted without an operator's key
- **THEN** the answer is 401, and nothing is called or changed

### Requirement: The decision is recorded in compliance-service before it is applied
exchange-service SHALL record the decision in compliance-service first (compliance-review): the outcome, the operator's name as the operator's key admitted it, and the request's `Idempotency-Key`. Only once compliance-service has answered SHALL it change the Exchange. In that one transaction it SHALL also record the operator action and schedule the Workflow's signal through the outbox. When compliance-service cannot be reached or answers with a server error, the answer SHALL be 503 with `CSW-EXC-0020`, and the Exchange SHALL be unchanged and signal nothing. When compliance-service refuses the key because it was used for another decision, the answer SHALL be 422 with `CSW-EXC-0018`, and the Exchange SHALL be unchanged.

#### Scenario: Recorded, then applied
- **WHEN** an operator releases a held Exchange
- **THEN** compliance-service received the release decision with the operator's name and the key before the Exchange left `DEPOSIT_HELD`, and the compliance record read through the Ops Console holds it

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service answers 503 to the decision
- **THEN** the answer is 503 with `CSW-EXC-0020`, the Exchange is still in `DEPOSIT_HELD`, and no signal or operator action is recorded

#### Scenario: Key used for another decision in compliance-service
- **WHEN** compliance-service answers 422 with `CSW-CMP-0008` to the decision
- **THEN** the answer is 422 with `CSW-EXC-0018`, and the Exchange is still in `DEPOSIT_HELD`

### Requirement: A review decision changes state once per key
A decision posted again for the same Exchange with the same `Idempotency-Key`, outcome and reason SHALL answer 200 with the Exchange as it is. It SHALL not call compliance-service again, change the Exchange, schedule another signal or record another operator action. The same key with the other outcome or another reason SHALL answer 422 with `CSW-EXC-0018` and change nothing. A decision that compliance-service recorded but exchange-service did not apply, because the request failed between the two, SHALL be applied once when it is posted again with the same key.

#### Scenario: Retried release
- **WHEN** the same release is posted twice for an Exchange with the same key
- **THEN** both answers are 200 with Stage `DEPOSIT_RELEASED`, compliance-service was called once, the Workflow is signalled once, and one `RELEASE_FROM_REVIEW` action is recorded

#### Scenario: Same key, other outcome
- **WHEN** a release was applied under a key and a refund is posted for the Exchange under the same key
- **THEN** the answer is 422 with `CSW-EXC-0018`, and the Exchange stays `DEPOSIT_RELEASED`

#### Scenario: Same key, another reason
- **WHEN** a release was applied under a key and a release with another reason is posted for the Exchange under the same key
- **THEN** the answer is 422 with `CSW-EXC-0018`, and the Exchange and its trail are unchanged

#### Scenario: Recorded in compliance-service, not yet applied
- **WHEN** compliance-service recorded a release under a key, the Exchange is still in `DEPOSIT_HELD`, and the release is posted again with that key
- **THEN** compliance-service answers the decision on record, and the Exchange moves to `DEPOSIT_RELEASED` once

### Requirement: The Workflow waits for the review, then goes on or refunds
When screening holds the deposit, the Exchange Workflow SHALL wait, with no timeout, for the signal that a review was decided. It SHALL then read the outcome from the Exchange record.
- After a release, it SHALL go on as after a clear screening: the amount received is checked against the pair's limits, then the Exchange is swept, waits in Awaiting Approval, or has its deposit refunded for being outside the limits.
- After a refund, it SHALL refund the deposit with the reason `REVIEW_REFUSED`. With a Refund Address on file, the refund is sent to it and the Exchange reads Failed while it is sent. With none, the Exchange waits in Refund Pending for one (exchange-refund). A deposit no larger than the network fee is not refunded.

A signal that arrives before the Workflow waits SHALL be applied when it does, and a second signal SHALL change nothing.

#### Scenario: Released and swept
- **WHEN** the Workflow of a held Exchange is signalled after a release, and the amount received is within the limits and the Estimate has not drifted
- **THEN** the Exchange moves from `DEPOSIT_RELEASED` to `SWEEP_TRIGGERED`, a sweep request is published, and the Exchange reads Exchanging

#### Scenario: Released into Awaiting Approval
- **WHEN** a released Exchange's fresh Estimate has drifted past the threshold
- **THEN** the Exchange moves from `DEPOSIT_RELEASED` to `AWAITING_APPROVAL`

#### Scenario: Released outside the limits
- **WHEN** a released Exchange's amount received is outside the pair's limits
- **THEN** its deposit is refunded with the reason `AMOUNT_OUTSIDE_LIMITS`, as for a clear screening

#### Scenario: Refunded to the address on file
- **WHEN** the Workflow is signalled after a refund decision and a Refund Address is on file
- **THEN** a refund transfer request is published to that address with the reference `{exchangeId}:REFUND_TRIGGERED`, and the guest read answers Status `FAILED`, `failedReason` `REVIEW_REFUSED` and refund state `REFUNDING`

#### Scenario: Refund with no Refund Address
- **WHEN** the Workflow is signalled after a refund decision and no Refund Address is on file
- **THEN** no transfer is requested, the Exchange is in `REFUND_ADDRESS_MISSING`, reads Refund Pending with `failedReason` `REVIEW_REFUSED` and refund state `NO_REFUND_ADDRESS`, and a Guest with an email is sent the Refund-Address-needed email saying the deposit is returned after a review

#### Scenario: Nothing to refund
- **WHEN** a refund is decided for a deposit no larger than the network fee for returning it
- **THEN** the Exchange moves to `REFUND_UNAVAILABLE` and no transfer is requested

#### Scenario: Waits for the operator
- **WHEN** a held Exchange gets no decision, on Temporal's time-skipping test environment, for days
- **THEN** its Workflow is still running and the Exchange is still in `DEPOSIT_HELD`

#### Scenario: Signal before the wait
- **WHEN** the review signal arrives before the Workflow has applied the hold
- **THEN** the Workflow goes on with the decided outcome once it reaches the wait

#### Scenario: Signal twice
- **WHEN** the Workflow receives the review signal twice
- **THEN** it reads the outcome and goes on once

### Requirement: A released or refused Exchange enters the next step once
The steps that follow a review SHALL change state once when run twice, as every Activity's handler does (ADR-0011). An amount check, sweep request, Awaiting Approval, refund request or refund stop that cannot be requested from `DEPOSIT_RELEASED` or `DEPOSIT_REFUSED` SHALL stop the Exchange for an operator, as it does after a clear screening.

#### Scenario: Sweep request run twice after a release
- **WHEN** the sweep request runs twice for a released Exchange
- **THEN** one sweep request is published and the Stage history holds one `SWEEP_TRIGGERED`

#### Scenario: Sweep cannot be requested after a release
- **WHEN** the sweep cannot be requested for a released Exchange
- **THEN** the Exchange moves to `SWEEP_FAILED` and the guest read answers `delayed` true

#### Scenario: Refund cannot be requested after a refund decision
- **WHEN** the refund cannot be requested for an Exchange in `DEPOSIT_REFUSED`
- **THEN** the Exchange moves to `REFUND_FAILED` with the reason `REVIEW_REFUSED`, and the guest read answers `delayed` true

### Requirement: The review Stages read as Verifying
`DEPOSIT_RELEASED` and `DEPOSIT_REFUSED` SHALL map to Status Verifying. While in either, the guest read SHALL answer `verifyingReason` `DEPOSIT_SCREENING` and `delayed` false. A held Exchange SHALL accept a Refund Address from an operator (exchange-refund) in `DEPOSIT_HELD`, `DEPOSIT_RELEASED` and `DEPOSIT_REFUSED`, and the refund after a refund decision SHALL go to that address.

#### Scenario: Read between the decision and the next step
- **WHEN** the guest read is made for an Exchange in `DEPOSIT_RELEASED`
- **THEN** it answers Status `VERIFYING`, `verifyingReason` `DEPOSIT_SCREENING` and `delayed` false

#### Scenario: Operator's Refund Address before a refund decision
- **WHEN** an operator sets a Refund Address on a held Exchange and then decides to refund it
- **THEN** the refund transfer is requested to that address

### Requirement: The guest read names a refund after a review
Once a refund is due after a refund decision, the guest read SHALL answer `failedReason` `REVIEW_REFUSED`, beside the refund's state as for any refund. It SHALL name no screening vendor, result or operator.

#### Scenario: Refunded after a review
- **WHEN** the refund decided by a review is confirmed
- **THEN** the guest read answers Status `REFUNDED`, `failedReason` `REVIEW_REFUSED` and refund state `REFUNDED` with its hash

### Requirement: An operator links a KYC document to an Exchange
`POST /ops/v1/exchanges/{exchangeId}/kyc-documents` SHALL link a KYC document reference to an Exchange. It needs an operator's key, the `Idempotency-Key` header and a body of a `documentReference` and a `reason`:
- `documentReference`: not blank, at most 256 characters, not starting or ending with a space, well-formed Unicode.
- `reason`: as for a review decision.

It SHALL call compliance-service alone, with the reference, the operator's name and the key, and SHALL answer 200 with the link as compliance-service recorded it: the Exchange ID, the document reference, the operator and the time. It SHALL change nothing on the Exchange, and any Status allows it. The same key, reference and reason posted again SHALL answer 200 with the same link and record no second operator action; the same key and reference with another reason SHALL answer 422 with `CSW-EXC-0018` and record nothing. compliance-service's refusal of the key for another reference SHALL answer 422 with `CSW-EXC-0018`, and its unavailability 503 with `CSW-EXC-0020`, recording no operator action. An unknown Exchange ID SHALL answer 404 with `CSW-EXC-0019`.

#### Scenario: Document linked
- **WHEN** operator `ops-alice` links `support-mail/2026-12-01/passport.pdf` to a Verifying Exchange with reason `Passport received by email` and `Idempotency-Key: kyc-1`
- **THEN** the answer is 200 with that reference, `ops-alice` and the time, the compliance record read through the Ops Console holds the link, and the Exchange's Stage and version are unchanged

#### Scenario: Retried link
- **WHEN** the same link is posted twice with the same key
- **THEN** both answers are 200 with the same link and time, and one `LINK_KYC_DOCUMENT` action is recorded

#### Scenario: Key reused for another document
- **WHEN** compliance-service answers 422 with `CSW-CMP-0008`
- **THEN** the answer is 422 with `CSW-EXC-0018`, and no operator action is recorded

#### Scenario: Link sent again with another reason
- **WHEN** a link was recorded under a key and the same reference is posted under that key with another reason
- **THEN** the answer is 422 with `CSW-EXC-0018`, and the trail holds the first reason only

#### Scenario: Invalid reference
- **WHEN** a link is posted with a blank reference, one of 257 characters, or one starting with a space
- **THEN** the answer is 400 with `CSW-EXC-0001`, and compliance-service is not called

### Requirement: Business tests play the review end to end
The business tests SHALL hold an Exchange by publishing a hold screening result, take the decision through the ops route with compliance-service stubbed, and assert on what the public API answers and the records published.

#### Scenario: Held, released, swept
- **WHEN** a business test holds an Exchange and an operator releases it
- **THEN** compliance-service received the release decision, a sweep request for the Exchange is published, and the public API answers Exchanging

#### Scenario: Held, refunded
- **WHEN** a business test holds an Exchange created with a Refund Address and an operator refunds it
- **THEN** a refund transfer request to the Refund Address is published, and the public API answers Failed with `failedReason` `REVIEW_REFUSED`
