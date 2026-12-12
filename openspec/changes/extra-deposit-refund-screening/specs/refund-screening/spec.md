## ADDED Requirements

### Requirement: A fresh screening is requested before a cooldown deposit's refund is sent
Before a cooldown deposit's refund to the Refund Address on file is requested, the extra deposit's Activity SHALL move the record to `REFUND_SCREENING_TRIGGERED` and publish an address screening request in one transaction through the outbox, keyed by the Exchange ID. The request SHALL carry the deposit's Asset, the address on file and `{exchangeId}:X{hash}:REFUND_SCREENING:{n}`, `n` counting the record's refund screenings from 1. The record SHALL keep a copy of the screening.

#### Scenario: Refund after screening proceeds
- **WHEN** a screened cooldown deposit's Exchange has a Refund Address on file
- **THEN** the record is in `REFUND_SCREENING_TRIGGERED`, compliance-service is sent a screening of that address under `{exchangeId}:X{hash}:REFUND_SCREENING:1`, and no transfer request is published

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
- **WHEN** compliance-service answers proceed for `…:REFUND_SCREENING:1` on a record never moved, and the fee estimate is below its amount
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
- **WHEN** screening refused `…:REFUND_SCREENING:1` and an operator orders a retry
- **THEN** the record is in `REFUND_SCREENING_TRIGGERED` and compliance-service is sent a screening under `…:REFUND_SCREENING:2`

#### Scenario: Retry after a timeout
- **WHEN** `…:REFUND_SCREENING:1` timed out and an operator orders a retry
- **THEN** compliance-service is sent a screening under `…:REFUND_SCREENING:2`

#### Scenario: Another address given
- **WHEN** screening refused the address on file and an operator sets another Refund Address
- **THEN** the record's Workflow is told, the new address is screened under the next number, and a proceed for it sends the refund to the new address

#### Scenario: Late proceed for an earlier reference
- **WHEN** a proceed for `…:REFUND_SCREENING:1` arrives after `…:REFUND_SCREENING:2` was requested
- **THEN** nothing is sent and the Workflow keeps waiting for the decision on `…:REFUND_SCREENING:2`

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
