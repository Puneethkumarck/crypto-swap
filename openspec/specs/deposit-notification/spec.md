# deposit-notification Specification

## Purpose

custody-service turns the custody vendor's report of a transfer into one of its Deposit Addresses into a deposit notification on Kafka that the rest of the system can trust: a forged or replayed webhook has no effect (ADR-0012).

## Requirements

### Requirement: The vendor webhook needs a valid signature
custody-service SHALL accept a custody vendor webhook only when its `X-Signature-SHA256` header holds the hex HMAC-SHA256 of the raw request body under the configured webhook secret, compared in constant time. Without it the webhook SHALL be refused with 401 before the vendor is called or anything is recorded.

#### Scenario: Bad signature
- **WHEN** a webhook arrives whose signature was made with another secret, or over a different body
- **THEN** it is refused with 401 and error code `CSW-CUS-0007`, the vendor is not called, and no deposit notification is published

#### Scenario: Missing signature
- **WHEN** a webhook arrives with no `X-Signature-SHA256` header
- **THEN** it is refused with 401 and error code `CSW-CUS-0007`, and nothing else happens

#### Scenario: Valid signature
- **WHEN** a webhook for a transfer into our wallet arrives signed with the configured secret
- **THEN** it is accepted with 200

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

#### Scenario: Broken fetch settled on redelivery
- **WHEN** a webhook about a deposit is answered 503 because the vendor's answer to the fetch could not be read, and the vendor delivers it again once the fetch answers with the transfer
- **THEN** the redelivery is answered 200 and the deposit is published once

#### Scenario: Vendor refuses or breaks the fetch
- **WHEN** the vendor answers the fetch with another 4xx, with 2xx and a body that cannot be read or a transfer that lacks a field custody-service needs (its ID, hash or confirmations), or with 3xx
- **THEN** a 4xx is answered with a sanitised 500 and error code `CSW-CUS-0004`; an answer that cannot be used is answered 503 with error code `CSW-CUS-0006`, and the vendor may deliver it again; in both nothing is recorded (ADR-0019)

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

### Requirement: Each vendor event is handled once
Processing the same webhook again, or concurrently, SHALL change state once: a replay SHALL publish nothing new.

#### Scenario: Replayed webhook
- **WHEN** the same signed webhook is delivered twice and the vendor's transfer has not changed
- **THEN** exactly one deposit notification is published

#### Scenario: Concurrent deliveries
- **WHEN** the same signed webhook is delivered twice at the same time
- **THEN** exactly one deposit notification is published

### Requirement: The notification carries the deposit as the vendor reports it
A deposit notification SHALL carry the Exchange ID holding the Deposit Address when the deposit was first seen, the Deposit Address, the vendor's transfer ID, the transaction hash, the confirmations, and the amount with the Asset actually received, which may differ from the Asset the Exchange expects.

#### Scenario: Deposit into an Exchange's address
- **WHEN** a deposit arrives at a Deposit Address that an Exchange holds
- **THEN** the notification carries that Exchange's ID and is keyed by it

#### Scenario: Different Asset than expected
- **WHEN** USDC arrives at a Deposit Address that an Exchange holds for USDT
- **THEN** the notification carries the amount in USDC and the Exchange's ID

#### Scenario: Address no Exchange holds
- **WHEN** a deposit arrives at an address of our wallet that no Exchange holds
- **THEN** the notification carries no Exchange ID, is keyed by the Deposit Address, and is identified by the vendor's transfer ID

#### Scenario: Exchange ID fixed at first sight
- **WHEN** a deposit's confirmations rise after its Deposit Address has stopped being held by the Exchange that held it at first sight
- **THEN** the later notification still carries the first Exchange ID

#### Scenario: Ethereum address in another case
- **WHEN** the vendor reports a credit to a Deposit Address in a different letter case than the one recorded in the pool
- **THEN** it is matched to the same Deposit Address and its Exchange, and the notification names the address as the pool records it

### Requirement: Notifications go through the outbox
custody-service SHALL write each deposit notification through its outbox in the same commit as the deposit record and send it to the deposit notification topic only after commit, keyed by the Exchange ID or, when there is none, by the Deposit Address (ADR-0014). The contract SHALL live in `custody-service-api`.

#### Scenario: Published to Kafka
- **WHEN** a deposit notification is recorded
- **THEN** a record with that key and the contract's fields arrives on the deposit notification topic

#### Scenario: Broker does not take the record
- **WHEN** the broker does not acknowledge a notification the outbox sends
- **THEN** the send fails and the outbox tries it again, rather than counting it as sent

#### Scenario: Sending keeps failing
- **WHEN** the outbox cannot send a notification after its bounded retries
- **THEN** the record is marked failed, logged at ERROR with its record ID and key, and counted in the `outbox.records.failed` metric, and the `outbox.records` gauge reports it under status `FAILED` for alerting

### Requirement: A receive into a holding wallet is never a deposit
custody-service SHALL accept a signed transfer webhook from a configured holding wallet and fetch the transfer from that wallet, and SHALL never publish a deposit notification for coins received into a holding wallet.

#### Scenario: Move to the holding wallet arrives
- **WHEN** a signed webhook from the Ethereum holding wallet names a transfer the vendor's API reports as a confirmed receive of 100 USDT
- **THEN** it is answered 200, the transfer is fetched from the holding wallet, and no deposit notification is published

#### Scenario: Send out of the holding wallet
- **WHEN** a signed webhook from a holding wallet names a send out of it
- **THEN** the transfer is fetched from the holding wallet and handed to the transfers (custody-transfers)
