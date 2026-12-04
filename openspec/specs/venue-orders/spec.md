# venue-orders Specification

## Purpose

Lets exchange-service trade an Exchange's deposit on the Venue. venue-service places each Venue Order request on the Venue once, and reports how much filled, the proceeds, the Venue fee and the Venue's order reference (ADR-0002, ADR-0022).

## Requirements

### Requirement: Venue Order requests are consumed from Kafka
venue-service SHALL consume `PlaceVenueOrderCommand` from `${prefix}venue-place-order-commands`. Each command carries the Exchange ID, an idempotent reference of at most 64 characters, the Asset sent with the positive amount to sell, and the Asset to receive. The amount SHALL have no more decimal places than its Asset. The two Assets SHALL differ.

#### Scenario: Sell the base Asset of a market
- **WHEN** a request to sell 0.5 ETH for USDT arrives
- **THEN** Binance is asked for one MARKET SELL order on ETHUSDT with `quantity` 0.5

#### Scenario: Sell the quote Asset of a market
- **WHEN** a request to sell 1000 USDT for BTC arrives
- **THEN** Binance is asked for one MARKET BUY order on BTCUSDT with `quoteOrderQty` 1000

#### Scenario: Amount finer than the market's step
- **WHEN** a request to sell 0.123456789 ETH for USDT arrives and the market's step size is 0.0001
- **THEN** the order is placed with `quantity` 0.1234, and the 0.000056789 ETH not offered is part of the unfilled remainder

#### Scenario: Amount below one step
- **WHEN** a request to sell 0.00005 ETH for USDT arrives and the market's step size is 0.0001
- **THEN** Binance is not asked to place an order, and a failed result is published

#### Scenario: Request that breaks the contract
- **WHEN** a request lacks a field, carries the same Asset on both sides, has an amount that is not positive or has more decimal places than its Asset, or has a body that is not JSON
- **THEN** it is dead-lettered after a single attempt, nothing is recorded and Binance is not called

### Requirement: Each request is recorded under its reference and placed at most once
venue-service SHALL record each request under its reference before Binance is asked, and use one client order ID for every placement and look-up of it. A delivery SHALL hold the order by a committed claim while it calls Binance (ADR-0022) and commit that a placement was attempted just before placing. After an attempt whose outcome is unknown, a delivery SHALL only look the order up and SHALL never place it again. The HTTP client SHALL send a placement once and never resend it by itself.

#### Scenario: Redelivered after it settled
- **WHEN** a request that already has a result is delivered again
- **THEN** Binance is not called and no second result is published

#### Scenario: Redelivered while in flight
- **WHEN** a request whose placement was attempted but whose outcome is unknown is delivered again, and Binance holds an order under its client order ID
- **THEN** the result is published from Binance's record of that order and its trades, and no order is placed

#### Scenario: Connection closed without an answer
- **WHEN** Binance takes the placement and closes the connection without answering
- **THEN** the placement is sent once, no result is published and the placement attempt is kept

#### Scenario: Not found after an attempt
- **WHEN** a request whose placement was attempted with an unknown outcome is delivered again, and Binance shows no order under its client order ID
- **THEN** it is not placed again, because Binance accepts a reused client order ID once the first order has filled, and its look-up may lag a placement it has just taken
- **AND** no result is published, and the request stays in flight and is dead-lettered for an operator after its bounded attempts

#### Scenario: Redelivered while a dead delivery's claim is live
- **WHEN** a delivery died after asking Binance to place the order, and the request is delivered again before its claim ends
- **THEN** the attempts that meet the claim are retried
- **AND** the first attempt after the claim ends looks the order up and publishes the result from it
- **AND** the request is not dead-lettered

#### Scenario: Delivered twice at once
- **WHEN** the same request is published twice in a row
- **THEN** Binance is asked to place it once, one result is published and nothing is dead-lettered

#### Scenario: Reference reused for another order
- **WHEN** a request arrives with the idempotent reference of an earlier request but a different Exchange, Asset or amount
- **THEN** it is dead-lettered, Binance is not called and nothing is published

#### Scenario: Binance does not take the placement
- **WHEN** Binance provably executed nothing for a placement, because one of these happened:
  - it answered a 4xx other than a refusal of the order itself: a rate limit (429 or 418), 401, 403, or a stale timestamp (400 with -1021);
  - the connection was refused;
  - the market's step could not be read before the placement
- **THEN** no result is published and the attempt is forgotten
- **AND** the next attempt places the order again with the same client order ID

### Requirement: A filled order reports its fill, proceeds, fee and reference
When Binance reports the order final (FILLED, EXPIRED, EXPIRED_IN_MATCH or CANCELED), venue-service SHALL publish one completed result. It carries the Venue's order ID; the amount requested, the amount sold, the remainder and the tradable remainder, in the Asset sent; the gross proceeds and the Venue fee, in the Asset received; and the average price. Figures SHALL keep their Asset's decimals: proceeds rounded down, fee and amount sold rounded up. The Venue Order SHALL keep the tradable remainder.

#### Scenario: Fully filled
- **WHEN** Binance fills a SELL of 0.5 ETH on ETHUSDT in two trades for 1500.25 USDT, with commissions of 0.75 and 0.750125 USDT
- **THEN** a completed result is published:
  - order reference: Binance's order ID
  - amount sold: 0.5 ETH, with no remainder and no tradable remainder
  - proceeds: 1500.25 USDT
  - Venue fee: 1.500125 USDT
  - price: 3000.5

#### Scenario: Partly filled
- **WHEN** Binance answers a SELL of 2 ETH with status EXPIRED, `origQty` 2 and 1.2 ETH executed
- **THEN** a completed result is published with 1.2 ETH sold, an unfilled remainder of 0.8 ETH, a tradable remainder of 0.8 ETH, and the proceeds and fee of the trades made

#### Scenario: Partly filled when selling the quote Asset
- **WHEN** Binance answers a BUY on BTCUSDT with `quoteOrderQty` 1000 with status EXPIRED, having spent 600 USDT for 0.012 BTC
- **THEN** a completed result is published with 600 USDT sold, a remainder of 400 USDT, a tradable remainder of 400 USDT and proceeds of 0.012 BTC

#### Scenario: Nothing filled before the order expired
- **WHEN** Binance answers the order with status EXPIRED and nothing executed
- **THEN** a completed result is published with nothing sold, the whole amount as the remainder, what the order offered as the tradable remainder, proceeds and fee of zero, and no price

#### Scenario: Remainder finer than the step is not tradable
- **WHEN** a request to sell 0.123456789 ETH for USDT is placed with `quantity` 0.1234 and Binance fills it
- **THEN** the completed result has a remainder of 0.000056789 ETH and a tradable remainder of zero

#### Scenario: Partly filled with a remainder finer than the step
- **WHEN** a request to sell 0.123456789 ETH for USDT is placed with `quantity` 0.1234 and Binance answers EXPIRED with 0.1 ETH executed
- **THEN** the completed result has a remainder of 0.023456789 ETH and a tradable remainder of 0.0234 ETH

#### Scenario: Quote Asset left over by a filled order
- **WHEN** Binance answers a BUY on BTCUSDT with `quoteOrderQty` 1000 with status FILLED, having spent 999.99 USDT
- **THEN** the completed result has a remainder of 0.01 USDT and a tradable remainder of zero, since Binance spent what it could

#### Scenario: Offered quantity missing
- **WHEN** Binance answers a SELL of the base Asset with status EXPIRED and no `origQty`
- **THEN** no result is published and the order stays in flight

#### Scenario: Fee charged in another coin
- **WHEN** a trade of the order carries a positive commission in a coin other than the Asset received (BNB)
- **THEN** no result is published, and the order stays in flight, is tried again within the bounded attempts and is then dead-lettered for an operator
- **AND** a zero commission in another coin counts as no fee

#### Scenario: Figures finer than the Asset
- **WHEN** Binance reports proceeds of 1500.12345678 USDT and a commission of 1.50012345 USDT
- **THEN** the result's proceeds are 1500.123456 USDT and its fee 1.500124 USDT

#### Scenario: Tradable remainder kept with the order
- **WHEN** a Venue Order completes with a tradable remainder of 0.8 ETH and is read back from the database
- **THEN** it holds the tradable remainder 0.8 ETH

### Requirement: A refused order fails with its reason
venue-service SHALL publish one failed result when Binance refuses the order itself or answers it REJECTED. Binance refuses an order with 400 and code -2010 (NEW_ORDER_REJECTED, such as an insufficient balance) or -1013 (a filter failure). The reason SHALL carry the HTTP status and Binance's error code but none of its text, and SHALL be at most 255 characters.

#### Scenario: Rejected order
- **WHEN** Binance refuses the placement with 400 and code -2010 (insufficient balance)
- **THEN** a failed result is published whose reason names 400 and -2010, and the order is not placed again

#### Scenario: Filter failure
- **WHEN** Binance refuses the placement with 400 and code -1013
- **THEN** a failed result is published whose reason names 400 and -1013

#### Scenario: Order reported REJECTED
- **WHEN** Binance answers the placement or the look-up with an order whose status is REJECTED
- **THEN** a failed result is published

### Requirement: An unknown outcome is never guessed
When Binance's answer does not say whether or how the order filled, venue-service SHALL publish nothing, keep the order in flight and let the consumer try again (ADR-0019); the scenarios below list such answers. After its bounded attempts the request SHALL be dead-lettered for an operator.

#### Scenario: Answers that do not say how the order filled
- **WHEN** Binance answers with a timeout, a 5xx, a 4xx to the placement other than a refusal of the order or one that provably executed nothing, an unreadable answer, a filled order without its trades, trades that do not add up to the quantity executed, an order not yet in a final state, or a refused look-up
- **THEN** no result is published and the order stays in flight

#### Scenario: Venue unavailable
- **WHEN** Binance answers 503 to the placement of a request, and shows no order under its client order ID
- **THEN** the request is tried five times in all over more than the claim
- **AND** it is placed once, and every later attempt only looks it up under the same client order ID
- **AND** it is then dead-lettered and counted, and no result is published

#### Scenario: A 4xx whose execution status is unknown
- **WHEN** Binance answers the placement with 408, or with 400 and -1007 (TIMEOUT) or -1006 (UNEXPECTED_RESP)
- **THEN** no result is published and the placement attempt is kept
- **AND** a later attempt only looks the order up under the same client order ID

#### Scenario: Filled order without its trades
- **WHEN** Binance answers the placement with status FILLED and lists no fills
- **THEN** no result is published and the order stays in flight

#### Scenario: Trades that do not add up to the order
- **WHEN** a look-up finds the order FILLED with 0.5 ETH executed, and Binance's trade list for it holds trades of 0.25 ETH only
- **THEN** no result is published and the order stays in flight, since the Venue fee of the missing trades would be understated

#### Scenario: Order not yet final
- **WHEN** Binance answers the placement with status NEW or PARTIALLY_FILLED
- **THEN** no result is published, and a later attempt looks the order up and settles it once Binance reports it final

### Requirement: The Venue Order is the standard aggregate
A Venue Order SHALL be the Architecture standard's aggregate (ADR-0020): an internal ID and a public ID made in the domain; changes only through named methods returning the changed order and its event; a static state machine allowing exactly PLACE_TRIGGERED to PLACE_COMPLETED and PLACE_TRIGGERED to PLACE_FAILED; an append-only status history; and one external status per internal status (ADR-0011).

#### Scenario: Allowed transitions
- **WHEN** the Venue Order's state machine is asked for its transitions
- **THEN** it allows exactly PLACE_TRIGGERED to PLACE_COMPLETED and PLACE_TRIGGERED to PLACE_FAILED

#### Scenario: Undeclared transition
- **WHEN** a settled Venue Order is completed or failed again
- **THEN** `VenueOrderStateMachineException` is thrown and nothing changes

#### Scenario: External status
- **WHEN** a Venue Order's status is shown outside venue-service
- **THEN** PLACE_TRIGGERED shows as PROCESSING, PLACE_COMPLETED as COMPLETED and PLACE_FAILED as FAILED

### Requirement: Results leave through the outbox, keyed by the Exchange ID
venue-service SHALL write `VenueOrderSettledEvent` to its outbox in the same transaction that settles the Venue Order. It SHALL send the event to `${prefix}venue-venue-order-status-notifications` only after that commit, with the Exchange ID as the record key (ADR-0014).

#### Scenario: Result keyed by the Exchange ID
- **WHEN** a Venue Order for Exchange `X` settles
- **THEN** one record keyed `X` with the result's fields arrives on the result topic

### Requirement: Bounded retries and a dead-letter topic that raises an alert
The consumer SHALL try a record that fails transiently at most five times, with waits that together outlast the claim. It SHALL then move the record to `${prefix}venue-place-order-commands-dlq`, on the partition its key selects. A record that can never succeed SHALL go there at once. Every dead letter SHALL be logged at ERROR and counted on `messaging.dlq.messages`, tagged `queue` with the original topic.

#### Scenario: Dead letter counted
- **WHEN** a record has been moved to the order dead-letter topic
- **THEN** `messaging.dlq.messages` for the order commands topic counts at least one

#### Scenario: Dead letter keeps its key's partition
- **WHEN** a record read from one partition of a consumed topic is dead-lettered
- **THEN** it is written to the partition of the dead-letter topic its key selects

### Requirement: Order contracts live in the -api module
`PlaceVenueOrderCommand`, `VenueOrderSettledEvent`, `VenueOrderOutcome` and the topic names SHALL live in `venue-service-api`, change only by adding optional fields, and be checked by japicmp against the published baseline (ADR-0014).

#### Scenario: Contracts in the api module
- **WHEN** `venue-service-api` is built
- **THEN** it contains the order contracts and the names of their topics, and depends on no venue-service domain class

### Requirement: The Binance stub can script orders
venue-service's test fixtures SHALL stub Binance's new-order, query-order and account-trades endpoints as signed requests shaped like Binance's documented answers. A test SHALL be able to script a full fill, a partial fill, a rejected order (400 with a Binance error code), an order Binance has not seen (-2013), a placement Binance takes only on the second try, and an unavailable Venue.

#### Scenario: Business tests drive orders through Kafka
- **WHEN** the business tests publish:
  - orders that fill, fill partly and are rejected;
  - a redelivered order and an order delivered twice;
  - an order in flight that Binance holds, and one whose dead delivery's claim is live;
  - an order Binance does not take at first;
  - an order with an unavailable Venue;
  - an invalid command
- **THEN** each produces the Binance calls and the result the scenarios above describe, and every placement and look-up of one order carries the same client order ID

### Requirement: The tradable remainder is what a further order can still sell
venue-service SHALL report as tradable remainder zero for a FILLED order. For any other final order it SHALL take what the order offered and did not execute: `origQty` less `executedQty` when selling the base Asset, or the amount less `cummulativeQuoteQty` when selling the quote Asset. When that is positive it SHALL read the market's step and minimum notional and the last price from Binance, and report as tradable:
- selling the base Asset: that figure rounded down to the step, when it is worth at least the minimum notional at the last price;
- selling the quote Asset: that figure, when it is at least the minimum notional and buys at least one step at the last price;
- otherwise zero.

The minimum notional counts as zero when the market's `NOTIONAL` filter says `applyMinToMarket` is false. It is rounded down to the Asset and never more than the remainder. A failure to read the limits or the price SHALL leave the order in flight, to be looked up.

#### Scenario: Minimum notional not applied to MARKET orders
- **WHEN** the ETHUSDT market's `NOTIONAL` filter has `applyMinToMarket` false, and Binance answers a SELL of 0.5 ETH with status EXPIRED and 0.4999 ETH executed
- **THEN** the tradable remainder is 0.0001 ETH

#### Scenario: Remainder worth less than the minimum notional
- **WHEN** Binance answers a SELL of 0.5 ETH on ETHUSDT with status EXPIRED, `origQty` 0.5 and 0.4999 ETH executed, with a last price of 3000 and a minimum notional of 5 USDT
- **THEN** the completed result has a remainder of 0.0001 ETH and a tradable remainder of zero

#### Scenario: Remainder worth the minimum notional
- **WHEN** Binance answers a SELL of 0.5 ETH with status EXPIRED and 0.498 ETH executed, with a last price of 2500 and a minimum notional of 5 USDT
- **THEN** the tradable remainder is 0.002 ETH

#### Scenario: Quote Asset left below the minimum notional
- **WHEN** Binance answers a BUY on BTCUSDT with `quoteOrderQty` 1000 with status EXPIRED, having spent 996 USDT, with a minimum notional of 5 USDT
- **THEN** the tradable remainder is zero

#### Scenario: Quote Asset left buys less than one step
- **WHEN** Binance answers a BUY on BTCUSDT with `quoteOrderQty` 1000 with status EXPIRED, having spent 994 USDT, with a last price of 1000000 and a step of 0.00001 BTC
- **THEN** the tradable remainder is zero

#### Scenario: Price unreadable after a part fill
- **WHEN** Binance answers a part fill and then answers 503 when asked for the price
- **THEN** no result is published and the order stays in flight, to be looked up

#### Scenario: Remainder rounded off before placing
- **WHEN** a request to sell 0.123456789 ETH is placed with `quantity` 0.1234, and Binance answers EXPIRED with `origQty` 0.1234 and nothing executed
- **THEN** the remainder is 0.123456789 ETH and the tradable remainder 0.1234 ETH
