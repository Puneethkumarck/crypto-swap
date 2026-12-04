## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: The tradable remainder is what a further order can still sell
venue-service SHALL report as tradable remainder zero for a FILLED order. For any other final order it SHALL take what the order offered and did not execute: `origQty` less `executedQty` when selling the base Asset, or the amount less `cummulativeQuoteQty` when selling the quote Asset. When that is positive it SHALL read the market's step and minimum notional and the last price from Binance, and report as tradable:
- selling the base Asset: that figure rounded down to the step, when it is worth at least the minimum notional at the last price;
- selling the quote Asset: that figure, when it is at least the minimum notional and buys at least one step at the last price;
- otherwise zero.

It is rounded down to the Asset and never more than the remainder. A failure to read the limits or the price SHALL leave the order in flight, to be looked up.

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
