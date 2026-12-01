# Proposal

## Why

We are the operator of record (ADR-0001), so every coin we hold for a Guest, move to the Venue, pay in fees or keep as Margin must be on record, balanced per Asset and comparable with what the custody vendor and the Venue report. Later tickets (deposit, sweep, Venue Order, payout, refund, holding wallet) each need to record a movement; this change gives them the Ledger to send it to (#19, parent #3).

## What Changes

- New service `ledger-service` in the root composite build: `ledger-service`, `ledger-service-api` and `ledger-service-client` under `com.cryptoswap.ledger`, its own MySQL database migrated by Flyway, the standard's `ArchitectureTest`, the crypto-swap architecture rules, and its own `Asset` and `CryptoAmount` (ADR-0013).
- A Ledger of seven accounts: custody, the Venue, the holding wallet for unclaimed funds, network fees, Venue fees, Margin, and what we owe Guests.
- ledger-service consumes Posting requests from Kafka. Each request carries an Exchange ID, an idempotent reference and its entries. A request that balances per Asset is posted; one that does not is refused. Either way a result is published.
- A redelivered request posts once and reports once. A request that reuses a reference with different content goes to the dead-letter topic.
- Results are written through a Namastack outbox and keyed by the Exchange ID. The consumer retries a bounded number of times, then dead-letters. A record on the dead-letter topic is logged at ERROR and counted on a metric for the alert (ADR-0014).
- Internal routes under `/internal/v1/**` (ADR-0017) return balances per account and Asset, and the Postings of one Exchange. `ledger-service-client` calls them.
- Custody, Venue and holding-wallet balances are signed so that positive means what we hold, and scaled to the Asset's decimals, so they compare directly with the vendor's and the Venue's balances.
- jqwik property tests: random Postings are accepted exactly when they balance per Asset, and the Ledger's totals per Asset stay zero.
- Build additions, pinned in the root `gradle.properties`: Spring Cloud Stream with its Kafka binder, Namastack Outbox and jqwik. `ledgerServiceApiBaselineVersion` is added and left empty until #5 publishes.

## Capabilities

### New Capabilities

- `ledger-service`: the service's place in the build, its database, its amount types, the routes it admits, its actuator port and its business-test harness.
- `ledger-postings`: the Ledger's accounts and the Posting rules; Posting requests and their results over Kafka; idempotency; dead-lettering; and the balance and Posting queries.

### Modified Capabilities

None.

## Impact

- New `ledger-service/` build. `settings.gradle` gains one `includeBuild`. `gradle.properties` gains `namastackVersion`, `jqwikVersion` and `ledgerServiceApiBaselineVersion`.
- `docs/agents/harness.md`: a Layout row for ledger-service, and the departures it adds back or changes (Spring Cloud Stream, Namastack, jqwik; no Stream test binder). The Ledger property tests move into "runs today".
- New Kafka topics: Posting requests (owned by ledger-service, ADR-0014), Posting results, and the requests' dead-letter topic.
- No change to other services. exchange-service will publish Posting requests in a later ticket, using `ledger-service-api`.
