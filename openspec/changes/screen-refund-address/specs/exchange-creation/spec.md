## MODIFIED Requirements

### Requirement: Creation checks the request before it takes a Deposit Address
Before it asks custody-service for a Deposit Address, creation SHALL make a fresh Estimate within the pair's minimum and maximum. It SHALL then have custody-service validate the Recipient Address for the receive Asset and any Refund Address for the send Asset. Finally, it SHALL have compliance-service screen any Refund Address on the send Asset, under the reference `<exchangeId>:REFUND_ADDRESS:CREATION`, and the Recipient Address on the receive Asset, under the reference `<exchangeId>:RECIPIENT_ADDRESS`, so that a replayed creation repeats both references. A refusal at any of these steps SHALL fail creation with its own error code. No Deposit Address SHALL be asked for, and no Exchange SHALL be left behind.

#### Scenario: Invalid Recipient Address
- **WHEN** custody-service judges the Recipient Address not valid for the receive Asset
- **THEN** the answer is 400 with `CSW-EXC-0015` and a message that names the Asset and says whether the format or the network check failed. No screening is made, no Deposit Address is asked for and no Exchange exists

#### Scenario: Invalid Refund Address
- **WHEN** custody-service judges the Refund Address not valid for the send Asset
- **THEN** the answer is 400 with `CSW-EXC-0016`, no Deposit Address is asked for and no Exchange exists

#### Scenario: Refund Address refused by screening
- **WHEN** compliance-service answers refuse, or hold, for the Refund Address
- **THEN** the answer is 400 with `CSW-EXC-0048`, the Recipient Address is not screened, no Deposit Address is asked for and no Exchange exists

#### Scenario: No Refund Address given
- **WHEN** a Guest creates an Exchange with no Refund Address
- **THEN** only the Recipient Address is screened

#### Scenario: Recipient Address refused by screening
- **WHEN** compliance-service answers refuse, or hold, for the Recipient Address
- **THEN** the answer is 400 with `CSW-EXC-0017`, no Deposit Address is asked for and no Exchange exists

#### Scenario: Pair unavailable
- **WHEN** a Guest creates an Exchange with the same Asset on both sides, an unknown Asset, an amount outside the pair's limits or with too many decimals, or while the Venue is unavailable
- **THEN** the answer is the guest-estimate spec's error for that case (`CSW-EXC-0007`, `CSW-EXC-0006`, `CSW-EXC-0010`, `CSW-EXC-0011`, `CSW-EXC-0009` or 503 `CSW-EXC-0012`), and no address is validated or screened and no Exchange exists

#### Scenario: Malformed request
- **WHEN** a request leaves out the Recipient Address, the amount, the side or the action secret, or carries an action secret that is not 43 to 128 base64url characters, an email that is not one plain address (an unquoted local part of at most 64 characters, `@`, and a domain with a dot and a top-level label of at least two letters), or an address longer than 128 characters
- **THEN** the answer is 400 with `CSW-EXC-0001`, and no other service is called

#### Scenario: Email without a dotted domain
- **WHEN** a request carries the email `guest@gmail` or `"guest"@example.com`
- **THEN** the answer is 400 with `CSW-EXC-0001` naming `email` as "must be a well-formed email address", and no other service is called
