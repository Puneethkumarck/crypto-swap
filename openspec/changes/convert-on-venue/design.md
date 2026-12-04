# Design

## Context

#24 left the Exchange Workflow ending at the sweep Posting (`ExchangeWorkflowImpl.run`, `TODO(#26)`). venue-service (#25) already consumes `PlaceVenueOrderCommand`, places one MARKET order per reference and reports `VenueOrderSettledEvent`. `BinanceOrderAdapter` rounds a base-side amount down to the market's step and sends `quantity`. A quote-side amount goes as `quoteOrderQty`. Every final order is reported as completed with `sold` and `unfilled = amount - sold`.

The user's decision on #26 (2026-12-04) settles how conversion ends, who owns the unsold leftover, and the cap. The defaults in the earlier hand-off comment cover the rest. See proposal.md for the motivation.

## Goals / Non-Goals

**Goals:**
- Follow the #24 shape at every step:
  - a triplet of Stages;
  - an Activity that changes the Stage and writes the outbox in one transaction;
  - a signal and a wait with a timeout, then an operator.
- Every step is idempotent on the order number, because a re-priced order re-enters its Stages.
- venue-service alone decides what remainder is tradable. exchange-service never guesses it.

**Non-Goals:**
- The operator's retry of a failed order, a refused Posting or a cap stop (#40), and the payout (#28).
- Showing Venue Orders in the Ops Console (#45). The copy is stored so it can be.

## Decisions

### venue-service: the tradable remainder
- `VenueFill` gains `tradableRemainder`, a raw figure that is not negative. `BinanceOrderAdapter.placementOf` sets it for both `place` and `find`:
  - status FILLED: zero;
  - selling the base Asset: `origQty - executedQty`, where `origQty` comes from the order answer. The step is read only when placing, never when looking an order up, so the answer's own figure is the one both paths have. A missing `origQty` on a non-FILLED order is an unknown outcome (`VenueUnavailableException.unexpectedAnswer`), never zero;
  - selling the quote Asset: the order's amount less `cummulativeQuoteQty`.
  - then, when that is positive, it must be one a further order can sell (the decision: "step size and minimum notional"). The adapter reads the market's `LOT_SIZE` step and `NOTIONAL` minimum (`exchangeInfo`) and the last price (`ticker/price`), as a quote does. Selling the base Asset, the remainder is rounded down to the step and kept when it is worth at least the minimum at that price. Selling the quote Asset, it is kept when it is at least the minimum and buys at least one step at that price. Otherwise it is zero, and exchange-service books it as Margin. The reads come only after the order exists, so a failure to make them leaves the outcome unknown: the order stays in flight and is looked up, never settled with a guessed figure. The price is the last one, while Binance applies the minimum to a MARKET order at its average price, so the check is an estimate: a remainder that passes it and is still refused fails the next order, and the Exchange stops for an operator.
- `BinanceResponses.Order` gains `origQty`. Binance's FULL new-order answer and its query-order answer both carry it. This comes from Binance's documented response shape; Context7's quota was spent, so the documentation was not checked again. The sandbox check (#47) will confirm it.
- `VenueOrder.complete` stores `tradableRemainder = min(roundedDown(raw, sendAsset), unfilled)`, so it is never more than the remainder.
- The figure goes into a nullable `tradable_remainder DECIMAL(38,18)` column (Flyway `V4__26_...`), `VenueOrderSettled` and `VenueOrderSettledEvent.tradableRemainder` (`@Nullable`, last component).
- The event keeps its old 15-argument constructor, delegating with `null`, so a japicmp comparison sees only additions.

### exchange-service: Stages and transitions
- Six new Stages, all Exchanging: `VENUE_ORDER_{TRIGGERED,COMPLETED,FAILED}` and `VENUE_ORDER_POSTING_{TRIGGERED,COMPLETED,FAILED}`. The transitions are those the exchange-workflow delta lists.
- Only entering `VENUE_ORDER_TRIGGERED` and `VENUE_ORDER_POSTING_TRIGGERED` publishes anything: the request. Every other transition is `noAction()`.
- `VENUE_ORDER_FAILED` stands for four things: a failed result, a timeout, a late failed result after a timeout, and a cap stop. A cap stop is a `VENUE_ORDER_FAILED` with no order requested, as `SWEEP_FAILED` with no sweep transfer is for #24. The ERROR log line says which.
- `isDelayed` covers both new `_FAILED` Stages.
- `ExchangeStage` in `exchange-service-api` mirrors the enum, so its fixtures and the Ops Console mapping take the new names.

### exchange-service: the copy of each order
- `Exchange.venueOrders`: an ordered `List<VenueOrder>` value object in `domain.exchange.model.core`. Its fields:
  - `number` and `reference`;
  - `amount`, in the Asset sent, and `receiveAsset`;
  - `state`, one of `REQUESTED`, `COMPLETED`, `FAILED`;
  - once settled: `venueOrderReference`, `sold`, `unfilled` and `tradableRemainder` (all in the Asset sent), `proceeds` and `venueFee` (in the Asset received), and `failureReason`.
- The list is stored as one `venue_orders` JSON column (Flyway `V7__26_...`), as the sweep is (learnings: a nested value object is a JSON column). Amounts are kept as decimal strings.
- `VenueOrder.leftover()` is `unfilled - tradableRemainder`: what can never sell.
- `VenueOrder.posts()` is whether `sold` or `leftover()` is positive.

### exchange-service: references and amounts
- An order's reference is `{exchangeId}:VENUE_ORDER_TRIGGERED:{n}`: 59 characters plus the digits. With the cap bounded to 1–99 it fits the command's 64.
- A Posting's reference is `{exchangeId}:VENUE_ORDER_POSTING_TRIGGERED:{n}`, within ledger-service's 128.
- Order 1 sells the completed sweep's amount. That is the amount received, all of which the sweep Posting moved to `VENUE`.
- Order `n + 1` sells order `n`'s `tradableRemainder`.

### exchange-service: the fill Posting carries the Margin leftover
- The leftover of each order is booked in that order's own Posting, beside its fill. There is no separate Margin Posting with Stages of its own.
- A separate Posting would need another triplet, wait and timeout (learnings, #21) for entries that belong to the same order. Folding the leftover in keeps one request per order.
- Each order's leftover is booked in its own Posting. Order 1's step dust `amount - origQty` is booked there, and the last order books its whole unsold remainder. So the orders' amounts sold and leftovers add up to the swept amount, with no total kept across orders.
- Entries come from `ExchangeEventMapper.toPostingRequest(VenueOrderPostingRequested)`. A zero figure gets no entries, so every amount is positive, and the description is `Venue Order {n}`.
- An order that sold nothing and has no leftover gets no Posting, and the next order follows at once.

### exchange-service: Activities and the Workflow
- `VenueOrderActivities`, each method taking the order number `n`:
  - `requestVenueOrder(id, n)` returns a `@Nullable ResultWait`. When order `n` is already recorded it changes nothing and returns that order's wait. When `n` is past the cap it stops the Exchange, or finds it already stopped, and returns null. Otherwise it records order `n` and publishes the command, provided the Exchange is at a point that allows it: `SWEEP_POSTING_COMPLETED` for `n = 1`, and for a later order, order `n - 1` completed with a tradable remainder and its Posting recorded or not needed. Anywhere else it throws `IllegalStateException`, which the Activity retries.
  - `applyVenueOrder(id, n, result)` returns a `ConversionStep`: `POST_THEN_REPRICE`, `POST_THEN_END`, `REPRICE`, `END` or `STOP`. The step is derived from order `n`'s stored state, so a re-run answers the same.
  - `venueOrderTimedOut(id, n)` fails the step only when the Stage is `VENUE_ORDER_TRIGGERED` and order `n` is the last and still `REQUESTED`.
- `VenueOrderPostingActivities` has `requestVenueOrderPosting(id, n)`, `applyVenueOrderPosting(id, n, outcome)` and `venueOrderPostingTimedOut(id, n)`. The guard is "order `n` is the last one and the Stage is the Posting's", never `hasBeen`.
- The Workflow loop:

  ```
  if postSweep(...) != POSTED: return            // TODO(#40)
  for n = 1;; n++:
    wait = venueOrders.requestVenueOrder(id, n); if wait == null: return   // cap
    result = await(wait, orderResults, answers(wait.reference()), () -> venueOrderTimedOut(id, n))
    step = venueOrders.applyVenueOrder(id, n, result)
    if step == STOP: return                     // TODO(#40)
    if step is POST then:
      outcome = postVenueOrder(id, n)
      if outcome == REFUSED: return             // TODO(#40)
    if step ends conversion: return             // TODO(#28): pay out
  ```

  `ConversionStep` is a pair of answers: does a Posting follow, and does a further order follow. `applyVenueOrder` returns it so the Workflow branches without reading the database.

  A result whose Assets are not the order's (sold, remainder or tradable remainder outside the Asset sent, proceeds or fee outside the Asset received) is refused by `VenueOrder.settled`. The consumer's mapper checks the same against the contract's own Assets and dead-letters such a record first, so the refusal in the domain is only reached by a result whose Assets match the contract but not the order. That Activity then fails and Temporal retries it without end, as every Activity of the Workflow is retried: the wait has ended, so no timeout stops the Exchange, which stays in `VENUE_ORDER_TRIGGERED` with the failing Activity in the Workflow's history for an operator. venue-service builds every figure from the order it was sent, so this needs a bug on its side.
- `VenueOrderSignal` holds the reference, the outcome and the figures. A new signal method, `venueOrderSettled`, appends it to its own list, matched by reference as the other results are.
- A redelivered result of order 1 never answers order 2's reference.

### exchange-service: inbound and outbound
- `VenueOrderResultConsumer`, binding `venueOrderResult`, reads `${RESOURCE_NAME_PREFIX:}venue-venue-order-status-notifications` and has its own `-dlq`. It is configured as `venueCredit` is: one record per poll, five attempts, the dead-letter consumer's destination list.
- `VenueOrderResultMapper` builds `VenueOrderSettled(exchangeId, reference, VenueOrderResult)`. Missing fields fail with `requireNonNull`. The domain guards in `VenueOrderResult` reject a negative figure, a wrong Asset and `tradableRemainder > unfilled`. Each failure is a contract break and is dead-lettered at once.
- `VenueOrderSettledHandler` signals the Workflow.
- The outbound route is `PlaceVenueOrderCommand` to `${RESOURCE_NAME_PREFIX:}venue-place-order-commands`. `OutboxEventPublisher` maps `VenueOrderRequested` and `VenueOrderPostingRequested`.
- Properties:
  - `application.exchange.venue-order-timeout` is `${EXCHANGE_VENUE_ORDER_TIMEOUT:PT30M}`, with domain type `VenueOrderTimeout`, which must be positive. venue-service settles within its five attempts over more than its claim, about a few minutes.
  - `application.exchange.max-venue-orders` is `${EXCHANGE_MAX_VENUE_ORDERS:5}`, between 1 and 99, with domain type `VenueOrderCap`.

### Alternatives considered
- **Idempotency by `hasBeen(Stage)`**: wrong once a Stage is entered twice; rejected.
- **A separate Margin Posting triplet after the last order**: more Stages and waits for no gain in auditability, since each order's Posting already names the order.
- **Asking the Workflow to read the cap**: Workflow code may not read configuration that can change between replays. The Activity reads it.

## Risks / Trade-offs

- [A Flyway version taken by a parallel branch] → The branch renumbers its `V7` (exchange-service) and `V4` (venue-service) past `main`'s highest after each merge of `main` (learnings).
- [`ExchangeSweepBusinessTest` and the Workflow tests ran to completion after the sweep Posting] → They are updated to answer the first Venue Order, or to assert that it was requested, in task group 5.

## Migration Plan

Both migrations add a nullable column, so the change needs no backfill. An Exchange whose Workflow already completed after the sweep Posting is not converted; such Exchanges exist only in tests before v1 ships.
