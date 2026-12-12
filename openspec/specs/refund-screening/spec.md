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
