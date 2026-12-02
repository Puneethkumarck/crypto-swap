## MODIFIED Requirements

### Requirement: The webhook is only a hint
custody-service SHALL use a signed webhook's body only to choose which transfer to fetch, resolving the wallet and coin from its own configuration, and SHALL take the receiving address, Asset, amount, transaction hash and confirmations only from the transfer the vendor's API returns.

#### Scenario: Body disagrees with the vendor
- **WHEN** a signed webhook names a transaction hash and state that differ from the transfer the vendor's API returns
- **THEN** the deposit notification carries the vendor API's hash, amount and confirmations, not the body's

#### Scenario: Webhook for a wallet or coin that is not ours
- **WHEN** a signed webhook names a wallet that is neither a configured Deposit Address wallet nor a configured holding wallet, or a coin that no configured Asset uses in that wallet
- **THEN** it is answered 200, the vendor is not called and nothing is published

#### Scenario: Webhook of another type
- **WHEN** a signed webhook's type is not a transfer
- **THEN** it is answered 200, the vendor is not called and nothing is published

#### Scenario: Unreadable signed body
- **WHEN** a signed webhook's body is not JSON, or a transfer webhook for one of our wallets lacks its wallet, coin or transfer
- **THEN** it is refused with 400 and error code `CSW-CUS-0001`, and the vendor is not called

#### Scenario: Body too large
- **WHEN** a webhook's body is larger than 64 KiB
- **THEN** it is refused with 400 and error code `CSW-CUS-0001` before its signature is checked

#### Scenario: Malformed transfer ID
- **WHEN** a signed webhook names a transfer ID that is not 32 lowercase hex characters
- **THEN** it is refused with 400 and error code `CSW-CUS-0001`, and the vendor is not called

#### Scenario: Only incoming, live transfers
- **WHEN** the vendor's transfer is a send, or its state is neither unconfirmed nor confirmed (for example failed, replaced or removed)
- **THEN** no deposit notification is published; a send out of our wallet is handed to the transfers (custody-transfers), and the webhook is answered as they handle it

#### Scenario: Vendor unavailable while fetching
- **WHEN** the vendor times out, cannot be reached, answers 5xx or limits us (429, 418) while the transfer is fetched
- **THEN** the webhook is answered 503 with error code `CSW-CUS-0006`, nothing is recorded, and the vendor may deliver it again (ADR-0019)

#### Scenario: Vendor refuses or breaks the fetch
- **WHEN** the vendor answers the fetch with another 4xx, or with a transfer that lacks its hash or confirmations
- **THEN** the webhook is answered with a sanitised 500 and error code `CSW-CUS-0004`, and nothing is recorded (ADR-0019)

## ADDED Requirements

### Requirement: A receive into a holding wallet is never a deposit
custody-service SHALL accept a signed transfer webhook from a configured holding wallet and fetch the transfer from that wallet, and SHALL never publish a deposit notification for coins received into a holding wallet.

#### Scenario: Move to the holding wallet arrives
- **WHEN** a signed webhook from the Ethereum holding wallet names a transfer the vendor's API reports as a confirmed receive of 100 USDT
- **THEN** it is answered 200, the transfer is fetched from the holding wallet, and no deposit notification is published

#### Scenario: Send out of the holding wallet
- **WHEN** a signed webhook from a holding wallet names a send out of it
- **THEN** the transfer is fetched from the holding wallet and handed to the transfers (custody-transfers)
