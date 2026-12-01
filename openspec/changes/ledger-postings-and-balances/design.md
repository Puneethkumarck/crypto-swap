# Design

## Context

ledger-service is the fifth backend service (ADR-0008) and the first to consume Kafka and publish through an outbox. compliance-service (#11) is the nearest template: the same three modules, route admission (ADR-0017), management port (ADR-0018), error bodies and test fixtures. Three sibling tickets (#17, #20, #23) add outboxes and consumers to other services at the same time; domain code is not shared (ADR-0008), so each service carries its own copy of the building blocks.

## Goals / Non-Goals

**Goals:** the build and harness of a new service; the Ledger's accounts and the balance rule; Posting requests in and results out over Kafka, idempotent, with bounded retries and a dead-letter topic; balance and Posting queries.

**Non-Goals:** publishing Posting requests (exchange-service, later tickets); reconciliation against the vendor and the Venue (out of scope in #3); fiat valuation; operator access to ledger-service (ADR-0017 leaves it open; the Ops Console reads through exchange-service).

## Decisions

### Messaging: Spring Cloud Stream's Kafka binder, Namastack outbox

The Architecture standard publishes through Namastack Outbox and an `@OutboxHandler` that sends with `StreamBridge`, and consumes through `PayloadValidatingConsumer` on a Spring Cloud Stream binding. `harness.md` lists Spring Cloud Stream and Namastack as deferred "until a ticket uses them; add each back from the standard". This ticket adds them back. ADR-0014 asks for "Spring Kafka's error handler with bounded retries and a dead-letter topic per consumed topic". The Kafka binder runs its consumers on Spring Kafka listener containers, and its `max-attempts: 3` and `enable-dlq` settings provide exactly the bounded retry and the per-topic dead-letter topic, so there is no conflict to settle. Using Spring Kafka directly would depart from the standard for no gain.

- Inbound: `PostingRequestedConsumer` in `application.stream` is the `postingRequested` function bean. It extends `PayloadValidatingConsumer<PostingRequestedEvent>`. That base validates the payload, throws `NonRetryableMessageException` on a violation, rethrows `RetryableException`, `OptimisticLockingFailureException` and transient database faults (`TransientDataAccessException`, `RecoverableDataAccessException`, `CannotCreateTransactionException`), and wraps anything else as non-retryable. A database outage is therefore retried, not dead-lettered on the first try. The binding lists `NonRetryableMessageException` as not retryable, so the binder dead-letters it at once.
- Outbound: `OutboxEventPublisher` in `infrastructure.stream` implements `EventPublisher<PostingResult>` under `@Transactional(propagation = MANDATORY)`. It maps the domain result to `PostingProcessedEvent` and calls `outbox.schedule(contract, exchangeId)`. `LedgerOutboxHandler` is the only class that sends to Kafka: it resolves the binding through `EventRouting` and sends with `StreamBridge`, with the Exchange ID as the Kafka key.
- Key: the Exchange ID, not the Posting's ID, because ADR-0014 keys every event by the Exchange ID. One Exchange's results are then ordered, and Namastack's per-key ordering with `stop-on-first-failure` keeps them that way. The Kafka producer is `sync: true`, so `StreamBridge.send` returns only after Kafka acknowledged the record and a failed send throws, leaving the outbox record to be retried.
- Dead letters raise the alert through a metric. `DeadLetterConsumer` reads the dead-letter topic on its own consumer group. It logs each record at ERROR with the binder's exception headers and increments `messaging.dlq.messages` (tag `queue`, as compliance-service names it). The alert rule on that counter belongs to the deployment, as the Architecture standard's "alert on any FAILED record" does. Reading the topic does not remove records from it.
- Topics: `{prefix}ledger-posting-requests`, `{prefix}ledger-posting-results` and `{prefix}ledger-posting-requests-dlq`, where `{prefix}` is `application.resource-name-prefix`.

Alternative considered: Spring Kafka's `@KafkaListener` with a `DefaultErrorHandler` and a `DeadLetterPublishingRecoverer`, and a `KafkaTemplate` in the outbox handler. It is closer to ADR-0014's wording but departs from the standard's building blocks, and ADR-0014 states a behaviour, not a library.

### Tests use the real Kafka binder, not the test binder

The Testing standard sends messages through Spring Cloud Stream's test binder. The test binder has no retries and no dead-letter topic, so it cannot prove the criteria that matter here. Every integration and business test that touches messaging uses the Kafka container that `TestcontainersConfiguration` already starts. The test binder stays off the classpath; if it were on, it would replace the Kafka binder. This departure is recorded in `harness.md`.

### Domain model

- `Account` enum, with a `normalSide()`. Seven accounts, as in the spec. "What we owe Guests" is one account. The spec's three kinds of debt (in transit, refund pending, unclaimed) are told apart by the Postings of each Exchange, not by separate accounts. This keeps the account list exactly as the issue names it.
- `Posting` record: `id` and `publicId` (time-ordered UUIDv7, so their text sorts in posting order and breaks a tie in `postedAt`), `reference`, `exchangeId`, `description`, `fingerprint`, `postedAt` and `entries`. `Entry(Account, Side, CryptoAmount)` has a positive amount. `Posting.refusalReasonOf(PostingRequest)` returns the reason a request is refused, or empty; `Posting.createNew(PostingRequest, Instant)` refuses (with `IllegalArgumentException`) to build a Posting the rule rejects, and the record's constructor never holds an unbalanced Posting. It is append-only: no lifecycle, no state machine and no `StatusHistory`, as for compliance-service's record.
- `PostingRequest` (the domain command) carries the raw `BigDecimal` amounts. Decimal places are checked by the Posting rule and refused with a reason, not dead-lettered, because the requester has to learn of it.
- Contract limits match the columns: a reference of at most 128 characters, a description of at most 255, 2 to 100 entries, and amounts of at most 20 integer digits and 18 decimal places (`DECIMAL(38,18)`). A request outside them breaks the contract and is dead-lettered.
- `PostingRefusal` record: `reference`, `exchangeId`, `fingerprint`, `reason`, `refusedAt`.
- `PostingRequest.fingerprint()` is the SHA-256 of a canonical form: Exchange ID, description, the number of entries, and each entry's account, side, Asset and amount with trailing zeros stripped, in order, each field prefixed with its length so no field can pass for another. Duplicates are matched on reference and fingerprint:
  - Same reference, same fingerprint: a redelivery. Change nothing, publish nothing.
  - Same reference, different fingerprint: throw `ReferenceReusedException`, which is not retryable, so the request is dead-lettered.
  - Otherwise: post or refuse, and publish the result.
- A race between two deliveries of one reference cannot happen on one partition, because the key is the Exchange ID. If it ever did, the unique key on `reference` would make the second `saveAndFlush` fail. The adapter turns that into `DuplicateReferenceException implements RetryableException`; the retry then finds the first request and treats this one as a redelivery.
- `PostingCommandHandler.handle(PostingRequest)` is `@Transactional`. It runs the duplicate check, the rule, the save and the publish in one transaction. `PostingQueryHandler` reads.

### Persistence

- `posting`: id, public_id, reference (unique), exchange_id (indexed with posted_at), description, fingerprint, posted_at.
- `posting_entry`: posting_id, line, account, side, asset and amount `DECIMAL(38,18)`. 18 places hold ETH exactly, and 20 integer digits are far above any balance.
- `posting_refusal`: reference (unique), exchange_id, fingerprint, reason, refused_at.
- `posting_reference`: every handled reference, posted or refused, as its primary key. Both save paths claim it first, so one reference can never be both posted and refused, even when two requests with it race on different partitions.
- `account_balance_view`: `SUM(debit) - SUM(credit)` per account and Asset over `posting_entry`, mapped to the read-only `AccountBalanceViewEntity` (Architecture standard: lists come from a view). The query handler fills in zero for every account and Asset pair the view has no row for. It flips the sign for credit-normal accounts and scales each value to the Asset's decimals.
- Outbox: `ledger_service_outbox_record`, `_instance` and `_partition`, copied from `schema/mysql/outbox-tables.sql` in the Namastack JDBC jar with the `ledger_service_` prefix, in a Flyway migration. Schema initialisation is off.
- Migrations: `V1__19_create_ledger.sql` and `V2__19_create_outbox_tables.sql`.

### Queries

- `GET /internal/v1/balances?account=&asset=` returns a list of `AccountBalanceResponse(account, asset, balance)`. It is not paged: it is a fixed grid of at most 7 × 4 = 28 rows, set by the two enums, and not a list of records that grows. Paging it would only make reconciliation fetch every page.
- `GET /internal/v1/exchanges/{exchangeId}/postings?page=&size=` is paged as the standard requires: default 20, maximum 100, a larger size answered with 400. The answer is `PostingPageResponse(items, page, size, totalItems)`, oldest first.
- Amounts are `BigDecimal` and Jackson writes them plain (`write-bigdecimal-as-plain`), so `0.50000000` keeps its scale on the wire.

### Error codes

`CSW-LED-0001` is an invalid request, `0002` a path that is not admitted, `0003` to `0006` Spring's own 4xx cases, and `0500` an internal error, the same layout as compliance-service.

### Harness

ledger-service calls no vendor and no other service, so it has no WireMock server and no stub. The business-test base class starts the service on a random port with MySQL and Kafka containers, builds `ledger-service-client` on that port, and gives each test a Kafka producer for requests and a consumer for results. The criterion's "WireMock stubs for the vendor" is met trivially: no vendor exists to stub. The spec says so.

jqwik properties live in `src/test` next to the domain, so they run in `make fast` as well as `make check`. PIT targets `domain.*`. If jqwik's engine slows PIT or makes it unstable, the property classes are excluded from PIT's test set, because the example-based tests carry the mutation score.

## Risks / Trade-offs

- **Namastack 2.0.0 and Spring Cloud Stream 5.1 on Spring Boot 4.2 are new to this repo.** Apply starts with a container spike, outbox to Kafka to consumer to dead-letter topic, before the domain is written. If Namastack does not run on Boot 4.2, the ticket is handed off rather than replaced with a home-made outbox.
- **The parallel tickets #17, #20 and #23 make the same choices independently.** Property names, topic names and building blocks may differ between services until a later change aligns them. Each service owns its copy, so a difference breaks nothing.
- **A dead-letter consumer in the same service.** If ledger-service is down, the alert waits until it is up. Monitoring the DLQ topic's end offset from outside is the stronger alert, and the deployment can add it without a code change.

## Migration Plan

New service and new topics; nothing to migrate. Topics are created by the binder (`auto-create-topics`) in tests and locally; production topic provisioning belongs to the deployment.

## Open Questions

None blocking. Operator access to ledger-service stays open, as ADR-0017 leaves it.
