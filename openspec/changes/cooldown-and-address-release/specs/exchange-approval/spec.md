# Spec Delta

## MODIFIED Requirements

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
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and its cooldown starts

#### Scenario: Refund failed
- **WHEN** custody-service reports the refund after a decline failed
- **THEN** the Exchange is in `REFUND_FAILED`, reads as Failed with `delayed` true, and waits for an operator

#### Scenario: Nothing to refund
- **WHEN** a declined deposit is no larger than the fee estimate
- **THEN** no transfer request is published and the Exchange is in `REFUND_UNAVAILABLE`, reading as Failed with refund state `NOTHING_TO_REFUND`
