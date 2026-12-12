## ADDED Requirements

### Requirement: A fresh screening is requested before the return from the Venue
Before exchange-service requests the return from the Venue to the Refund Address on file, an Activity SHALL move the Exchange to `REFUND_SCREENING_TRIGGERED` and publish an address screening request in one transaction through the outbox, keyed by the Exchange ID, under the Exchange's next refund screening reference `{exchangeId}:REFUND_SCREENING_TRIGGERED:{n}`. No withdrawal SHALL be published until screening proceeds. This SHALL hold for a return an operator orders and for a return that waited for a Refund Address. A return with no Refund Address on file SHALL wait in `VENUE_RETURN_ADDRESS_MISSING` as before, with nothing screened.

#### Scenario: Return ordered
- **WHEN** an operator orders the return of an Exchange in `VENUE_ORDER_FAILED` with Refund Address `bc1qrefund` on file
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED`, compliance-service is sent a screening of `bc1qrefund` on the Asset sent under `{exchangeId}:REFUND_SCREENING_TRIGGERED:1`, and no withdrawal is published

#### Scenario: Address given for a waiting return
- **WHEN** an operator sets a Refund Address on an Exchange in `VENUE_RETURN_ADDRESS_MISSING`
- **THEN** that address is screened before any withdrawal is published

#### Scenario: Held address released
- **WHEN** an operator orders the return of an Exchange in `VENUE_RETURN_ADDRESS_MISSING` that holds a Guest's address
- **THEN** the held address becomes the Refund Address and is screened before any withdrawal is published

#### Scenario: Requested twice
- **WHEN** the Activity that requests the return's screening runs twice
- **THEN** one screening request is published and the Exchange holds one screening

### Requirement: A proceed requests the return in the same Activity
The Activity that applies a proceed for the current reference, while the screened address is the one on file, SHALL move the Exchange through `REFUND_SCREENING_COMPLETED` to `VENUE_RETURN_TRIGGERED` and publish the withdrawal at once, for the amount and under the reference the return uses (exchange-operator-recovery). It SHALL read no network-fee estimate.

#### Scenario: Screened and sent
- **WHEN** compliance-service answers proceed for the return's screening
- **THEN** the Exchange goes through `REFUND_SCREENING_COMPLETED` to `VENUE_RETURN_TRIGGERED`, and venue-service is sent the withdrawal to the screened address under `{exchangeId}:VENUE_RETURN_TRIGGERED`

#### Scenario: Applied twice
- **WHEN** the Activity that applies the proceed runs twice
- **THEN** one withdrawal request is published

### Requirement: A stopped return screening waits for an operator with the coins at the Venue
A hold or refuse decision for the return's screening, or its timeout, SHALL stop the Exchange in `REFUND_SCREENING_FAILED`, logged at ERROR with the Exchange ID and reference, and no withdrawal SHALL be published. A late decision for the current reference SHALL still be applied. An operator's `RETRY` SHALL screen the address on file again under the next number. An operator's new Refund Address SHALL be screened under the next number, and a proceed for it SHALL return the deposit to it. A decision for an earlier reference, or for an address no longer on file, SHALL publish nothing.

#### Scenario: Refused
- **WHEN** compliance-service answers refuse for the return's screening
- **THEN** the Exchange is in `REFUND_SCREENING_FAILED`, an ERROR line names the Exchange and the reference, no withdrawal is published, and the Workflow keeps running

#### Scenario: Timed out, then a late proceed
- **WHEN** no decision arrives within the screening timeout, and a proceed for that reference arrives later
- **THEN** the Exchange first stops in `REFUND_SCREENING_FAILED` with nothing published, and the late proceed then publishes the withdrawal

#### Scenario: Another address given
- **WHEN** screening refused the address on file and an operator sets another Refund Address
- **THEN** the new address is screened under the next number, and a proceed for it sends the withdrawal to the new address

#### Scenario: Late proceed for an earlier reference
- **WHEN** a proceed for `…:1` arrives after the screening `…:2` was requested
- **THEN** no withdrawal is published and the Workflow keeps waiting for the decision on `…:2`

### Requirement: A retry of a failed return screens before it sends
When venue-service reported the return failed and an operator orders a retry, the Exchange SHALL be screened again under the next number before the withdrawal is sent under its next attempt's reference, to the Refund Address on file. A retry after the return's timeout SHALL keep its reference and SHALL NOT be screened, since it repeats the same withdrawal.

#### Scenario: Failed return retried
- **WHEN** venue-service reported the return failed and an operator orders a retry
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED` and no withdrawal is published; once screening proceeds, venue-service is sent the withdrawal under `{exchangeId}:VENUE_RETURN_TRIGGERED:2`

#### Scenario: Timed-out return retried
- **WHEN** the return timed out and an operator orders a retry
- **THEN** venue-service is sent the same withdrawal under its reference, with no new screening

### Requirement: The return's screening replays recorded histories
The change to the Exchange Workflow SHALL keep every committed history replaying (ADR-0030), behind its own version marker. New histories SHALL be recorded: a return screened and sent, and a return stopped by a refusal.

#### Scenario: Replay
- **WHEN** the replay test runs over every committed history
- **THEN** each replays on the current Workflow code, the new ones included

### Requirement: Business tests play a screened return
A business test SHALL drive a return from the Venue screened and sent, and another a return stopped by a refusal, playing compliance-service's decisions as Kafka events.

#### Scenario: Screened and sent
- **WHEN** a business test drives a failed Venue Order, an operator's return and a proceed on the screening request
- **THEN** venue-service receives the withdrawal to the Refund Address

#### Scenario: Refused
- **WHEN** a business test plays a refusal on the return's screening
- **THEN** the Exchange reads Refund Pending with `delayed` true and venue-service receives no withdrawal
