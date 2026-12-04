# exchange-conversion Specification

## Purpose

How exchange-service converts an Exchange's swept deposit into the Asset the Guest is buying, with one or more Venue Orders on the Venue (ADR-0002). Each order and each fill's Posting is a request through the outbox, and its result reaches the Exchange Workflow as a signal (ADR-0014, ADR-0024).

## Requirements

### Requirement: The first Venue Order sells the credited amount
Once the sweep Posting is recorded, an Activity SHALL move the Exchange to `VENUE_ORDER_TRIGGERED`, record Venue Order 1 and publish a Venue Order request through the outbox, all in one transaction. The request is keyed by the Exchange ID and carries the Exchange ID, the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:1`, the Asset sent with the swept amount, and the Asset to receive.

#### Scenario: First order requested
- **WHEN** the Workflow of an ETH-to-USDT Exchange whose 0.5 ETH sweep was credited receives `POSTED` for its sweep Posting reference
- **THEN** the Exchange is in `VENUE_ORDER_TRIGGERED`
- **AND** one Venue Order request is published on venue-service's order topic, keyed by the Exchange ID, with the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:1`, ETH 0.5 to sell and USDT to receive

#### Scenario: Request Activity run twice
- **WHEN** the Activity that requests Venue Order 1 runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one request was published

### Requirement: venue-service's order results reach the Workflow as signals
exchange-service SHALL consume venue-service's order results from `venue-venue-order-status-notifications` (behind `RESOURCE_NAME_PREFIX`). It SHALL signal the Workflow of the result's Exchange ID with the reference, the outcome, the figures and the failure reason. A closed Workflow SHALL have the result logged and dropped. A Workflow not yet started, or an unreachable Temporal, SHALL have the result delivered again.

#### Scenario: Result for a running Workflow
- **WHEN** an order result for an Exchange whose Workflow is running is consumed
- **THEN** that Workflow receives the result's reference, outcome and figures

#### Scenario: Workflow closed
- **WHEN** an order result names an Exchange whose Workflow has closed
- **THEN** it is logged and dropped, changes nothing and is not dead-lettered

### Requirement: The order result consumer has bounded retries and a dead-letter topic
The consumer SHALL try a record a bounded number of times, then send it to `{topic}-dlq`. These records SHALL go there at once:
- one that is not the contract's JSON;
- one that lacks its Exchange ID, reference or outcome;
- a completed result without its amount sold, remainder, tradable remainder, proceeds or Venue fee;
- one whose figures are negative or in the wrong Asset;
- one whose tradable remainder is more than its remainder.

Every record there SHALL be logged at ERROR and counted on `messaging.dlq.messages`.

#### Scenario: Completed without a tradable remainder
- **WHEN** a completed order result has no tradable remainder
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled, so the order's timeout brings an operator rather than the remainder being guessed

#### Scenario: Tradable remainder above the remainder
- **WHEN** a completed order result gives a remainder of 0.1 ETH and a tradable remainder of 0.2 ETH
- **THEN** it is sent to the dead-letter topic without being retried

#### Scenario: Unreadable result
- **WHEN** a record on the order result topic is not JSON
- **THEN** it is sent to the dead-letter topic without being retried, and `messaging.dlq.messages` for that topic rises by one

### Requirement: exchange-service keeps its own copy of each Venue Order
The Exchange SHALL keep each Venue Order it requests, in order:
- its number, its reference, the amount to sell, the Asset to receive, and its state (`REQUESTED`, `COMPLETED` or `FAILED`);
- once venue-service reports it, the Venue's order reference, the amount sold, the remainder, the tradable remainder, the gross proceeds and the Venue fee, or the failure reason.

The copy SHALL be written in the transaction that changes it.

#### Scenario: Requested
- **WHEN** Venue Order 1 of an Exchange is requested
- **THEN** the stored order holds number 1, its reference, the swept amount, the Asset to receive and state `REQUESTED`

#### Scenario: Completed
- **WHEN** venue-service reports the order completed, with 1.2 ETH sold, a remainder of 0.8 ETH, a tradable remainder of 0.8 ETH, proceeds of 3600 USDT and a fee of 3.6 USDT
- **THEN** the stored order is `COMPLETED` with those figures and the Venue's order reference

#### Scenario: Several orders kept
- **WHEN** an Exchange has had two Venue Orders and is read back from the database
- **THEN** both orders are held, in order, with their figures

### Requirement: Each order's fill and unsellable leftover are recorded in the Ledger
After a completed order, an Activity SHALL move the Exchange to `VENUE_ORDER_POSTING_TRIGGERED` and publish a Posting request `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:{n}`, keyed by the Exchange ID. It does so only when the order sold something or left a leftover: the remainder less the tradable remainder, which can never sell. The entries of a nonzero figure are:
- sold: `OWED_TO_GUESTS` debit and `VENUE` credit;
- proceeds: `VENUE` debit and `OWED_TO_GUESTS` credit;
- fee: `VENUE_FEES` debit and `VENUE` credit;
- leftover, as Margin: `OWED_TO_GUESTS` debit and `MARGIN` credit.

#### Scenario: Full fill with a fee
- **WHEN** Venue Order 1 of an ETH-to-USDT Exchange sold 0.5 ETH for 1500.25 USDT with a fee of 1.500125 USDT and no remainder
- **THEN** one Posting request `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:1` is published
- **AND** it debits `OWED_TO_GUESTS` and credits `VENUE` 0.5 ETH, debits `VENUE` and credits `OWED_TO_GUESTS` 1500.25 USDT, and debits `VENUE_FEES` and credits `VENUE` 1.500125 USDT

#### Scenario: Fill with a leftover finer than the step
- **WHEN** a Venue Order of 0.123456789 ETH sold 0.1234 ETH with a remainder of 0.000056789 ETH and no tradable remainder
- **THEN** the Posting request also debits `OWED_TO_GUESTS` and credits `MARGIN` 0.000056789 ETH, so it balances per Asset

#### Scenario: Partial fill with a tradable remainder
- **WHEN** a Venue Order of 2 ETH sold 1.2 ETH with a remainder of 0.8 ETH, all of it tradable
- **THEN** the Posting request holds the fill and fee entries and no `MARGIN` entry

#### Scenario: Order that sold nothing
- **WHEN** a Venue Order sold nothing and its whole remainder is tradable
- **THEN** no Posting request is published for it, and the next order is requested at once

#### Scenario: Everything accounted for
- **WHEN** an Exchange's conversion ends
- **THEN** the amounts sold and the leftovers booked as Margin over all its orders add up to the swept amount

#### Scenario: Posting Activity run twice
- **WHEN** the Activity that requests the Posting of Venue Order 2 runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one Posting request was published for order 2

### Requirement: The fill Posting's result completes the step or stops the Exchange
ledger-service's result for an order's Posting SHALL reach the Workflow through the Posting result consumer, matched by its reference. `POSTED` SHALL move the Exchange to `VENUE_ORDER_POSTING_COMPLETED`. `REFUSED` SHALL move it to `VENUE_ORDER_POSTING_FAILED` and log at ERROR that it waits for an operator. The guest read SHALL answer `delayed` true, and the Workflow SHALL go no further (#40).

#### Scenario: Recorded
- **WHEN** the Workflow waiting on the Posting of Venue Order 1 receives `POSTED` for its reference
- **THEN** the Exchange is in `VENUE_ORDER_POSTING_COMPLETED` and reads as Exchanging with `delayed` false

#### Scenario: Refused
- **WHEN** it receives `REFUSED` for that reference
- **THEN** the Exchange is in `VENUE_ORDER_POSTING_FAILED`, reads as Exchanging with `delayed` true, no further order is requested, and the Workflow completes

### Requirement: A tradable remainder is re-priced with a further Venue Order
After order `n` completes, and its Posting is recorded when it has one, an Activity SHALL request Venue Order `n + 1` when order `n` left a tradable remainder. Order `n + 1` sells that remainder alone, under the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:{n+1}`, and the Exchange moves to `VENUE_ORDER_TRIGGERED` again. Conversion SHALL end when an order leaves no tradable remainder: no further order is requested, and the Workflow completes (the payout is #28).

#### Scenario: Partly filled order re-priced
- **WHEN** Venue Order 1 of 2 ETH sold 1.2 ETH with a tradable remainder of 0.8 ETH, and its Posting is recorded
- **THEN** Venue Order 2 is requested for 0.8 ETH with the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

#### Scenario: Conversion ends
- **WHEN** Venue Order 2 fills the 0.8 ETH and its Posting is recorded
- **THEN** no third order is requested, the Exchange reads as Exchanging with `delayed` false, and the Workflow completes

#### Scenario: Request of the next order run twice
- **WHEN** the Activity that requests Venue Order 2 runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one request for order 2 was published

### Requirement: Venue Orders per Exchange are capped
The number of Venue Orders per Exchange SHALL be read from `EXCHANGE_MAX_VENUE_ORDERS`, 5 by default. The service SHALL refuse to start when it is not between 1 and 99. When the last allowed order leaves a tradable remainder, an Activity SHALL move the Exchange to `VENUE_ORDER_FAILED` and log at ERROR that it waits for an operator. No further order is requested, the guest read SHALL answer `delayed` true, and the Workflow SHALL complete.

#### Scenario: Cap reached
- **WHEN** Venue Order 5 of an Exchange leaves a tradable remainder and its Posting is recorded, with the default cap
- **THEN** no sixth order is requested, the Exchange is in `VENUE_ORDER_FAILED` and reads as Exchanging with `delayed` true, and the Workflow completes

#### Scenario: Stop run twice
- **WHEN** the Activity that stops the Exchange at the cap runs again
- **THEN** the Exchange and the outbox are as after its first run

#### Scenario: Invalid cap
- **WHEN** `EXCHANGE_MAX_VENUE_ORDERS` is 0 or 100
- **THEN** the service does not start

### Requirement: A failed Venue Order stops the Exchange for an operator
When the Workflow receives a failed result for the order it waits on, an Activity SHALL record the order as failed with its reason and move the Exchange to `VENUE_ORDER_FAILED`. It SHALL log at ERROR that the Exchange waits for an operator. The Exchange SHALL read as Exchanging with `delayed` true. No Posting and no further order SHALL be requested, and the Workflow SHALL complete (#40).

#### Scenario: First order refused
- **WHEN** venue-service reports Venue Order 1 failed with the reason `Binance refused the order with 400 and code -2010`
- **THEN** the Exchange is in `VENUE_ORDER_FAILED`, the stored order is `FAILED` with that reason, the Exchange reads as Exchanging with `delayed` true, and nothing more is published

#### Scenario: Re-priced remainder the Venue still refuses
- **WHEN** a re-priced Venue Order passed venue-service's estimate of the minimum notional but is refused by the Venue (400 and -1013) and reported failed
- **THEN** the Exchange stops for an operator as above, the remainder stays owed to the Guest, and none of it is booked as Margin

### Requirement: Each conversion wait has a timeout, then an operator
The wait for an order's result SHALL end after `EXCHANGE_VENUE_ORDER_TIMEOUT`, 30 minutes by default. The wait for its Posting's result SHALL end after `EXCHANGE_POSTING_TIMEOUT`. Past one, an Activity SHALL move the Exchange to that step's `_FAILED` Stage and log at ERROR that it waits for an operator. The guest read SHALL answer `delayed` true. The Workflow SHALL keep waiting and apply a later result as before the timeout.

#### Scenario: No order result in time
- **WHEN** no result for Venue Order 1 arrives within the order timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `VENUE_ORDER_FAILED`, reads as Exchanging with `delayed` true, the stored order is still `REQUESTED`, and the Workflow is still running

#### Scenario: Late completed order
- **WHEN** a completed result for that order arrives after the timeout
- **THEN** the Exchange moves to `VENUE_ORDER_COMPLETED` and on, as for a result in time, and `delayed` is false

#### Scenario: Late failed order
- **WHEN** a failed result for that order arrives after the timeout
- **THEN** the Exchange stays in `VENUE_ORDER_FAILED`, the stored order becomes `FAILED`, and nothing more is published

#### Scenario: No fill Posting result in time
- **WHEN** no result for the Posting of Venue Order 1 arrives within the Posting timeout
- **THEN** the Exchange is in `VENUE_ORDER_POSTING_FAILED` with `delayed` true, and a later `POSTED` moves it to `VENUE_ORDER_POSTING_COMPLETED` and the conversion goes on

#### Scenario: Invalid order timeout
- **WHEN** `EXCHANGE_VENUE_ORDER_TIMEOUT` is zero or negative
- **THEN** the service does not start

### Requirement: The Status stays Exchanging throughout the conversion
Every Venue Order and fill Posting Stage SHALL read as Exchanging. No Stage change of the conversion SHALL publish a Status change.

#### Scenario: No Status published
- **WHEN** an Exchange goes through two Venue Orders and their Postings
- **THEN** it reads as Exchanging throughout and no Status change is published after the one to Exchanging

### Requirement: Conversion results are applied once per order
The Workflow SHALL apply only the first result whose reference is that of the order, or of the order's Posting, that it waits on. A result for another reference, a redelivered result, or a result after one was applied SHALL change nothing. A result that arrives before the Workflow waits on its reference SHALL be kept and applied when it does. Each Activity of the conversion SHALL be given the order's number and SHALL change nothing once that order has left the step. A re-priced order enters the same Stages again, so the number, not the Stage history, tells a step already taken.

#### Scenario: Same order result consumed twice
- **WHEN** the same completed result for Venue Order 1 is consumed twice
- **THEN** the Exchange passes `VENUE_ORDER_COMPLETED` once for order 1 and one Posting request for order 1 is published

#### Scenario: Result of an earlier order redelivered
- **WHEN** the Workflow waiting on Venue Order 2 receives the result of Venue Order 1 again
- **THEN** it changes nothing and keeps waiting

#### Scenario: Apply Activity run twice for a re-priced order
- **WHEN** the Activity that applies the result of Venue Order 2 runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: Business tests play the conversion as events
The business tests SHALL take an Exchange through the sweep Posting, then read each Venue Order request exchange-service publishes and publish venue-service's result. They SHALL read each fill Posting request and publish ledger-service's result, each as the acting service would. They SHALL assert on what the public API answers, the requests published and the Status topic.

#### Scenario: Partly filled order re-priced end to end
- **WHEN** a business test plays Venue Order 1 partly filled with a tradable remainder, its Posting, then Venue Order 2 filled with a leftover finer than the step, and its Posting
- **THEN** two Venue Order requests and two Posting requests were published with the references and entries above
- **AND** the public API answers Exchanging with `delayed` false, and no Status change was published after the one to Exchanging

#### Scenario: Failed order end to end
- **WHEN** a business test publishes a failed result for Venue Order 1
- **THEN** the public API answers Exchanging with `delayed` true and no Posting request is published for the order
