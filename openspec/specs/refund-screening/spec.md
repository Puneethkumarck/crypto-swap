# refund-screening Specification

## Purpose

Screens the Refund Address afresh through compliance-service before the Exchange sends its refund, and stops the refund for an operator unless screening proceeds, so no refund reaches an address screening would now refuse.

## Requirements

### Requirement: A fresh screening is requested before the Exchange's refund is sent
Before exchange-service requests a refund transfer to the Refund Address on file, an Activity SHALL move the Exchange to `REFUND_SCREENING_TRIGGERED` and publish an address screening request in one transaction through the outbox, keyed by the Exchange ID. The request SHALL carry the Asset sent, the address on file and the reference `{exchangeId}:REFUND_SCREENING_TRIGGERED:{n}`, where `n` counts the Exchange's refund screenings from 1. The Exchange SHALL keep a copy of the screening (reference, number, address, state).

#### Scenario: Refund of a deposit outside the limits
- **WHEN** an Exchange with a Refund Address on file has a deposit outside the pair's limits
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED`, compliance-service is sent a screening of that address on the Asset sent under `{exchangeId}:REFUND_SCREENING_TRIGGERED:1`, and no refund transfer is requested

#### Scenario: Refund from the holding wallet
- **WHEN** a Refund Address is given for a deposit moved to the holding wallet
- **THEN** the address is screened before custody-service is sent the refund from the holding wallet

#### Scenario: Refund from custody ordered by an operator
- **WHEN** an operator orders `REFUND` in `SWEEP_FAILED` on an Exchange with a Refund Address on file
- **THEN** the address is screened before custody-service is sent the refund

#### Scenario: No Refund Address on file
- **WHEN** a refund is due and no Refund Address is on file
- **THEN** nothing is screened and the Exchange waits in `REFUND_ADDRESS_MISSING` as before

#### Scenario: Requested twice
- **WHEN** the Activity that requests the screening runs twice
- **THEN** one screening request is published and the Exchange holds one screening

### Requirement: The screening Stages read as Refund Pending
`REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED` and `REFUND_SCREENING_FAILED` SHALL map to Status `REFUND_PENDING`. The guest read SHALL answer `delayed` true in `REFUND_SCREENING_FAILED`.

#### Scenario: Waiting for the decision
- **WHEN** a Guest reads an Exchange in `REFUND_SCREENING_TRIGGERED`
- **THEN** its Status is `REFUND_PENDING` and `delayed` is false

#### Scenario: Stopped for an operator
- **WHEN** a Guest reads an Exchange in `REFUND_SCREENING_FAILED`
- **THEN** its Status is `REFUND_PENDING` and `delayed` is true

### Requirement: A proceed requests the refund transfer in the same Activity
The Workflow SHALL wait for compliance-service's decision as a signal. One Activity SHALL apply a proceed, but only for the screening's current reference and while the screened address is the one on file. It SHALL move the Exchange through `REFUND_SCREENING_COMPLETED` and request the refund transfer at once, as the refund was requested before (exchange-refund, unclaimed-funds). It SHALL read the fee estimate first, as before. A failed refund that was retried SHALL be sent again under its next attempt's reference.

#### Scenario: Screened and sent
- **WHEN** compliance-service answers proceed for the current reference
- **THEN** the Exchange goes through `REFUND_SCREENING_COMPLETED` to the refund's `_TRIGGERED` Stage, and custody-service is sent the refund transfer to the screened address

#### Scenario: Deposit no larger than the fee
- **WHEN** compliance-service answers proceed and the deposit is no larger than the fee estimate
- **THEN** the Exchange is in `REFUND_UNAVAILABLE` and nothing is sent

#### Scenario: Fee read fails for good
- **WHEN** compliance-service answers proceed and the fee estimate cannot be read within its bound
- **THEN** the Exchange stops in `REFUND_FAILED` with no refund transfer, as before

#### Scenario: Applied twice
- **WHEN** the Activity that applies a proceed runs twice
- **THEN** one refund transfer request is published

### Requirement: Any decision other than proceed stops the refund for an operator
A hold or refuse decision for the current reference SHALL move the Exchange to `REFUND_SCREENING_FAILED`, logged at ERROR with the Exchange ID and reference, and nothing SHALL be sent. The coins SHALL stay where they are, and the Workflow SHALL wait, with no timeout, for an operator.

#### Scenario: Refused
- **WHEN** compliance-service answers refuse for the current reference
- **THEN** the Exchange is in `REFUND_SCREENING_FAILED`, an ERROR line names the Exchange and the reference, no transfer request is published, and the Workflow keeps running

#### Scenario: Held
- **WHEN** compliance-service answers hold for the current reference
- **THEN** the Exchange is in `REFUND_SCREENING_FAILED` and no transfer request is published

#### Scenario: Refusal applied twice
- **WHEN** the Activity that applies a refusal runs twice
- **THEN** the Exchange enters `REFUND_SCREENING_FAILED` once

### Requirement: The screening wait has a timeout, then an operator
Past `EXCHANGE_SCREENING_TIMEOUT` with no decision for the current reference, the Exchange SHALL stop in `REFUND_SCREENING_FAILED`, logged at ERROR. The Workflow SHALL keep waiting, and a late decision for the current reference SHALL still be applied. Nothing SHALL be sent without a proceed.

#### Scenario: No decision in time
- **WHEN** no decision arrives within the screening timeout
- **THEN** the Exchange is in `REFUND_SCREENING_FAILED` with `delayed` true, and no transfer request is published

#### Scenario: Late proceed
- **WHEN** a proceed for the current reference arrives after the timeout and before any operator's order
- **THEN** the refund transfer is requested at once

#### Scenario: Late refusal
- **WHEN** a refusal for the current reference arrives after the timeout
- **THEN** the Exchange stays in `REFUND_SCREENING_FAILED` and nothing is sent

#### Scenario: Timeout applied twice
- **WHEN** the Activity that applies the timeout runs twice
- **THEN** the Exchange enters `REFUND_SCREENING_FAILED` once

### Requirement: A retry or a new address screens again under a new reference
In `REFUND_SCREENING_FAILED`, an operator's `RETRY` SHALL screen the address on file again under the next number. An operator's new Refund Address SHALL be screened under the next number in the same way. A decision SHALL apply only to the address and reference it screened. A late decision for an earlier reference, or for an address no longer on file, SHALL change nothing and send nothing.

#### Scenario: Retry after a refusal
- **WHEN** screening refused the reference `…:1` and an operator orders a retry
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED` and compliance-service is sent a screening under `{exchangeId}:REFUND_SCREENING_TRIGGERED:2`

#### Scenario: Retry after a timeout
- **WHEN** the screening `…:1` timed out and an operator orders a retry
- **THEN** compliance-service is sent a screening under `…:2`

#### Scenario: Another address given
- **WHEN** screening refused the address on file and an operator sets another Refund Address
- **THEN** the new address is screened under the next number, and a proceed for it sends the refund to the new address

#### Scenario: Late proceed for an earlier reference
- **WHEN** a proceed for `…:1` arrives after the screening `…:2` was requested
- **THEN** nothing is sent and the Workflow keeps waiting for the decision on `…:2`

### Requirement: A retry of a failed refund screens before it sends
When the refund was reported failed and an operator orders a retry, the Exchange SHALL be screened again under the next number before the refund is sent under its next attempt's reference. A retry after the refund's timeout SHALL keep its reference and SHALL NOT be screened, since it repeats the same send.

#### Scenario: Failed refund retried
- **WHEN** custody-service reported the refund failed and an operator orders a retry
- **THEN** the Exchange is in `REFUND_SCREENING_TRIGGERED` and no transfer request is published; once screening proceeds, custody-service is sent the refund for the same amount under `{exchangeId}:REFUND_TRIGGERED:2`, to the address on file, which is the one screened

#### Scenario: Timed-out refund retried
- **WHEN** the refund timed out and an operator orders a retry
- **THEN** custody-service is sent the same refund under its reference, with no new screening

### Requirement: The decision reaches the Workflow as a signal
exchange-service SHALL consume compliance-service's address screening decisions from `compliance-address-screening-results`, with bounded retries and a dead-letter topic, and signal the Exchange's Workflow. A decision for a Workflow that has ended SHALL be logged and dropped.

#### Scenario: Decision relayed
- **WHEN** compliance-service publishes a decision keyed by the Exchange ID
- **THEN** the Exchange's Workflow receives one signal with the reference and decision

#### Scenario: Malformed decision
- **WHEN** a record on the topic lacks its reference
- **THEN** it is dead-lettered and no Workflow is signalled

### Requirement: The Workflow change replays recorded histories
The change to the Exchange Workflow SHALL keep every committed history replaying (ADR-0030), behind a version marker. New histories SHALL be recorded: a refund screened and sent, and a refund stopped by a refusal and sent after an operator gave another address.

#### Scenario: Replay
- **WHEN** the replay test runs over every committed history
- **THEN** each replays on the current Workflow code, the new ones included

### Requirement: Business tests play a screened refund
A business test SHALL drive a refund screened and sent. Another SHALL drive a refund stopped by a refusal and sent after an operator gives another address, playing compliance-service's decisions as Kafka events.

#### Scenario: Screened and sent
- **WHEN** a business test drives a deposit outside the limits and plays a proceed on the screening request
- **THEN** custody-service receives the refund transfer request to the Refund Address

#### Scenario: Refused, then another address
- **WHEN** a business test plays a refusal, an operator sets another Refund Address, and the test plays a proceed on the new screening
- **THEN** no transfer is requested to the first address, and custody-service receives the refund to the second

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

### Requirement: A fresh screening is requested before a cooldown deposit's refund is sent
Before a cooldown deposit's refund to the Refund Address on file is requested, the extra deposit's Activity SHALL move the record to `REFUND_SCREENING_TRIGGERED` and publish an address screening request in one transaction through the outbox, keyed by the Exchange ID. The request SHALL carry the deposit's Asset, the address on file and `{exchangeId}:X{hash}:ADDRESS:{n}`, `n` counting the record's refund screenings from 1. The record SHALL keep a copy of the screening.

#### Scenario: Refund after screening proceeds
- **WHEN** a screened cooldown deposit's Exchange has a Refund Address on file
- **THEN** the record is in `REFUND_SCREENING_TRIGGERED`, compliance-service is sent a screening of that address under `{exchangeId}:X{hash}:ADDRESS:1`, and no transfer request is published

#### Scenario: Refund decided in a held review
- **WHEN** an operator's `REFUND` moves a held record to `REFUND_DECIDED` and a Refund Address is on file
- **THEN** the address is screened before any transfer request is published

#### Scenario: Address reaches a waiting record
- **WHEN** a Refund Address reaches a record in `REFUND_ADDRESS_MISSING`, by the Guest, an operator, or at the holding-move timer
- **THEN** the address is screened before the refund from the Deposit Address is requested

#### Scenario: Refund from the holding wallet
- **WHEN** a Refund Address reaches a record in `HOLDING_POSTING_COMPLETED`
- **THEN** the address is screened before `REFUND_FROM_HOLDING` is requested

#### Scenario: Failed claim retried
- **WHEN** custody-service reported the refund from the holding wallet `…:CLAIM:1` failed and an operator orders a retry
- **THEN** the address on file is screened under the next number before `…:CLAIM:2` is requested

#### Scenario: No Refund Address
- **WHEN** a cooldown deposit's refund is due and no Refund Address is on file
- **THEN** nothing is screened and the record waits in `REFUND_ADDRESS_MISSING` as before

#### Scenario: Requested twice
- **WHEN** the Activity that requests the screening runs twice
- **THEN** one screening request is published and the record holds one screening

### Requirement: A proceed requests the cooldown deposit's refund in the same Activity
One Activity SHALL apply a proceed for the record's current refund screening reference while the screened address is on file. It SHALL read the fee estimate for BTC and ETH and, in one transaction, move the record through `REFUND_SCREENING_COMPLETED` to the refund it was due: from the Deposit Address (`RETURN`), or from the holding wallet (`CLAIM`) once moved. A refund the fee leaves nothing of SHALL stop as it did before.

#### Scenario: Screened and refunded from the Deposit Address
- **WHEN** compliance-service answers proceed for `…:ADDRESS:1` on a record never moved, and the fee estimate is below its amount
- **THEN** the record goes through `REFUND_SCREENING_COMPLETED` to `RETURN_TRIGGERED`, and custody-service is sent the return of the amount less the fee to the screened address

#### Scenario: Screened and refunded from the holding wallet
- **WHEN** compliance-service answers proceed for a record in the holding wallet
- **THEN** the record goes through `REFUND_SCREENING_COMPLETED` to `HOLDING_REFUND_TRIGGERED`, and `REFUND_FROM_HOLDING` is sent to the screened address

#### Scenario: Fee at least the amount
- **WHEN** compliance-service answers proceed and the fee estimate is at least the amount of a record never moved
- **THEN** the record is in `REFUND_UNAVAILABLE` and nothing is sent

#### Scenario: Dropped meanwhile
- **WHEN** compliance-service answers proceed after the custody vendor reported the transfer of a record never moved dropped
- **THEN** no refund is sent and the drop Posting is requested

#### Scenario: Applied twice
- **WHEN** the Activity that applies a proceed runs twice
- **THEN** one transfer request is published

### Requirement: Any other decision stops the cooldown deposit's refund for an operator
A hold or refuse decision for the record's current refund screening reference SHALL move the record to `REFUND_SCREENING_FAILED`, logged at ERROR with the Exchange ID, the transfer ID and the reference. Nothing SHALL be sent, the coins SHALL stay where they are, and the record SHALL keep its Deposit Address if it kept it before.

#### Scenario: Refused
- **WHEN** compliance-service answers refuse for the current reference
- **THEN** the record is in `REFUND_SCREENING_FAILED`, an ERROR line names the Exchange, the transfer and the reference, and no transfer request is published

#### Scenario: Held
- **WHEN** compliance-service answers hold for the current reference
- **THEN** the record is in `REFUND_SCREENING_FAILED` and no transfer request is published

#### Scenario: Refusal applied twice
- **WHEN** the Activity that applies a refusal runs twice
- **THEN** the record enters `REFUND_SCREENING_FAILED` once

### Requirement: The cooldown deposit's screening wait has a timeout, then an operator
Past `EXCHANGE_SCREENING_TIMEOUT` with no decision, the record SHALL stay in `REFUND_SCREENING_TRIGGERED`, marked delayed with a retry offered, logged at ERROR. The Workflow SHALL keep waiting, and a late decision for the current reference SHALL still be applied. Nothing SHALL be sent without a proceed.

#### Scenario: No decision in time
- **WHEN** no decision arrives within the screening timeout
- **THEN** the record is delayed in `REFUND_SCREENING_TRIGGERED` with a retry offered, and no transfer request is published

#### Scenario: Late proceed
- **WHEN** a proceed for the current reference arrives after the timeout and before any operator's order
- **THEN** the refund is requested at once

### Requirement: A retry or another address screens the cooldown deposit's refund again
An operator's retry in `REFUND_SCREENING_FAILED`, or in a delayed `REFUND_SCREENING_TRIGGERED`, SHALL screen the address on file again under the next number. A Refund Address an operator sets while a record is in either state SHALL be screened under the next number. A decision SHALL apply only to the reference and address it screened; any other SHALL change nothing and send nothing.

#### Scenario: Retry after a refusal
- **WHEN** screening refused `…:ADDRESS:1` and an operator orders a retry
- **THEN** the record is in `REFUND_SCREENING_TRIGGERED` and compliance-service is sent a screening under `…:ADDRESS:2`

#### Scenario: Retry after a timeout
- **WHEN** `…:ADDRESS:1` timed out and an operator orders a retry
- **THEN** compliance-service is sent a screening under `…:ADDRESS:2`

#### Scenario: Another address given
- **WHEN** screening refused the address on file and an operator sets another Refund Address
- **THEN** the record's Workflow is told, the new address is screened under the next number, and a proceed for it sends the refund to the new address

#### Scenario: Late proceed for an earlier reference
- **WHEN** a proceed for `…:ADDRESS:1` arrives after `…:ADDRESS:2` was requested
- **THEN** nothing is sent and the Workflow keeps waiting for the decision on `…:ADDRESS:2`

#### Scenario: Proceed for an address no longer on file
- **WHEN** a proceed arrives for the current reference after an operator replaced the address it screened
- **THEN** nothing is sent to the earlier address

### Requirement: The extra deposit's Workflow replays and records screened refunds
The extra deposit's Workflow SHALL keep every committed history replaying (ADR-0030). New histories SHALL be recorded:
- a refund screened and sent;
- a refusal followed by an operator's address;
- a retry after a refusal;
- a claim from the holding wallet screened and sent.

#### Scenario: Replay
- **WHEN** the extra deposit's replay test runs over every committed history
- **THEN** each replays on the current Workflow code, the new ones included

### Requirement: Business tests play a cooldown deposit's screened refund
A business test SHALL drive a cooldown deposit's refund screened and sent. Another SHALL drive one stopped by a refusal, playing compliance-service's decision as a Kafka event.

#### Scenario: Screened and sent
- **WHEN** a business test drives a cooldown deposit to its refund and plays a proceed on its screening request
- **THEN** custody-service receives the return to the Refund Address, and none before the proceed

#### Scenario: Stopped by a refusal
- **WHEN** a business test plays a refusal on a cooldown deposit's screening request
- **THEN** the record is `REFUND_SCREENING_FAILED` and custody-service receives no return
