## Why

Each Exchange's deposit is swept to our Binance account before it is traded (ADR-0002). exchange-service needs two things from venue-service for that hop: where on the Venue to sweep an Asset to, and word that the Venue has credited the swept deposit, which may come long after the sweep. Issue #23.

## What Changes

- A query on a new internal route, `GET /internal/v1/funding-addresses?asset=...` (ADR-0017), returns the Venue's deposit address for an Asset on its network, read from Binance's signed deposit-address endpoint. `venue-service-client` gets a matching `fundingAddress(Asset)` method.
- venue-service consumes a Kafka command, `WatchDepositCommand`, carrying the Exchange ID, an idempotent reference, the Asset and the swept transaction's hash, and records a deposit watch. A redelivered command finds the watch it started and starts no second one; the same reference with a different deposit is dead-lettered.
- The deposit watch is the Architecture standard's aggregate (ADR-0020): public ID, `ChangeResult`, a `StateMachine` table, `statusHistory` and a status map. It counts only failures of its own and has no deadline (ADR-0021).
- A ShedLock job asks Binance's deposit history for each open watch's transaction. When Binance reports the deposit credited, the watch closes and venue-service publishes `DepositCreditedEvent` with the credited amount. A watch never expires, so a late credit is reported when it happens.
- venue-service's first outbox: events are written through Namastack Outbox in the watch's transaction, keyed by the Exchange ID, and sent by one outbox handler through Spring Cloud Stream (ADR-0014, Architecture standard).
- The consumer has bounded retries (3 attempts) and a dead-letter topic; every dead-lettered record is counted on `messaging.dlq.messages`, which the alert reads, and logged at ERROR.
- The command, the event and the topic names are versioned contracts in `venue-service-api`, checked by japicmp.
- The Binance stub in venue-service's test fixtures answers the deposit-address and deposit-history endpoints, and can be scripted to credit a deposit only after a number of polls (a late credit).
- venue-service gains Spring Cloud Stream with its Kafka binder, Namastack Outbox, ShedLock, a Kafka test container and its first Flyway migration.

## Capabilities

### New Capabilities

- `venue-funding-address`: the internal query for the Venue's funding address of an Asset, and the client method for it.
- `venue-deposit-credit`: watching for a swept deposit on the Venue and reporting its credit, from the command through the outbox to the result event, with retries, dead letters and the scriptable stub.

### Modified Capabilities

None. The route-pin and refusal rules of `venue-quote` already cover any route venue-service adds; the funding-address route is added to the pinned list they describe.

## Impact

- `venue-service`: new domain packages (`domain.funding`, `domain.depositwatch`), application stream consumer and job, outbox, Binance adapter methods, persistence, Flyway migration `V1__23_*`.
- `venue-service-api`: new contracts `FundingAddressResponse`, `WatchDepositCommand`, `DepositCreditedEvent`, route and topic constants. Additive only.
- `venue-service-client`: new method `fundingAddress(Asset)`. Additive only.
- `gradle.properties`: `namastackVersion`, `shedlockVersion`.
- `docs/agents/harness.md`: the deferred-dependency line now names what venue-service adds back.
- No other service changes; exchange-service starts using the address, the command and the event in its own ticket.
