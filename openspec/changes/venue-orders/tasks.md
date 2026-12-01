# Tasks

## 1. Contracts

- [x] 1.1 Add `PlaceVenueOrderCommand` (with validation), `VenueOrderSettledEvent`, `VenueOrderOutcome` and the order topic names to `venue-service-api`, plus `VenueOrderContractFixtures` and an `InvalidPlaceVenueOrderCommandProvider` in its test fixtures. Verify with `PlaceVenueOrderCommandTest`, which covers each constraint: a missing field, a blank or long reference, and an amount that is not positive or out of bounds. The same Asset on both sides and more decimals than the Asset has are refused when the command becomes a domain request (`PlaceVenueOrderMapperTest`, `PlaceVenueOrderTest`).

## 2. Domain

- [x] 2.1 Add the `VenueOrder` aggregate:
  - its state machine, external status, status history and `VenueOrderChangeResult`;
  - claim and attempt fields;
  - `complete` applies the rounding rules and `fail` bounds the reason;
  - the `PlaceVenueOrder` and `VenueOrderSettled` domain events, `VenueFill`, `VenuePlacement` and `VenueOrderClaim`;
  - the exceptions: state machine, race, not taken, idempotency.

  Verify with `VenueOrderTest` (transitions, rounding, remainder, price, reason cut, claim) and `StateMachineTest`-style transition tests.
- [x] 2.2 Add the `VenueOrderRepository` port, the `VenueOrderGateway` Venue port and `VenueOrderCommandHandler`: `record`, `recordPlacementAttempt`, `complete`, `fail` and `unclaim`. Verify with `VenueOrderCommandHandlerTest`, which checks saves and publishes with `argThatIsEqualIgnoringTimestamps`.
- [x] 2.3 Add `VenueOrderService` (the ADR-0022 flow with `HeldClaim`). Verify with `VenueOrderServiceTest`, covering:
  - first placement;
  - settled already;
  - look-up found, or not found and never placed again;
  - each `VenuePlacement`;
  - not taken, with the attempt forgotten;
  - an unknown outcome giving the claim up and keeping the attempt.

## 3. Persistence

- [x] 3.1 Add Flyway `V2__25_create_venue_order.sql`, plus `VenueOrderEntity`, its status history embeddable, the JPA repository, `VenueOrderEntityMapper` and `VenueOrderRepositoryAdapter`. The adapter translates the reference constraint into `VenueOrderRaceException`. Verify with `VenueOrderEntityMapperTest` and `VenueOrderRepositoryAdapterIntegrationTest` (round trip, find by reference, duplicate reference).

## 4. Binance adapter and stubs

- [x] 4.1 Make the signing interceptor also sign `/api/v3/order` and `/api/v3/myTrades`. Verify with `BinanceSigningInterceptorTest`.
- [x] 4.2 Add the order calls to `BinanceClient`, the response records, and `BinanceOrderAdapter implements VenueOrderGateway`:
  - market direction, step rounding and the request built;
  - translation of the FULL response, the query plus myTrades, and the error codes.

  Add the stub definitions in the test fixtures (`NewOrderStubDefinition`, `QueryOrderStubDefinition`, `AccountTradesStubDefinition`) with typed `BinanceStubs` methods for a fill, a partial fill, a rejection and order not found. Verify with `BinanceOrderAdapterIntegrationTest`, covering:
  - SELL and BUY;
  - step rounding and a quantity below one step;
  - partial fill;
  - -2010 and -1013 rejected, -1021, 401, 403 and 418 not taken, 408, 409 and -1007 kept for a look-up, -2013 not found;
  - 503, 429, a timeout, and a step that cannot be read before the placement;
  - a not-final status, REJECTED, a BNB fee, and a filled answer without fills.

## 5. Messaging

- [x] 5.1 Add `PlaceVenueOrderConsumer` and its mapper, turn `DeadLetterConsumer` into a base class with one component per dead-letter binding, and add `MessagingConfiguration` (`DlqPartitionFunction`). Update the `application.yml` bindings, `EventRouting` inbound and outbound, the claim property, and both test profiles. Verify with `PlaceVenueOrderConsumerIntegrationTest` (valid, invalid, not a request, and five attempts then a dead letter), `DeadLetterPartitionIntegrationTest` (a dead letter on its key's partition), and the existing `DeadLetterConsumerTest` and `EventRoutingTest`, which still pass.
- [x] 5.2 Add the `VenueOrderSettled` case to `OutboxEventPublisher` with a `VenueOrderEventMapper`. Verify with `OutboxEventPublisherTest` and `VenueOrderEventMapperTest`.

## 6. Business tests

- [x] 6.1 Add `VenueOrderBusinessTest`, driven through Kafka with the Binance stub. It covers:
  - full fill, SELL and BUY;
  - partial fill;
  - rejected;
  - redelivered after it settled;
  - in flight and found by look-up;
  - delivered twice;
  - a seeded live claim;
  - not taken at first, then placed with the same client order ID;
  - unavailable: placed once, then only looked up until dead-lettered and counted;
  - an invalid command.

  Each checks the Binance calls, the shared client order ID and the result record keyed by the Exchange ID. Verify that `make check` passes.

## 7. Docs

- [x] 7.1 Update `docs/agents/harness.md` (the venue-service layout row); `CONTEXT.md` already defines Venue Order. Verify that the row names the Venue Order topics and the stub's order endpoints.

## Workflow follow-up

- Review, record learnings, archive the change and open the pull request (`/work-issue` steps 4 to 8).
