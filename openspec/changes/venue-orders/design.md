# Design

## Context

venue-service already has the pieces for its quotes, funding addresses and deposit watches (#7, #10, #23):
- a Binance Feign client with a signing interceptor;
- a standard aggregate with its state machine (`DepositWatch`);
- a Kafka consumer base (`PayloadValidatingConsumer`) with one dead-letter binding;
- the Namastack outbox, sent through `VenueOutboxHandler`.

custody-service's transfers (#22) are the first implementation of ADR-0022: record, claim, commit the attempt, look up before any resend, and settle in a second transaction. A Venue Order is the same kind of operation. Binance's order endpoints are `POST /api/v3/order`, `GET /api/v3/order` and `GET /api/v3/myTrades`. They are signed, but they are not under `/sapi/`, which is the only prefix the interceptor signs today.

## Goals / Non-Goals

**Goals:**
- Place each request at most once per client order ID, and settle it from Binance's own record.
- Report fills, remainders, proceeds and fees in `CryptoAmount` terms.

**Non-Goals:**
- Re-pricing an unfilled remainder; exchange-service sends a new request for that.
- Limit orders.
- Polling Binance for an order that is not yet final. That would need a scheduled job, and a job departing from the standard's attempt rule needs an ADR.
- Withdrawals (#27).
- exchange-service's side of the contracts.
- Checking the order behaviour against the Binance test environment (#47).

## Decisions

### 1. A MARKET order
On a floating rate (ADR-0003) the trade happens at the current price, so a MARKET order is used. A limit order would need a price from exchange-service and its own expiry handling.

The order takes the market's direction from the six markets the quote adapter already lists (`BinanceVenueAdapter.MARKETS`):
- **Selling the market's base Asset**: SELL with `quantity`. The quantity is rounded down to the `LOT_SIZE` `stepSize`, read from `exchangeInfo` just before the placement, because Binance refuses a quantity off the step.
- **Selling the quote Asset**: BUY with `quoteOrderQty`. Binance spends up to that amount itself, and our quote Assets (USDT, USDC, BTC) have at most 8 decimals, which is within Binance's quote precision.

A rounded quantity of zero is refused before any call, as `Rejected`.

### 2. ADR-0022 as custody-service applies it
- **Steps**:
  1. `VenueOrderService.handle` records or resumes the order with a claim (`VenueOrderCommandHandler.record`, one transaction).
  2. If an earlier attempt was recorded, it looks the order up.
  3. It commits the attempt and a fresh claim (`recordPlacementAttempt`).
  4. It places the order.
  5. It settles in another transaction (`complete` or `fail`, through the outbox).
- **Giving the claim up**: a `HeldClaim` try-with-resources gives the claim up when an exception leaves the order in flight, as custody-service's does (see the learnings).
- **Client order ID**: the order's public ID, 36 characters, which fits Binance's `^[\.A-Z\:/a-z0-9_-]{1,36}$`.
- **Vendor calls have no `@Retryable`**: retries go through the binder only, so the claim covers a bounded number of calls.

**Binance is a weaker last guard than BitGo.** Binance's `newClientOrderId` is unique only among open orders. A MARKET order is never open for long, so Binance would accept a second placement with the same ID once the first has filled. "Placed once" therefore rests on two things: the committed claim, and the look-up by `origClientOrderId` before every resend. Binance's duplicate refusal (-2010) only matters while an order is still open, which is why a -2010 on a resend is not a proven refusal.

### 3. Binance's answers as a sealed `VenuePlacement`
Following learning #22, each answer the domain must tell apart has its own type:

| Type | Meaning |
| --- | --- |
| `Placed(VenueFill)` | Final status with its fill |
| `Rejected(reason)` | A 400 with a code other than -2010, a REJECTED status, or a quantity below one step |
| `RejectedMaybeDuplicate(reason)` | A 400 with -2010 |

Every unknown outcome is an exception that leaves the order in flight:

| Cause | Exception |
| --- | --- |
| 5xx, timeout, unreadable answer, not-final status, fee in another coin | `VenueUnavailableException` |
| 401, 403 and other 4xx | `VenueRefusedException` |
| 429 or 418 | `PlacementNotTakenException`, which forgets the attempt when no earlier one was made |

`RejectedMaybeDuplicate` fails the order only on a first attempt.

The look-up returns `Optional<VenuePlacement>`:
- An empty result comes from a 400 with -2013 (NO_SUCH_ORDER).
- A found order whose status is final has its trades read from `myTrades?orderId=`, since `GET /api/v3/order` carries no commissions.
- After a placement, the `FULL` response's `fills` give the commissions directly.

The adapter reads Binance's `{code,msg}` error body from the `FeignException`, and passes only the code on.

### 4. Amount rules in the domain
`VenueFill` holds Binance's raw figures for the order. The rounding is done in the domain, in `VenueOrder.complete`:
- **Amount sold**: `executedQty` for a SELL, `cummulativeQuoteQty` for a BUY. Rounded up, so the remainder is never overstated.
- **Proceeds**: `cummulativeQuoteQty` for a SELL, `executedQty` for a BUY. Rounded down, so the proceeds are never overstated.
- **Fee**: the sum of the commissions in the received Asset. Rounded up, so the fee is never understated.
- **Remainder**: the amount requested minus the amount sold.
- **Price**: proceeds / sold, at `MathContext.DECIMAL64` with trailing zeros stripped. It is absent when nothing was sold.

Proceeds are gross, before the fee, so the Ledger can post the trade and the fee separately.

### 5. Claim and retry budget
- **One delivery's calls**: at most four Binance calls, 2 s connect plus 5 s read each:
  - query order;
  - myTrades;
  - exchangeInfo;
  - place.

  The calls before and after the attempt commit are covered by separate claims, so `application.venue-order.claim` is 30 s.
- **The binding** (`placeVenueOrder-in-0`): `max-attempts: 5`, back-off 1 s × 3 up to 30 s, so the waits are 1, 3, 9 and 27 s (40 s, more than the claim).
- **Polling**: `max.poll.records: 1`.
- **Test profiles**: the same shape, scaled down (claim 3 s; back-off 200 ms × 3, so 0.2, 0.6, 1.8 and 5.4 s), and pinned by a business test that seeds a row holding a live claim.

### 6. Messaging plumbing
- The existing `DeadLetterConsumer` component becomes a base class with one component per dead-letter binding, as in custody-service.
- A `MessagingConfiguration` adds the `DlqPartitionFunction` that places dead letters by key, for both topics.
- `OutboxEventPublisher` gains a `VenueOrderSettled` case.
- `EventRouting` gains the inbound and outbound entries.

### 7. Signing
The interceptor signs a path when it starts with `/sapi/` or is one of the signed `/api/v3/` paths (`order`, `myTrades`). Feign sends the POST's parameters in the query string, which Binance accepts, so the existing query-line signing holds.

## Risks / Trade-offs

- **[Risk]** Binance accepts a reused client order ID once the first order has filled. → The claim and the look-up before every resend, as in Decision 2. The behaviour is checked in the Binance test environment (#47).
- **[Risk]** The account pays fees in BNB, which would dead-letter every order. → Pay-fees-in-BNB must stay off on the trading account. A dead letter makes the problem visible, rather than a wrong fee being recorded.
- **[Trade-off]** An order Binance leaves NEW past the bounded attempts is dead-lettered rather than polled. → This is rare for MARKET orders. Replaying the dead letter settles it through the look-up.
- **[Trade-off]** Rounding to the Asset's decimals leaves dust on the Venue that the Ledger does not see. → It is reconciled later (out of scope for v1), and the rounding always errs toward holding more than recorded.

## Migration Plan

`V2__25_create_venue_order.sql` adds `venue_order` and `venue_order_status_history`; nothing existing changes. Rollback means removing the bindings. No data needs migrating.
