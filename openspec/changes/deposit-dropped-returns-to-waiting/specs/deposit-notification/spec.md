# Spec Delta

## MODIFIED Requirements

### Requirement: A deposit is published when first seen and as it gains confirmations
For each address of our wallet that a fetched incoming transfer credits, custody-service SHALL publish a deposit notification the first time that transfer and address are seen, and again each time the vendor reports more confirmations than the last notification carried, until the deposit is dropped (deposit-drop): a dropped deposit is never published again.

#### Scenario: First sight of a deposit
- **WHEN** the vendor first reports an unconfirmed transfer of 0.5 ETH into a Deposit Address
- **THEN** one deposit notification is published with 0 confirmations and amount 0.5 in ETH

#### Scenario: Confirmations rise
- **WHEN** a later webhook's transfer, fetched from the vendor, has 3 confirmations where the last notification carried 0
- **THEN** a second deposit notification is published with 3 confirmations

#### Scenario: Confirmations do not rise
- **WHEN** a later webhook's transfer has the same or fewer confirmations than the last notification carried
- **THEN** nothing is published

#### Scenario: One address paid twice in one transfer
- **WHEN** one vendor transfer lists two credits to the same Deposit Address
- **THEN** one deposit notification is published with their sum

#### Scenario: One transfer credits two of our addresses
- **WHEN** one vendor transfer credits two Deposit Addresses of our wallet
- **THEN** one deposit notification is published for each address, each with its own amount
