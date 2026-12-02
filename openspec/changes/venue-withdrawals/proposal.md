# Proposal

## Why

An Exchange pays the Guest out by withdrawing the proceeds of its Venue Orders from Binance to the Recipient Address (ADR-0002). exchange-service has no way yet to ask venue-service for that withdrawal or to learn its outcome, so no Exchange can reach Finished (#27, parent #3). ADR-0021 and ADR-0022 now settle how a withdrawal is held while it is sent and how its confirmation is polled.

## What Changes

- venue-service consumes withdrawal requests (`WithdrawCommand`) from `${prefix}venue-withdraw-commands`, keyed by the Exchange ID. Each carries the Exchange ID, an idempotent reference, the amount and its Asset, and the address.
- Each request is recorded under its reference before Binance is asked, and held by a committed claim while it is sent (ADR-0022). Every send carries the withdrawal's public ID as Binance's `withdrawOrderId`. After a send whose outcome is unknown, a delivery first looks the withdrawal up in Binance's withdrawal history by that ID and sends again only when Binance has no record of it. A look-up that fails or is unclear never leads to a send.
- A ShedLock job polls Binance's withdrawal history for every withdrawal Binance accepted, until Binance reports it completed (status 6) with its transaction hash and fee, or cancelled, rejected or failed (1, 3, 5). Pending answers and Venue-wide failures count nothing; failures specific to one withdrawal are counted, and at `max-attempts` the withdrawal is PARKED for an operator and publishes nothing (ADR-0021).
- One result per withdrawal (`WithdrawalSettledEvent`) leaves through the outbox on `${prefix}venue-withdrawal-status-notifications`, keyed by the Exchange ID: completed with the transaction hash and fee, or failed with a reason.
- Bounded retries and a dead-letter topic `${prefix}venue-withdraw-commands-dlq` that is logged and counted.
- The Binance WireMock stub can script withdrawals: accepted, refused, unavailable, a connection closed without an answer, and every history status, including a failed withdrawal.

## Capabilities

### New Capabilities

- `venue-withdrawals`: withdrawing an amount of an Asset from the Venue to an address for an Exchange, at most once, and reporting the confirmed outcome with its transaction hash and fee.

### Modified Capabilities

None.

## Impact

- `venue-service-api`: new contracts `WithdrawCommand`, `WithdrawalSettledEvent`, `WithdrawalOutcome`, and topic names in `VenueTopics` (additions only; japicmp).
- `venue-service`: a new `withdrawal` domain package (aggregate, command handler, service, confirmation service, ports), a Binance withdrawal adapter (`POST /sapi/v1/capital/withdraw/apply`, `GET /sapi/v1/capital/withdraw/history`), a Flyway migration for the `venue_withdrawal` tables, a consumer and dead-letter consumer binding, a poll job, configuration (`application.withdrawal.claim`, `application.schedule.withdrawal-confirmation-poll.*`), and the outbox publisher.
- Tests and fixtures: unit, integration and business tests, new Binance stub definitions.
- `docs/agents/harness.md`: the venue-service row.
- No change to other services. exchange-service consumes the result in a later ticket. Sends funds out, so the pull request stays open for a human (work loop step 8).
