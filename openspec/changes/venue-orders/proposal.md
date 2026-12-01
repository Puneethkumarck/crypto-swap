## Why

Once the Venue has credited a swept deposit (#23), exchange-service has to trade it (ADR-0002). It cannot until venue-service can place a Venue Order for an Exchange and say how much of it filled, at what price and at what Venue fee (#25, parent #3). A trade cannot be undone, so each request must reach the Venue once even when Kafka delivers it twice.

## What Changes

- venue-service consumes `PlaceVenueOrderCommand` from `${prefix}venue-place-order-commands`. Each command carries the Exchange ID, an idempotent reference, the amount to sell in the Asset sent, and the Asset to receive. Records that break the contract are dead-lettered.
- Each request is recorded as a Venue Order under its reference before Binance is asked. The Venue Order is the standard aggregate, with a state machine PLACE_TRIGGERED to PLACE_COMPLETED or PLACE_FAILED.
- A delivery holds the order with a committed claim while it calls Binance (ADR-0022). It commits that a placement was attempted just before the call. It gives Binance the order's public ID as `newClientOrderId`. Once an attempt's outcome is unknown, every later attempt only looks the order up by that ID and never places it again; only a placement Binance provably did not take is placed again. A redelivered or retried request is therefore placed at most once.
- The order is a Binance MARKET order:
  - Selling a market's base Asset sends `quantity`, rounded down to the market's step size.
  - Selling its quote Asset sends `quoteOrderQty`.
- The one result, `VenueOrderSettledEvent`, goes out through the outbox, keyed by the Exchange ID, on `${prefix}venue-venue-order-status-notifications`.
  - **Completed**: the Venue's order reference, the amount sold, the unfilled remainder, the gross proceeds in the Asset received, the Venue fee in that Asset, and the average price.
  - **Failed**: the reason.
- A partly filled order (Binance EXPIRED with part executed) is completed with its unfilled remainder, for exchange-service to re-price.
- A Binance answer whose outcome is unknown leaves the order in flight. This covers a 5xx or timeout, an order not yet final, a fee charged in another coin, and a refused look-up. A rate limit (429, 418), 401, 403 or a stale timestamp (400 with -1021) on the placement means Binance executed nothing, so the attempt is forgotten and placed again; any other 4xx leaves the outcome unknown. The order is then retried within the binding's bounded attempts, which outlast the claim, and finally dead-lettered for an operator. It is never given a guessed result.
- The order topic gets a dead-letter topic, a dead-letter binding that counts `messaging.dlq.messages`, and dead letters placed by key.
- The Binance stub is extended with the new-order, query-order and account-trades endpoints. It can script a full fill, a partial fill, a rejected order, an order Binance has not seen and an unavailable Venue.

## Capabilities

### New Capabilities
- `venue-orders`: venue-service places Venue Orders on the Venue for exchange-service, once per request, and reports how each filled.

### Modified Capabilities
<!-- none: the quote, funding-address and deposit-credit requirements are unchanged -->

## Impact

- **`venue-service-api`**: new contracts `PlaceVenueOrderCommand`, `VenueOrderSettledEvent` and `VenueOrderOutcome`, and new topic names in `VenueTopics`. These are additions only, so japicmp is unaffected.
- **venue-service**:
  - Code: a new `domain.venueorder` package, a Binance order adapter, a consumer with its dead-letter consumer, and a `MessagingConfiguration` with a `DlqPartitionFunction`.
  - Migration: Flyway `V2__25_create_venue_order.sql`.
  - Configuration: `application.yml` bindings and `application.venue-order.claim`.
  - The signing interceptor now also signs Binance's `/api/v3/order` and `/api/v3/myTrades`.
- **Test fixtures**: new Binance stub definitions, and a `VenueOrderContractFixtures` in the `-api` test fixtures.
- **No change** to exchange-service: its consumer and producer of these contracts come with its own execution ticket.
