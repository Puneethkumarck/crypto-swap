# Proposal

## Why

Once the sweep is credited on the Venue and recorded in the Ledger, the Exchange stops: nothing converts the deposit into the Asset the Guest is buying (#26, ADR-0002). Re-pricing an unfilled remainder "until it is filled" cannot end under the rules already merged, since venue-service reports dust below the market's step as unfilled and refuses it as an order. The user's decision of 2026-12-04 on #26 settles how conversion ends.

## What Changes

- venue-service adds an optional field to `VenueOrderSettledEvent`, `tradableRemainder`: the part of the unfilled remainder that a further order can still sell on the market. It is zero for a FILLED order. For an EXPIRED, EXPIRED_IN_MATCH or CANCELED order it is what was offered and not executed, when that is at least one step of the market worth its minimum notional at the last price, and otherwise zero; it is rounded down to the Asset and never more than the remainder. The change is additive: the old constructor is kept, so japicmp sees no break. The Venue Order stores the figure.
- exchange-service publishes a Venue Order request (`PlaceVenueOrderCommand`) for the credited amount once the sweep Posting is recorded. The request's reference is `{exchangeId}:VENUE_ORDER_TRIGGERED:{n}`.
- exchange-service consumes venue-service's results from `venue-venue-order-status-notifications` and signals the Workflow. A result is dead-lettered at once when it is unreadable, when it lacks its reference or outcome, or when it is a completed result without its figures (`tradableRemainder` included).
- Each completed order with a tradable remainder is followed by a further order for that remainder alone. Conversion ends when the tradable remainder is zero.
- Each order that sold something, or that left a remainder that can never sell, gets one Posting request (`{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:{n}`), which holds:
  - the fill: `OWED_TO_GUESTS` debit and `VENUE` credit of the amount sold, then `VENUE` debit and `OWED_TO_GUESTS` credit of the gross proceeds;
  - the Venue fee: `VENUE_FEES` debit and `VENUE` credit;
  - the leftover, booked as Margin: `OWED_TO_GUESTS` debit and `MARGIN` credit in the Asset sent.
- exchange-service keeps its own copy of each Venue Order: number, reference, amounts, state and Venue reference, in a JSON column of the Exchange.
- New Stages, a triplet each, all in Exchanging:
  - `VENUE_ORDER_TRIGGERED`, `VENUE_ORDER_COMPLETED`, `VENUE_ORDER_FAILED`;
  - `VENUE_ORDER_POSTING_TRIGGERED`, `VENUE_ORDER_POSTING_COMPLETED`, `VENUE_ORDER_POSTING_FAILED`.

  A re-priced order enters its Stages again, so every step is idempotent on its order number.
- Each wait has a configurable timeout, after which the Exchange stops for an operator (ADR-0024):
  - the Venue Order's own, `EXCHANGE_VENUE_ORDER_TIMEOUT` (30 minutes);
  - the Posting's, `EXCHANGE_POSTING_TIMEOUT`.

  A FAILED order, a refused Posting, and a conversion that would need more than `EXCHANGE_MAX_VENUE_ORDERS` (default 5) orders also stop it. Each stop answers `delayed` true.
- The Stage-to-Status and transition tests are extended, and a business test plays a partly filled order that is re-priced.

## Capabilities

### New Capabilities
- `exchange-conversion`: how exchange-service converts a swept deposit on the Venue: Venue Order requests and their results, re-pricing, the copy of each order, the fill and leftover Postings, the cap and the operator stops.

### Modified Capabilities
- `venue-orders`: a completed result carries the tradable remainder, and the Venue Order keeps it.
- `exchange-workflow`: the new Stages and their Status, the transition table, and the Workflow now going on past the sweep Posting into the conversion.
- `exchange-sweep`: the sweep Posting's recorded result now leads to the conversion, not to "a later issue".

## Impact

- **venue-service**:
  - `venue-service-api` gets the `VenueOrderSettledEvent` field and its fixtures.
  - `BinanceOrderAdapter` reads `origQty`.
  - `VenueFill`, `VenueOrder` and `VenueOrderSettled` carry the new figure, through the mapper, the entity and a Flyway migration (`V4`).
- **exchange-service**:
  - the `Exchange` aggregate, its Stages and the `ExchangeStage` enum in `exchange-service-api`;
  - new Activities and the Workflow loop, a new consumer and its binding, the outbox routes, the properties, and a Flyway migration (`V7`);
  - tests at every tier.
- No ledger-service or custody-service change. The Posting entries use accounts ledger-service already has, and the tests build them with exchange-service's own fixtures, so no `ledger-service-api` fixture is expected. If one turns out to be needed, the pull request waits for a human (step 8.3).
- Both `-api` modules change, so `make check-changed` runs the full `check`.
