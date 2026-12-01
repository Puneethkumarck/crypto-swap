# address-validation Specification

## Purpose

Tells exchange-service whether an address the Guest gave can receive an Asset on its network, and why not when it cannot, so coins are never sent somewhere unusable.

## Requirements

### Requirement: Validate an address for an Asset
custody-service SHALL answer, on an internal route, whether an address is valid for an Asset. A valid answer SHALL carry no reason; a refused answer SHALL carry a reason code and a message a Guest can act on.

#### Scenario: Valid address
- **WHEN** an address in Ethereum's format is checked for USDC on ERC-20 and the custody vendor accepts it
- **THEN** the answer is valid, with no reason

#### Scenario: Wrong format for the network
- **WHEN** a Bitcoin address is checked for ETH
- **THEN** the answer is refused with reason `WRONG_FORMAT` and a message naming the network and the format it expects, and the custody vendor is not asked

#### Scenario: Refused by the custody vendor
- **WHEN** an address in Bitcoin's format whose checksum is wrong is checked for BTC and the custody vendor rejects it
- **THEN** the answer is refused with reason `NOT_VALID_ON_NETWORK` and a message saying the address is not a valid address on that network

### Requirement: Format checks come before the vendor
custody-service SHALL check an address's format for the Asset's network itself, and any checksum the custody vendor does not check (EIP-55 on Ethereum), and ask the custody vendor, through the Wallet interface, only about addresses that pass.

#### Scenario: Format accepted
- **WHEN** a lower-case bech32 Bitcoin address is checked for BTC
- **THEN** the custody vendor is asked to verify it for BTC

#### Scenario: Broken Ethereum checksum
- **WHEN** a mixed-case Ethereum address whose EIP-55 checksum fails (one letter's case flipped, or one hex character replaced) is checked for ETH, USDT on ERC-20 or USDC on ERC-20
- **THEN** the answer is refused with reason `NOT_VALID_ON_NETWORK`, and the custody vendor is not asked, since BitGo checks an Ethereum address's shape only

#### Scenario: Ethereum address in one case
- **WHEN** an Ethereum address written all in lower or all in upper case, which carries no checksum, is checked for ETH
- **THEN** its format is accepted and the custody vendor is asked to verify it

#### Scenario: Upper-case bech32
- **WHEN** a bech32 Bitcoin address written all in upper case, as BIP-173 allows, is checked for BTC
- **THEN** its format is accepted and the custody vendor is asked to verify it

### Requirement: Malformed requests are refused
A validation request with an unsupported Asset or a blank address SHALL be refused with 400, error code `CSW-CUS-0001`, and the field at fault.

#### Scenario: Blank address
- **WHEN** a validation request has an empty address
- **THEN** it is refused with 400, error code `CSW-CUS-0001`, and a message for the `address` field

#### Scenario: Unsupported Asset
- **WHEN** a validation request names an Asset custody-service does not support
- **THEN** it is refused with 400, error code `CSW-CUS-0001`, and a message for the `asset` field
