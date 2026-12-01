# Spec Delta

## Purpose

Lets exchange-service trade an Exchange's deposit on the Venue. venue-service places each Venue Order request on the Venue once, and reports how much filled, the proceeds, the Venue fee and the Venue's order reference (ADR-0002, ADR-0022).

## ADDED Requirements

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

### Requirement: Each request is recorded under its reference and placed once
venue-service SHALL record each request under its reference before Binance is asked, and use one client order ID for every placement and look-up of it. A delivery SHALL hold the order by a committed claim while it calls Binance (ADR-0022) and commit that a placement was attempted just before placing. After an attempt, a delivery SHALL look the order up first and place it only when Binance has none under that ID.

#### Scenario: Redelivered after it settled
- **WHEN** a request that already has a result is delivered again
- **THEN** Binance is not called and no second result is published

#### Scenario: Redelivered while in flight
- **WHEN** a request whose placement was attempted but whose outcome is unknown is delivered again, and Binance holds an order under its client order ID
- **THEN** the result is published from Binance's record of that order and its trades, and no order is placed

#### Scenario: Retried after Binance had not placed it
- **WHEN** a redelivered request in flight finds no order at Binance under its client order ID
- **THEN** it is placed once, with the same client order ID as before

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
- **WHEN** Binance limits us (429 or 418) when asked for the first placement of a request
- **THEN** no result is published, the attempt is forgotten, and the next attempt is a first attempt again

### Requirement: A filled order reports its fill, proceeds, fee and reference
When Binance reports the order in a final state with trades (FILLED, or EXPIRED or CANCELED with part executed), venue-service SHALL publish one completed result. It SHALL carry the Venue's order ID, the amount requested, the amount sold, the unfilled remainder, the gross proceeds and the Venue fee, all in the Asset received, and the average price (proceeds per unit sold). Each figure SHALL be held to its Asset's decimals: proceeds rounded down, the fee and the amount sold rounded up.

#### Scenario: Fully filled
- **WHEN** Binance fills a SELL of 0.5 ETH on ETHUSDT in two trades for 1500.25 USDT with commissions of 0.75 and 0.750125 USDT
- **THEN** a completed result is published:
  - order reference: Binance's order ID
  - amount sold: 0.5 ETH, with no remainder
  - proceeds: 1500.25 USDT
  - Venue fee: 1.500125 USDT
  - price: 3000.5

#### Scenario: Partly filled
- **WHEN** Binance answers a SELL of 2 ETH with status EXPIRED and 1.2 ETH executed
- **THEN** a completed result is published with 1.2 ETH sold, an unfilled remainder of 0.8 ETH, and the proceeds and fee of the trades made

#### Scenario: Partly filled when selling the quote Asset
- **WHEN** Binance answers a BUY on BTCUSDT with `quoteOrderQty` 1000 with status EXPIRED, having spent 600 USDT for 0.012 BTC
- **THEN** a completed result is published with 600 USDT sold, a remainder of 400 USDT and proceeds of 0.012 BTC

#### Scenario: Nothing filled before the order expired
- **WHEN** Binance answers the order with status EXPIRED and nothing executed
- **THEN** a completed result is published with nothing sold, the whole amount as the remainder, proceeds and fee of zero, and no price

#### Scenario: Fee charged in another coin
- **WHEN** a trade of the order carries a positive commission in a coin other than the Asset received (BNB)
- **THEN** no result is published; the order stays in flight, is tried again within the bounded attempts and is then dead-lettered for an operator
- **AND** a zero commission in another coin counts as no fee

#### Scenario: Figures finer than the Asset
- **WHEN** Binance reports proceeds of 1500.12345678 USDT and a commission of 1.50012345 USDT
- **THEN** the result's proceeds are 1500.123456 USDT and its fee 1.500124 USDT

### Requirement: A refused order fails with its reason
venue-service SHALL publish one failed result when nothing was placed. This is when Binance refuses the first placement with 400, or answers the order REJECTED. The reason SHALL carry the HTTP status and Binance's error code but none of its text, and SHALL be at most 255 characters. After an attempted placement, a 400 that may be a refusal of a second order under the same client order ID (code -2010) SHALL NOT fail the order.

#### Scenario: Rejected order
- **WHEN** Binance refuses the first placement with 400 and code -2010 (insufficient balance)
- **THEN** a failed result is published whose reason names 400 and -2010, and the order is not placed again

#### Scenario: Refused resend that may be a duplicate
- **WHEN** a request whose placement was attempted finds no order under its client order ID, and Binance refuses the new placement with 400 and code -2010
- **THEN** no result is published; the order stays in flight and is dead-lettered for an operator after the bounded attempts

#### Scenario: Refused resend for another reason
- **WHEN** a request whose placement was attempted finds no order under its client order ID, and Binance refuses the new placement with 400 and another code (-1013, a filter failure)
- **THEN** a failed result is published with the status and that code

#### Scenario: Order reported REJECTED
- **WHEN** Binance answers the placement or the look-up with an order whose status is REJECTED
- **THEN** a failed result is published

### Requirement: An unknown outcome is never guessed
When Binance's answer does not say whether or how the order filled, venue-service SHALL publish nothing, keep the order in flight and let the consumer try again. Such answers are a timeout, a 5xx, an unreadable answer, an order not yet in a final state, or a 4xx other than 400, 429 and 418 (ADR-0019). After its bounded attempts the request SHALL be dead-lettered for an operator.

#### Scenario: Venue unavailable
- **WHEN** Binance answers 503 to every attempt of a request
- **THEN** the request is tried five times in all over more than the claim
- **AND** every attempt after the first looks the order up by the same client order ID before placing it
- **AND** the request is then dead-lettered and counted, and no result is published

#### Scenario: Our credentials refused
- **WHEN** Binance answers a placement with 401 or 403
- **THEN** no result is published and the request is retried and then dead-lettered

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
venue-service's test fixtures SHALL stub Binance's new-order, query-order and account-trades endpoints as signed requests shaped like Binance's documented answers. A test SHALL be able to script a full fill, a partial fill, a rejected order (400 with a Binance error code), an order Binance has not seen (-2013), and an unavailable Venue.

#### Scenario: Business tests drive orders through Kafka
- **WHEN** the business tests publish orders that fill, fill partly and are rejected, a redelivered order, an order delivered twice, an order whose dead delivery's claim is live, and an order with an unavailable Venue
- **THEN** each produces the Binance calls and the result the scenarios above describe, and every placement and look-up of one order carries the same client order ID
