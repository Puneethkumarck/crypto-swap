## Context

venue-service (#7) answers quotes over an internal route and holds the Binance credentials. It has no Kafka, no outbox, no scheduled job and no table yet. ADR-0014 puts every asynchronous request and result between services on Kafka, written through the publisher's outbox and keyed by the Exchange ID, with Spring Kafka's error handler, bounded retries and a dead-letter topic per consumed topic. The Architecture standard fixes the shapes for the rest: Namastack Outbox 2.0.0, one `{Service}OutboxHandler` sending through Spring Cloud Stream's `StreamBridge` to the route `EventRouting` names, listeners extending `PayloadValidatingConsumer`, a `DlqMetrics` gauge, ShedLock jobs. Where the ADR and the standard differ, the ADR wins (ADR-0010).

## Goals / Non-Goals

**Goals:**
- The funding-address query and its client method.
- The watch command, its idempotent handling, the poll of Binance's deposit history and the credited event, through the outbox.
- The messaging plumbing every later venue-service consumer reuses: binder, outbox, routing, validating consumer, dead letters and their gauge.

**Non-Goals:**
- exchange-service's side (publishing the command, reading the event): its own ticket.
- Rejected or wrong deposits (Binance status 2, 7): an operator matter (#35). The watch stays open; nothing is published.
- A deadline on a watch, or a "taking longer than usual" event: not asked for, and a deadline would contradict reporting a late credit.
- The alert rule itself: v1 has no deployment configuration in the repository. The gauge it reads is in scope.

## Decisions

**Funding address: one signed read per query, no cache.** `GET /sapi/v1/capital/deposit/address?coin=..&network=..`, network from the Asset as `networkOf` already does (BTC, ETH). Retried like the other reads; the controller wraps it in a `WebAsyncTask` with its own budget (`application.funding-address.timeout`, 10 s), for the reason the quote has one (learning from #7: three tries of 2 s + 5 s outlast the client's 13 s). A non-empty `tag`, an empty address or another coin is "an answer we cannot use" (ADR-0019): 503. Caching was rejected: the address rarely changes, but a stale one loses a sweep, and the query is made once per Exchange.

**The watch is an aggregate in MySQL; the listener never calls the Venue.** `DepositWatch(id, exchangeId, idempotencyReference, asset, transactionHash, status WATCHING|CREDITED|FAILED, requestedAt, creditedAmount, creditedAt, failedChecks, version)`, shaped like custody-service's `DepositAddress` (record with a package-private builder, guarded transitions, JPA entity and adapter in `infrastructure.db`). The listener only records the watch, so a slow Venue never holds a Kafka record or a transaction. Considered: checking the Venue in the listener and retrying the record until credited; rejected, because a late credit would exhaust the bounded retries and dead-letter a healthy request.

**Idempotency by a unique reference.** `uq_deposit_watch_reference` on `idempotency_reference`. The command handler looks the reference up first: same Exchange, Asset and hash → log and return; anything else → `IdempotencyException`, wrapped as non-retryable, so the record dead-letters at once. Two deliveries racing past the lookup make the second insert fail on the constraint; that failure is rethrown as retryable, and the retry finds the first watch. Records are keyed by the Exchange ID, so one Exchange's deliveries reach one consumer in order and the race is rare.

**The poll is a ShedLock job that holds no logic.** `DepositCreditPollJob` in `application.job`, `@Scheduled(fixedDelayString = application.schedule.deposit-credit-poll.fixed-delay)` (PT30S) and `@SchedulerLock`. It takes the next page of open watches (100, in the order they were opened, after the last one it asked about, wrapping round), so watches that never credit cannot starve newer ones, and hands each to `DepositCreditService.check(watchId)`. The service asks the `VenueDeposits` port outside any transaction, then `DepositWatchCommandHandler.credit(...)` reloads the watch, closes it, saves it and publishes the event in one transaction. Time is read from the injected `Clock` (ADR-0011).

**What counts as credited, and what counts as a failure.** The adapter asks `GET /sapi/v1/capital/deposit/hisrec?coin=..&txId=..&startTime=..&endTime=..`, the window from a week before the request (so a request consumed late still finds the deposit) to the earlier of now and 89 days later (the endpoint refuses wider windows and defaults to the last 90 days). It keeps entries whose `txId` equals the hash ignoring case and whose `network` is the Asset's. No entry or any entry not yet credited: pending. Every entry status 1 or 6: credited, amount the sum. The standard's job rule says to count attempts per item and stop at `max-attempts`; counting "not credited yet" would end a watch before a late credit, so only failures specific to the watch count: a credited amount that is not a positive amount of the Asset. Failures of the whole Venue (unavailable, rate-limited, refused) count against no watch, so an outage does not fail every open watch, and they end the poll run, so an outage or a 429 costs one call per poll. This departs from the standard's scheduled-jobs rule; ADR-0021 (proposed) records it. `failedChecks` reaching `application.schedule.deposit-credit-poll.max-attempts` (5) marks the watch FAILED and logs at ERROR.

**Outbox and routing as the standard gives them.** `OutboxEventPublisher` in `infrastructure.stream` implements `EventPublisher<DepositCreditedEvent>` (the domain's event, mapped to the `-api` contract) under `MANDATORY` propagation and calls `outbox.schedule(contract, exchangeId)`. The standard's sample keys by the aggregate's public id; ADR-0014 keys by the Exchange ID, and the Exchange ID is what this record carries. `VenueOutboxHandler` sends with `StreamBridge` and the `KafkaHeaders.KEY` header to the route `EventRouting` gives for the payload type, and throws if the send fails; its `@OutboxFallbackHandler(FAIL)` logs and counts `outbox.records.failed`. Tables `venue_outbox_record`, `venue_outbox_instance`, `venue_outbox_partition` come from Namastack's MySQL DDL with the prefix, schema initialisation off. Namastack's own Jackson serializer (Jackson 3) stores the payload.

**Consumer: Spring Cloud Stream's Kafka binder.** The binder runs on Spring Kafka's listener container and error handling, which is what ADR-0014 names, so the standard's binder is kept. `watchDeposit` is a `Consumer<WatchDepositCommand>` bean extending `PayloadValidatingConsumer`; binding `watchDeposit-in-0`, group `venue-service`, `max-attempts: 3`, `enable-dlq: true`, `dlq-name` the topic plus `-dlq`, `NonRetryableMessageException` and Spring's `MessageConversionException` listed as not retryable, so a malformed or invalid record dead-letters after one attempt. Considered: a plain `@KafkaListener` with `DefaultErrorHandler` and `DeadLetterPublishingRecoverer`; equivalent behaviour, but a departure from the standard that no ADR asks for.

**Dead-letter gauge.** `DlqMetrics` in `infrastructure.stream` registers `messaging.dlq.messages{queue=<dlq topic>}` and refreshes it every minute from Kafka's admin client (end offsets minus start offsets over the topic's partitions). A missing topic reads 0.

**Topics and contracts.** `VenueTopics` in `venue-service-api` holds the unprefixed names: `venue-watch-deposit-commands`, its `-dlq`, and `venue-deposit-watch-status-notifications` (the standard's `{service}-{verb}-commands` and `{service}-{aggregate}-status-notifications`). The prefix is `application.resource-name-prefix` (empty by default, `test-` in tests). `WatchDepositCommand(UUID exchangeId, String idempotencyReference, Asset asset, String transactionHash)` with Bean Validation; `DepositCreditedEvent(UUID exchangeId, String idempotencyReference, Asset asset, String transactionHash, CryptoAmountResponse amount, Instant creditedAt)`, `creditedAt` being when venue-service saw the credit.

**Tests.** `TestcontainersConfiguration` adds the Kafka container. The deposit-history stub definition uses WireMock scenarios: a script is a list of (answer, polls) steps, each poll moving the scenario on, the last step held. Business tests publish the command with a `KafkaTemplate` built in the test from the container's bootstrap servers and read the result topic with a plain consumer, asserting the key; the poll delay is short in the test profile.

## Risks / Trade-offs

- [Spring Cloud Stream 5.1 and Namastack 2.0.0 on Boot 4.2 are new to this repo] → the first task wires them and proves a context start and a round trip before any feature code.
- [Binance status codes, network names and the hash format in `txId` are from the docs, not a sandbox] → marked unverified until #47, as the quote's network codes are.
- [Polling costs one weighted request per open watch per poll] → weight 1 each, open watches are few (one per Exchange in flight); the page size bounds a poll.
- [A deposit rejected by the Venue keeps its watch open for ever] → logged and left to operators (#35); the watch is cheap.

## Migration Plan

Additive: a new route, new topics and venue-service's first migration (`V1__23_create_deposit_watch_and_outbox.sql`: watch, outbox and ShedLock tables). No consumer exists yet for the result topic, so nothing breaks before exchange-service adopts it.

## Open Questions

None that block this change.
