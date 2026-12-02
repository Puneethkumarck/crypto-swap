# deposit-drop Specification

## Purpose

custody-service tells the rest of the system when a deposit it has already notified is dropped by the chain or the custody vendor (a re-org, a failed transaction or a replacement), so an Exchange does not wait for confirmations that will never come (#76).

## Requirements

### Requirement: A notified deposit the vendor reports dropped is published as dropped
When a signed webhook's transfer, fetched from the vendor's API, is a receive into the Deposit Address wallet in state `removed`, `failed` or `replaced`, custody-service SHALL publish one deposit-dropped notification for each deposit of that transfer it has notified and not yet dropped, and SHALL answer the webhook 200.

#### Scenario: Re-org removes a notified deposit
- **WHEN** a deposit of 0.5 ETH into a Deposit Address an Exchange holds was notified with 3 confirmations, and a later webhook's transfer is reported `removed`
- **THEN** the webhook is answered 200 and one deposit-dropped notification is published with the Exchange's ID, the Deposit Address, the transfer ID, the transaction hash, 0.5 ETH and the time it was dropped

#### Scenario: The drop's reason is recorded
- **WHEN** a notified deposit is dropped because its transfer is reported `removed`
- **THEN** the deposit's status history records the move to dropped with the time, the system actor and the reason "The custody vendor reports the transfer removed"

#### Scenario: Failed or replaced
- **WHEN** a notified deposit's transfer is reported `failed`, or `replaced`
- **THEN** one deposit-dropped notification is published for it

#### Scenario: Transfer never notified
- **WHEN** a transfer reported `removed`, `failed` or `replaced` was never published as a deposit
- **THEN** it is answered 200 and nothing is published

#### Scenario: One transfer credited two of our addresses
- **WHEN** a transfer notified as a deposit to two Deposit Addresses is reported `removed`
- **THEN** one deposit-dropped notification is published for each address

#### Scenario: Other states are not drops
- **WHEN** a receive is reported in a state that is neither live (`unconfirmed`, `confirmed`) nor `removed`, `failed` or `replaced`, or with no state
- **THEN** nothing is published and nothing recorded changes

#### Scenario: A receive into a holding wallet
- **WHEN** a receive into a holding wallet is reported `removed`
- **THEN** nothing is published

### Requirement: A dropped deposit is published once
Processing a webhook for a dropped transfer again, or twice at the same time, SHALL publish nothing more. A dropped deposit SHALL stay dropped: a later report of its transfer as live SHALL publish nothing and SHALL be logged at ERROR for an operator.

#### Scenario: Replayed webhook
- **WHEN** the same signed webhook for a removed transfer is delivered twice
- **THEN** exactly one deposit-dropped notification is published

#### Scenario: Concurrent deliveries
- **WHEN** the same signed webhook for a removed transfer is delivered twice at the same time
- **THEN** exactly one deposit-dropped notification is published

#### Scenario: A drop waits for a live report still being recorded
- **WHEN** a delivery reporting a transfer live is recording its deposit and a delivery reporting the same transfer `removed` arrives
- **THEN** the drop takes the deposit pools' locks before it reads the transfer's deposits, so it runs after the live delivery commits and publishes one deposit-dropped notification for the deposit

#### Scenario: Reported live after the drop
- **WHEN** a dropped deposit's transfer is later reported `confirmed` with more confirmations
- **THEN** no deposit notification is published and the report is logged at ERROR

### Requirement: The dropped notification goes through the outbox under its own contract
custody-service SHALL write each deposit-dropped notification through its outbox in the same commit as the deposit's change and send it to `custody.deposit-dropped-notifications.v1` after commit, keyed by the Exchange ID the deposit was first seen with or, when there is none, by the Deposit Address (ADR-0014). The contract SHALL live in `custody-service-api`.

#### Scenario: Keyed by the Exchange ID
- **WHEN** a deposit first seen at an address an Exchange held is dropped
- **THEN** a record keyed by that Exchange ID, carrying its ID, arrives on `custody.deposit-dropped-notifications.v1`

#### Scenario: Address no Exchange holds
- **WHEN** a deposit first seen at an address no Exchange held is dropped
- **THEN** the record carries no Exchange ID and is keyed by the Deposit Address

### Requirement: Business tests play BitGo webhooks for a dropped deposit
custody-service's business tests SHALL send signed BitGo webhooks to the webhook route, with BitGo stubbed to report the transfer live and then removed, and SHALL assert on the records on the deposit-dropped topic.

#### Scenario: Removed end to end
- **WHEN** a business test delivers a webhook for an unconfirmed deposit, then the same webhook twice once BitGo reports the transfer `removed`
- **THEN** one deposit notification and one deposit-dropped notification for it are on their topics, keyed by the Exchange ID
