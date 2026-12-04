# Tasks

## 1. venue-service: the tradable remainder

- [x] 1.1 `VenueOrderSettledEvent` gains `@Nullable CryptoAmountResponse tradableRemainder`, last, keeping the old 15-argument constructor; `VenueOrderContractFixtures` gains completed results with a tradable remainder; verify `venue-service-api` tests pass
- [x] 1.2 `VenueFill` takes a non-negative `tradableRemainder`; `VenueOrder.complete` stores it rounded down to the Asset and capped at the remainder; `VenueOrderSettled` carries it; verify `VenueOrderTest` and `VenueFillTest` cover rounding, the cap and a negative figure
- [x] 1.3 Flyway `V4__26_add_venue_order_tradable_remainder.sql`, entity, entity mapper and event mapper carry the figure; verify `VenueOrderEntityMapperTest`, `VenueOrderEventMapperTest` and `VenueOrderRepositoryAdapterIntegrationTest` round-trip it
- [x] 1.4 `BinanceResponses.Order` reads `origQty`; `BinanceOrderAdapter` sets the tradable remainder (FILLED zero; base `origQty - executedQty`, missing `origQty` unknown; quote amount less `cummulativeQuoteQty`) on `place` and `find`; the order stubs answer `origQty`; verify `BinanceOrderAdapterIntegrationTest` covers every venue-orders scenario on the tradable remainder
- [x] 1.5 `VenueOrderBusinessTest` and `PlaceVenueOrderConsumerIntegrationTest` expect the tradable remainder in published results; verify `./gradlew :venue-service:check` passes

## 2. exchange-service domain: Stages, the copy of each order, events

- [x] 2.1 Six new Stages in `Exchange.Stage` and `ExchangeStage` (api), all Exchanging, the transitions in `STATE_MACHINE`, `isDelayed`, `fitOf` and `depositProgress`; verify the Stage-to-Status and transition tests in `ExchangeTest` list exactly the delta's table
- [x] 2.2 `VenueOrder` value object (state, figures, `leftover()`, `posts()`), `VenueOrderResult` with its guards, `VenueOrderOutcome`, `VenueOrderTimeout`, `VenueOrderCap`; verify their unit tests (guards, leftover, a cap outside 1–99, a non-positive timeout)
- [x] 2.3 `Exchange.venueOrders`; methods to request order `n` (amount from the sweep or order `n - 1`, reference with the number), settle it, fail it by timeout, stop at the cap, request, apply and time out its Posting; events `VenueOrderRequested` and `VenueOrderPostingRequested`; verify `ExchangeTest.WhenConverting` covers each, at `n = 1` and `n = 2`, and the Stage history after a re-priced order
- [x] 2.4 `ExchangeCommandHandler` gains `requestVenueOrder`, `applyVenueOrder` (returning `ConversionStep`), `venueOrderTimedOut`, `requestVenueOrderPosting`, `applyVenueOrderPosting` and `venueOrderPostingTimedOut`, each idempotent on `n`, with ERROR lines for each operator stop; verify `ExchangeCommandHandlerTest.ConversionTests` covers each, run twice at `n = 2`, and the cap stop run twice
- [x] 2.5 `VenueOrderSettledHandler` and `ExchangeWorkflowSignals.venueOrderSettled`; verify `VenueOrderSettledHandlerTest`

## 3. exchange-service infrastructure: persistence, outbox, inbound

- [x] 3.1 Flyway `V7__26_add_exchange_venue_orders.sql`, `VenueOrderJson`, the entity and its mapper; verify `ExchangeEntityMapperTest` and `ExchangeRepositoryAdapterIntegrationTest` round-trip two orders
- [x] 3.2 `ExchangeEventMapper` maps `VenueOrderRequested` to `PlaceVenueOrderCommand` and `VenueOrderPostingRequested` to the Posting request (fill, fee and Margin entries, zeros left out); `OutboxEventPublisher` routes both; the outbound route `PlaceVenueOrderCommand`; verify `ExchangeEventMapperTest`, `OutboxEventPublisherTest` and `ExchangeOutboxHandlerIntegrationTest`
- [x] 3.3 `VenueOrderResultMapper` and `VenueOrderResultConsumer` with the `venueOrderResult` binding, its dead-letter topic and its place in the dead-letter consumer; verify `VenueOrderResultMapperTest`, `VenueOrderResultConsumerTest` and `VenueOrderResultConsumerIntegrationTest` (signal, closed Workflow, each contract break dead-lettered and counted)
- [x] 3.4 `ExchangeProperties` and `ExchangeCreationConfiguration` read `venue-order-timeout` and `max-venue-orders`; `application.yml` and the test profiles set them; verify `ResultTimeoutPropertiesIntegrationTest` (or a new properties test) refuses a non-positive timeout and a cap of 0 or 100, and every properties test still starts

## 4. exchange-service Workflow

- [x] 4.1 `VenueOrderSignal`, its mapper, the `venueOrderSettled` signal method and `TemporalExchangeWorkflowSignals.venueOrderSettled`; verify `TemporalExchangeWorkflowSignalsTest` and the signal mapper test
- [x] 4.2 `VenueOrderActivities` and `VenueOrderPostingActivities` with their implementations, registered in `TemporalConfiguration`; verify their unit tests
- [x] 4.3 `ExchangeWorkflowImpl.run` stops on a refused sweep Posting and otherwise runs the conversion loop (cap, STOP, POST_THEN_REPRICE, POST_THEN_END, REPRICE, END), replacing `TODO(#26)` with `TODO(#28)` and `TODO(#40)`; verify `ExchangeWorkflowImplTest` covers: the first order requested; a partial fill re-priced; an order with no Posting; the end; a failed order; a refused fill Posting; the cap; a timeout with a late completed and a late failed result; a redelivered result of an earlier order; a result before the wait

## 5. Business tests and docs

- [x] 5.1 `ExchangeConversionBusinessTest` plays a partly filled order re-priced with a step leftover, and a failed order, through Kafka, with helper steps in `ExchangeBusinessTestHelper`; `ExchangeSweepBusinessTest` asserts the first Venue Order request after the sweep Posting; verify both pass under `make check-changed`
- [x] 5.2 `docs/agents/harness.md` describes the conversion in exchange-service's row and the tradable remainder in venue-service's; `CONTEXT.md` needs no new term; verify by reading the rows against the specs
- [x] 5.3 Run `make check-changed` and verify it exits 0

## 6. Review fixes

- [x] 6.1 `BinanceOrderAdapter` reports as tradable only a remainder of at least one step worth the market's minimum notional at the last price (read only when something is left, after the order exists); verify `BinanceOrderAdapterIntegrationTest` covers both sides, the boundary, the look-up and an unreadable price
- [x] 6.2 `ExchangeConversionBusinessTest` asserts the Status topic; the conversion unit tests move into `ExchangeCommandHandlerTest` and `ExchangeTest`, handler tests no longer assert a return value beside interactions, and `VenueOrderTimeoutTest` is its own class

## Workflow follow-up

- Review with fresh agents, record learnings, archive the change, open the pull request and merge (steps 4 to 8 of `/issue-to-pr`).
