# Tasks

Each task is done test-first, to the Testing standard's letter: `// given`, one call under `// when`, `// then`; one recursive comparison of a whole expected object; BDDMockito with real values; shared data in `testFixtures`.

## 1. Domain: deposit, Stages and Status events

- [x] 1.1 Add `SeenDeposit`, `Deposit`, `RequiredConfirmations` and `DepositProgress` to `domain.exchange.model.core` (null and range checks in the compact constructors) with unit tests for each refusal
- [x] 1.2 Add Stages `DEPOSIT_CONFIRMING` and `DEPOSIT_CONFIRMED` (both Confirming), the transitions `AWAITING_DEPOSIT → DEPOSIT_CONFIRMING → DEPOSIT_CONFIRMED`, and `ExchangeStatusChanged` as the action of a transition that changes the Status; extend the Stage-to-Status and transition tests, and add a test that every declared transition publishes a Status event exactly when its Status changes
- [x] 1.3 Add `deposit` to `Exchange`, its steps `recordDeposit`, `raiseConfirmations`, `confirmDeposit`, `Exchange.depositSteps(SeenDeposit, RequiredConfirmations, Clock)` and `ExchangeStateUpdater`; unit tests: first sight below and at the count, rise, reach, stale, redelivered, after confirmation, wrong Asset, other transfer, amount differing from the amount to send; lifecycle fixtures apply the steps through the updater
- [x] 1.4 Add `ExchangeCommandHandler.recordDeposit(exchangeId, SeenDeposit)`: run the steps through the updater, save once, log each Stage change from and to, publish each event in order, log an ignored deposit, return the `DepositProgress`; handler tests verify save and publish with the expected objects, and that a second run saves and publishes nothing
- [x] 1.5 Add `EventHandler`, `DepositNotified`, the `ExchangeWorkflowSignals` port, `ExchangeWorkflowNotStartedException` (retryable) and `DepositNotifiedHandler` (skips a missing Exchange ID, else signals); unit tests

## 2. Persistence

- [x] 2.1 Add `V2__18_add_exchange_deposit.sql`, the `deposit` JSON column (`DepositJson`) on `ExchangeEntity` and the mapper's deposit mapping; mapper unit test both ways with and without a deposit, and `ExchangeRepositoryAdapterIntegrationTest` saving and reading an Exchange in `DEPOSIT_CONFIRMING` with its deposit

## 3. Configuration

- [x] 3.1 Add `DepositConfirmationsProperties` bound from `DEPOSIT_CONFIRMATIONS_*` with custody-service's defaults, refusing a missing Asset or a count below 1, and the `RequiredConfirmations` bean; tests for the defaults, an environment override and a refused count

## 4. Workflow

- [x] 4.1 Add `DepositSignal`, `@SignalMethod depositSeen`, `DepositActivities` and the Workflow's deposit loop (await deposit or deadline, skip stale signals, one Activity at a time, end on `CONFIRMED`); `ExchangeWorkflowImplTest` on the time-skipping environment with a mocked Activity: existing timer tests still pass, deposit before the deadline keeps it running past it, confirmations reached completes it, a redelivered signal runs the Activity once
- [x] 4.2 Add `DepositActivitiesImpl` (maps the signal, calls the handler) registered on the worker; unit test
- [x] 4.3 Add `TemporalExchangeWorkflowSignals` (signal; on not-found, describe: closed → log and drop, absent → `ExchangeWorkflowNotStartedException`); integration test against the Temporal container for a running, a closed and a never-started Workflow

## 5. Messaging

- [x] 5.1 Replace Spring Boot's Kafka starter with Spring Cloud Stream and its Kafka binder; add `EventRouting`, `MessagingConfiguration`, the binder brokers in the test `TestcontainersConfiguration`, `KafkaTestProducer`, `KafkaTestTopic` and `DepositNotificationFixtures`; `EventRouting` unit test
- [x] 5.2 Add `ExchangeStatusChangedEvent` and `ExchangeTopics` to exchange-service-api with fixtures; map `ExchangeStatusChanged` in `OutboxEventPublisher` (unit test) and send contract payloads through `StreamBridge` in `ExchangeOutboxHandler` (unit test; integration test that a Status event arrives on `exchange-exchange-status-notifications` keyed by the Exchange ID)
- [x] 5.3 Add `PayloadValidatingConsumer`, `NonRetryableMessageException`, `DepositNotificationMapper`, `DepositNotificationConsumer` and `DeadLetterConsumer` with their bindings (5 attempts, 1/3/9/27 s, one record per poll, dead letters partitioned by key); unit tests for the base class, mapper and dead-letter consumer; `DepositNotificationConsumerIntegrationTest`: signals a running Workflow, skips no Exchange ID, dead-letters an unreadable record and one missing its hash at once and counts them

## 6. Guest API

- [x] 6.1 Add `DepositResponse` and `deposit` to `ExchangeResponse`, map it in `GuestMapper` (unit test), cover Confirming in `GuestExchangeControllerIntegrationTest`, and regenerate `exchange-service/openapi/guest-api.json` through `OpenApiDriftIntegrationTest`

## 7. Business tests

- [x] 7.1 `ExchangeDepositBusinessTest`: create an Exchange, publish deposit notifications on the custody topic, assert the public API (Confirming with confirmations reached and needed, then confirmed) and the Status topic (one Confirming record keyed by the Exchange ID); a redelivered notification changes nothing and publishes nothing more

## 8. Website

- [x] 8.1 Run `npm run generate:api`, add `deposit` to `Exchange` in `guest-api.ts` (unit test of the mapping), and add `explorerLink` with tests for Bitcoin, Ethereum, an unknown network and a hash with `/`, `?` and a lone surrogate
- [x] 8.2 Show the deposit on the status page: amount received, linked hash, and in Confirming the confirmations reached and needed; `ExchangeStatus.test.tsx` cases for 3 of 12, 12 of 12, Confirming with no deposit, no link before the Assets, and no confirmations outside Confirming

## 9. Documentation and gate

- [x] 9.1 Update `docs/agents/harness.md` (exchange-service layout row, the binder in "Where the service build differs") and verify `make check` exits 0
