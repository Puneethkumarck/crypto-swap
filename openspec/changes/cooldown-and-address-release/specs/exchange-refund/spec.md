# Spec Delta

## MODIFIED Requirements

### Requirement: The refund Posting's result completes the Exchange or alerts an operator
ledger-service's result for the refund Posting SHALL reach the Workflow through the Posting result consumer, matched by its reference, and SHALL be waited for with `EXCHANGE_POSTING_TIMEOUT`. `POSTED` SHALL move the Exchange to `REFUND_POSTING_COMPLETED`. `REFUSED`, or no result in time, SHALL move it to `REFUND_POSTING_FAILED` and log at ERROR that an operator must record it; the Guest has the coins, so it SHALL stay Refunded with `delayed` false. A later `POSTED` SHALL still complete the step. Once the result is applied, the Deposit Address cooldown SHALL start (deposit-address-cooldown).

#### Scenario: Recorded
- **WHEN** the Workflow of an Exchange in `REFUND_POSTING_TRIGGERED` receives `POSTED` for its refund Posting reference
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and its cooldown starts

#### Scenario: Refused
- **WHEN** the Workflow receives `REFUSED` for its refund Posting reference
- **THEN** the Exchange is in `REFUND_POSTING_FAILED`, reads as Refunded with `delayed` false, and its cooldown starts

#### Scenario: No result in time
- **WHEN** no result for the refund Posting arrives within the Posting timeout
- **THEN** the Exchange is in `REFUND_POSTING_FAILED`, reads as Refunded, and a later `POSTED` moves it to `REFUND_POSTING_COMPLETED`

### Requirement: The Workflow waits for the Refund Address, then refunds
In `REFUND_ADDRESS_MISSING` the Workflow SHALL wait for the Refund Address signal with no timeout, as the Guest's claim does not expire (ADR-0004); the move to the holding wallet is #34's. On the signal it SHALL request the refund again, now reading the fee estimate: the refund is sent, or the Exchange moves to `REFUND_UNAVAILABLE` or `REFUND_FAILED`, as for an Exchange with a Refund Address at creation, each publishing the Status change to Failed. A refund after a decline or a timeout in Awaiting Approval (exchange-approval) is sent in `UNAPPROVED_REFUND_TRIGGERED` instead, which stays Refund Pending and publishes no Status change; its other ways out are as above. A second signal SHALL change nothing.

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
- **WHEN** no Refund Address signal arrives, on Temporal's time-skipping test environment after 30 days
- **THEN** the Exchange is still in `REFUND_ADDRESS_MISSING` and the Workflow is still running

#### Scenario: Signal received twice
- **WHEN** the Workflow receives the Refund Address signal twice
- **THEN** one refund is requested

#### Scenario: Other stops still complete
- **WHEN** the refund request ends the Exchange in `REFUND_UNAVAILABLE` or `REFUND_FAILED` before any Refund Address was asked for
- **THEN** the Workflow completes without waiting for a signal

#### Scenario: Refund after a decline sent once the address is given
- **WHEN** the Workflow of an Exchange declined in Awaiting Approval and waiting in `REFUND_ADDRESS_MISSING` receives the Refund Address signal
- **THEN** one transfer request is published with the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, the Exchange is in `UNAPPROVED_REFUND_TRIGGERED` and reads as Refund Pending, and no Status change is published
