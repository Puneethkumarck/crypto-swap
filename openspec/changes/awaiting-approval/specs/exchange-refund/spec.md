## MODIFIED Requirements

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

### Requirement: The Workflow waits for the Refund Address, then refunds
In `REFUND_ADDRESS_MISSING` the Workflow SHALL wait for the Refund Address signal with no timeout, as the Guest's claim does not expire (ADR-0004); the move to the holding wallet is #34's. On the signal it SHALL request the refund again, now reading the fee estimate: the refund is sent, or the Exchange moves to `REFUND_UNAVAILABLE` or `REFUND_FAILED`, as for an Exchange with a Refund Address at creation, each publishing the Status change to Failed. A refund after a decline or a timeout in Awaiting Approval (exchange-approval) is sent in `UNAPPROVED_REFUND_TRIGGERED` instead, which stays Refund Pending and publishes no Status change; its other ways out are as above. A second signal SHALL change nothing.

#### Scenario: Refund sent once the address is given
- **WHEN** the Workflow of a BTC Exchange in `REFUND_ADDRESS_MISSING` receives the Refund Address signal and custody-service estimates the fee at 0.0001 BTC for a 0.5 BTC deposit
- **THEN** one transfer request is published for 0.4999 BTC to the address given with the reference `{exchangeId}:REFUND_TRIGGERED`, the Exchange is in `REFUND_TRIGGERED` and reads as Failed, and one Status change to Failed is published

#### Scenario: Refunded after the address is given
- **WHEN** that refund is then confirmed and its Posting recorded
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and the Workflow completes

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
