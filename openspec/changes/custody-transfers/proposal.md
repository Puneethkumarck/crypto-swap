# Proposal

## Why

exchange-service has to move coins out of custody: a confirmed deposit to the Venue (ADR-0002), a refund to a Guest, an unclaimed deposit to the holding wallet and later out of it (ADR-0004), and one specific deposit back to its sender, also for a deposit no Exchange holds. It also has to give a Deposit Address back to the pool once an Exchange is done with it. Only custody-service may reach the custody vendor (ADR-0004), so these become requests custody-service acts on (#22).

## What Changes

- custody-service consumes transfer requests from Kafka (ADR-0014). Each is recorded under its idempotent reference before the custody vendor is asked to send, and sent once even when redelivered: the vendor is given the transfer's own ID as its dedupe key, and a request found in flight is reconciled with the vendor before anything is sent again.
- For each request it publishes one result through the outbox, completed or failed, with the vendor's transfer ID, the transaction hash and the network fee paid, keyed by the Exchange ID (or, for a deposit no Exchange holds, by its Deposit Address).
- Five purposes: sweep to the Venue, refund to a Guest, move to the holding wallet, refund out of the holding wallet, and return of one deposit identified by the vendor's transfer ID.
- An internal route `GET /internal/v1/network-fees/{asset}` (ADR-0017) answers the current network fee estimate for a transfer of an Asset, in the Asset the fee is paid in (ETH for the ERC-20 Assets), with a `custody-service-client` method.
- custody-service consumes Deposit Address release requests: the Exchange's address returns to the pool and no longer names the Exchange; a second release changes nothing.
- Each consumed topic has bounded retries and a dead-letter topic whose records are counted on `messaging.dlq.messages` for the alert. The request and result contracts are versioned in `custody-service-api` and checked by japicmp.
- The Wallet interface gains a send, a lookup of a send by its dedupe key, and a fee estimate; the BitGo adapter implements them on BitGo Express, with a holding wallet and a wallet passphrase per Asset from the environment.

## Capabilities

### New Capabilities

- `custody-transfers`: moving coins out of custody on request, the result of each request, and the network fee estimate for a transfer.

### Modified Capabilities

- `deposit-address-pool`: a Deposit Address held by an Exchange can be released back to the pool.

## Impact

- custody-service (domain, Kafka bindings, BitGo adapter, a Flyway migration), `custody-service-api` (three contracts, two topics in, one out) and `custody-service-client` (the fee estimate). Under step 8.3 of the work loop this pull request stays open for a human: it touches custody-service and sends funds out.
- Configuration: a wallet passphrase, a holding wallet and a fee estimate size per Asset; the BitGo credentials stay in custody-service.
- exchange-service publishes the requests and reads the results in later issues; nothing in it changes here.
