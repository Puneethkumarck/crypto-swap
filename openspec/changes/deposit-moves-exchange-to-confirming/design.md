# Design

## Context

exchange-service creates an Exchange in Stage `AWAITING_DEPOSIT` and starts its Workflow through the outbox (#12); the Workflow only sleeps to the deposit deadline. Its outbox relays nothing but Workflow starts, so it has Spring Boot's Kafka starter and no Spring Cloud Stream binder, no consumer, and no `EventRouting`. custody-service publishes `DepositNotification` (custody-service-api) on `custody.deposit-notifications.v1`, keyed by the Exchange ID, first at sight and again each time the confirmations rise (#17). The contract carries no validation annotations, and custody-service is not changed by this issue: a change under `custody-service/` would hold the pull request for a human.

ADR-0024 fixes the shape: the consumer signals the Workflow, an Activity writes the Stage and the outbox entry in one transaction, the Workflow applies a result once and ignores a redelivered or stale one, signalling a finished Workflow is not an error, and Workflow code reads no configuration or wall clock.

## Goals / Non-Goals

**Goals:**
- The deposit path from the Kafka record to the Exchange record, the Status topic and the status page, each step idempotent.
- The binder plumbing (consumer, dead letters, outbox sends, topic creation, test fixtures) in the form compliance-service and venue-service already use, so #21 and later consumers only add bindings.

**Non-Goals:**
- Screening, Postings and anything after the confirmations (#21). The Workflow completes once the deposit is confirmed; #21 extends it.
- Late deposits and expiry (#29): after the deadline the Workflow ends as today, and a later signal is dropped as for any closed Workflow.
- Irregular deposits (#39), deposits dropped by a reorg (#76), unassigned deposits (#44).
- A Status event for creation into Waiting (see the spec): the Status topic carries changes only.

## Decisions

### Stages: `DEPOSIT_CONFIRMING` and `DEPOSIT_CONFIRMED`, both Confirming
Waiting for confirmations is not a request to another service, so it is not a `_TRIGGERED`/`_COMPLETED` triplet; it is two Stages. `DEPOSIT_CONFIRMED` exists so the record (and #21's screening triplet, which starts from it) can tell a deposit that is still gaining confirmations from one that has them, while the Guest still sees Confirming. A first notification that already has the required count walks both transitions in one Activity, so the history is always `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMED`. Alternative: a direct `AWAITING_DEPOSIT → DEPOSIT_CONFIRMED` pair; rejected, it adds a table entry and a second path to test for no gain.

### The deposit is a nullable value on the Exchange, stored in columns of `exchange`
`Deposit(transferId, transactionHash, CryptoAmount amount, confirmations, requiredConfirmations)` is a value object on the aggregate, `null` until the first deposit. A Flyway migration `V2__18_add_exchange_deposit.sql` adds six nullable `deposit_*` columns; JPA maps them as an `@Embedded` (all null reads back as no deposit). The required count is copied onto the deposit when it is first recorded (Architecture › Aggregate boundaries: a snapshot when needed), so a configuration change never moves a deposit already being counted, and the API answers the count the Workflow uses. Alternative: a child table of deposits; deferred to #39, which is the first to need more than one deposit per Exchange.

### The aggregate decides; one handler applies it in one transaction
`Exchange.depositSeen(SeenDeposit, RequiredConfirmations, Clock)` returns the list of `ExchangeChangeResult`s it made, empty when the notification changes nothing: an Asset other than the pair's send Asset, another transfer than the one recorded, confirmations not above those recorded, or a deposit already confirmed. A rise in confirmations without reaching the count is one result with no event. `ExchangeCommandHandler.recordDeposit(exchangeId, SeenDeposit)` (`@Transactional`) loads the Exchange, applies it, saves the last result once and publishes each result's event in order (Architecture › Inbound event flow), logs an ignored deposit with its reason, and returns a `DepositProgress` read from the resulting Stage (`WAITING`, `CONFIRMING`, `CONFIRMED`). Because "ignored" is decided from the record, an Activity that runs again changes nothing and still reports the right progress.

### Status events come from the state machine table
Each transition's action builds the event it publishes. A transition whose target Stage's Status differs from its source Stage's Status publishes `ExchangeStatusChanged(publicId, status, changedAt)`, with `changedAt` from the new history entry; one that keeps the Status declares `noAction()`. A unit test walks every declared transition and checks exactly that, so a Stage added later cannot forget its Status event. `OutboxEventPublisher` maps it to `ExchangeStatusChangedEvent(exchangeId, status, changedAt)` from exchange-service-api and schedules it keyed by the Exchange ID.

### Consumer → domain handler → signal port
The binding `depositNotification` (`DepositNotificationConsumer`, application.stream) extends a `PayloadValidatingConsumer` copied from compliance-service, maps the record to a domain `DepositNotified(@Nullable exchangeId, SeenDeposit)` with a MapStruct mapper (custody `AssetCode` to our `Asset`: `USDT_ERC20` to `USDT`, `USDC_ERC20` to `USDC`), and calls `DepositNotifiedHandler` (domain, `EventHandler<DepositNotified>`). A missing field fails in `SeenDeposit`'s constructor, which the base class turns into `NonRetryableMessageException`, so the record is dead-lettered at once. The handler skips a notification with no Exchange ID (logged, the operator's: #44) and otherwise calls the domain port `ExchangeWorkflowSignals.depositSeen(exchangeId, deposit)`.

`TemporalExchangeWorkflowSignals` (infrastructure.workflow) signals the typed stub `ExchangeWorkflow.depositSeen(DepositSignal)`. Temporal answers `WorkflowNotFoundException` both for a Workflow that never started and for one that has closed, so on that exception it calls `describe()` on the same ID: a closed status (completed, failed, canceled, terminated, timed out) means the Workflow closed, and the signal is logged and dropped (ADR-0024); another `WorkflowNotFoundException`, or any other status (running, because the outbox relayed the start between the two calls), means it was not started when signalled, and it throws `ExchangeWorkflowNotStartedException` (a domain `RetryableException`), so the binder redelivers. A `WorkflowServiceException` from either call (Temporal did not answer within the client's own retries, about a minute, or refused the call) becomes `ExchangeWorkflowUnavailableException`, also retryable, so a Temporal outage is retried rather than dead-lettered at once. Alternative: `signalWithStart` from the consumer; rejected, it would be a second start path beside the outbox (ADR-0024) and would need the deadline from the database.

### Binding retries outlast the Workflow start's lag
The outbox relays a start within about 2 s and retries with backoff from 1 s. The binding makes 5 attempts with waits of 1, 3, 9 and 27 s (40 s), so a notification that races its Exchange's creation is applied rather than dead-lettered, and one for a Workflow that never starts is dead-lettered within a minute. One record per poll keeps that under `max.poll.interval.ms`, raised to 15 min because while Temporal cannot be reached each attempt can spend about a minute in the client's retries of the signal and another in those of `describe()` (up to 11 min for five attempts). Dead letters go to `custody.deposit-notifications.v1-dlq` (`CustodyTopics.DEAD_LETTER_SUFFIX`), partitioned by key (`DlqPartitionFunction` returning null), and a `depositNotificationDeadLetters` binding logs and counts each on `messaging.dlq.messages` with tag `queue`, the counter existing at zero from start-up. Non-retryable: `NonRetryableMessageException`, `MessageConversionException`, `tools.jackson.core.JacksonException`.

### The Workflow: a signal queue, one Activity at a time
`ExchangeWorkflow` gains `@SignalMethod depositSeen(DepositSignal)`. The signal handler only appends to a queue. `run` waits with `Workflow.await(untilDeadline, () -> !queue.isEmpty())`; when the deadline comes first it ends as today (`TODO(#29)`). Otherwise it takes signals in order; it skips one for the transfer it last applied whose confirmations are not above those applied; it calls `DepositActivities.recordDeposit(exchangeId, signal)` and stops when the result is `CONFIRMED` (`TODO(#21)`). The Activity has a 30 s start-to-close timeout and Temporal's default unlimited retries with a 1 min maximum interval, since recording is idempotent. `DepositActivitiesImpl` (infrastructure.workflow, a Spring bean registered on the worker in `TemporalConfiguration`) maps the signal to `SeenDeposit` and calls the handler. Workflow code reads neither the clock nor configuration: the required count and time are the Activity's.

### A stopped context pauses the worker; only closing it shuts the worker down
With the spied beans the deposit tests need, the integration tests run several Spring contexts, and the test framework stops a cached context it switches away from and starts it again when a later test class uses it. The worker's lifecycle shut the `WorkerFactory` down on stop, and a `WorkerFactory` cannot start again once shut down, so the restarted context failed (`attempted to start WorkerFactory while in Shutdown state`). The lifecycle now suspends polling on stop and resumes it on a later start; the factory is shut down, waiting for tasks in flight, when the context is destroyed. In production a context is stopped only to close, so the behaviour there is unchanged.

### Required confirmations
`DepositConfirmationsProperties` (`application.deposit-confirmations.required`, a `Map<Asset, @NotNull @Min(1) Integer>` validated to name every Asset) binds `BTC: ${DEPOSIT_CONFIRMATIONS_BTC:2}`, `ETH: ${DEPOSIT_CONFIRMATIONS_ETH:12}`, `USDT: ${DEPOSIT_CONFIRMATIONS_USDT_ERC20:12}`, `USDC: ${DEPOSIT_CONFIRMATIONS_USDC_ERC20:12}`, the variables custody-service reads (issue comment), and is turned into a domain `RequiredConfirmations` bean.

### Messaging plumbing copied from the services that have it
`spring-cloud-stream` and `spring-cloud-stream-binder-kafka` replace `spring-boot-starter-kafka`. `EventRouting` (`application.event-routing`: inbound `DepositNotification`, outbound `ExchangeStatusChangedEvent`), `MessagingConfiguration` (dead-letter partitioning, the outbound topic declared at start-up without a partition count), producer `sync: true`, and `ExchangeOutboxHandler` sending contract payloads through `StreamBridge` as JSON with the key as UTF-8 bytes, while `ExchangeWorkflowStart` still goes to Temporal. Topic names are in `ExchangeTopics` (exchange-service-api); the configuration defaults repeat them. The test `TestcontainersConfiguration` registers `spring.cloud.stream.kafka.binder.brokers`; `KafkaTestProducer` and `KafkaTestTopic` are copied into exchange-service's test fixtures, with `DepositNotificationFixtures` for the custody contract.

### API and website
`ExchangeResponse` gains a last component `@Nullable DepositResponse deposit` (`transactionHash`, `amount`, `confirmations`, `requiredConfirmations`); the vendor's transfer ID stays internal. japicmp has no baseline yet (#5), so the changed constructor is not flagged. The OpenAPI document is regenerated by `OpenApiDriftIntegrationTest` and the website client by `npm run generate:api`. On the status page a `DepositProgress` section shows the amount received, the hash linked through `explorerLink(network, hash)` (`mempool.space` for Bitcoin, `etherscan.io` for Ethereum), and in Confirming the confirmations reached and needed. The hash is made well-formed (lone surrogates replaced, as `support-mailto.ts` does) before `encodeURIComponent`, which would otherwise throw, and the link opens with `target="_blank" rel="noopener noreferrer"`. The network comes from the Assets the page already reads; until they name the deposit's Asset the hash has no link.

## Risks / Trade-offs

- [A notification consumed before the Workflow starts is retried, and could be dead-lettered if the relay is down for over 40 s] → the dead-letter alert brings in an operator, who replays it; the record and its Workflow are untouched.
- [The Workflow completes once the deposit is confirmed, so #21 must change the Workflow definition while Workflows may be running] → nothing is deployed yet; #21 adds its steps after the loop, and Temporal versioning (`Workflow.getVersion`) is #21's call once there are running Workflows.
- [A deposit after the deadline is dropped until #29] → logged at INFO with the Exchange ID; #29 keeps the Workflow alive for the late-deposit window.
- [Wrong-Asset and second deposits are only logged until #39] → logged at WARN with the Exchange ID and transfer ID, so an operator can find them; custody-service keeps every deposit record.
- [Status topic consumers might want creation into Waiting too] → they can treat an Exchange with no event as Waiting; adding a creation event later is an added record, not a contract change.

## Migration Plan

`V2__18_add_exchange_deposit.sql` only adds nullable columns, so existing rows read as having no deposit. The new topic is created at start-up; the consumer group starts from the earliest offset on first deployment, which replays notifications already published: each is applied once by the rules above.
