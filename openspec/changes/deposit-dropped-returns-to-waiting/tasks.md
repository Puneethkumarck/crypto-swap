# Tasks

## 1. Contract

- [ ] 1.1 Add `DepositDroppedNotification` and `CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS` (`custody.deposit-dropped-notifications.v1`) to `custody-service-api`, with a fixture in `CustodyApiFixtures`; verify the module compiles and japicmp passes

## 2. custody-service: the Deposit aggregate

- [ ] 2.1 Make `Deposit` a standard aggregate (publicId, `StatusHistory`, `Status {SEEN, DROPPED}` with `external()`, `STATE_MACHINE`, `DepositStateMachineException`, `DepositChangeResult`, `createNew`, `confirmedFurther`, `drop`), test-first in `DepositTest` (transition test, a dropped deposit gains no confirmations, drop publishes `DepositDropped`)
- [ ] 2.2 Migration `V6__76_deposit_status.sql`, entity, history embeddable, mapper, and `DepositRepository.findByTransferId`; verify with `DepositRepositoryAdapterIntegrationTest` (round trip with history, find by transfer ID, backfilled row reads as `SEEN`)

## 3. custody-service: telling and publishing a drop

- [ ] 3.1 Replace `IncomingTransfer.live` with `ReceiveState {LIVE, DROPPED, OTHER}` and map BitGo's states in `BitGoWalletAdapter`; verify with `IncomingTransferTest` and `BitGoTransferIntegrationTest` (`removed`, `failed`, `replaced` are DROPPED; another state or none is OTHER)
- [ ] 3.2 `DepositCommandHandler.drop`: find by transfer ID, lock pools, re-read, drop each SEEN deposit and publish; a live report of a dropped deposit publishes nothing and logs ERROR; `TransferNoticeService` routes a dropped receive into the Deposit Address wallet to it; verify with `DepositCommandHandlerTest` and `TransferNoticeServiceTest`
- [ ] 3.3 Outbox: publish `DepositDropped` as `DepositDroppedNotification` (mapper, publisher, `event-routing.outbound`), keyed by the Exchange ID or the Deposit Address; verify with an outbox integration test that the record arrives on the topic with its key
- [ ] 3.4 Webhook integration test: replayed and concurrent webhooks for a removed transfer publish one dropped notification
- [ ] 3.5 Business test playing BitGo webhooks: unconfirmed deposit, then `removed` delivered twice, one deposit and one dropped notification keyed by the Exchange ID

## 4. exchange-service: Exchange and Activity

- [ ] 4.1 Stage table `DEPOSIT_CONFIRMING → AWAITING_DEPOSIT` (status change), `DropFit`, `dropFitOf`, `dropSteps`, `returnToWaiting`; verify with `ExchangeTest` and the transition test
- [ ] 4.2 `ExchangeCommandHandler.dropDeposit` (applies the steps, publishes, logs ERROR after the confirmations, idempotent) and `DepositActivities.dropDeposit`; verify with `ExchangeCommandHandlerTest` and an integration test of the Activity run twice

## 5. exchange-service: Workflow

- [ ] 5.1 `depositDropped` signal, `DepositDroppedSignal`, one ordered queue of reports, dropped-transfer memory, reset of deadline and expiry, re-applying other transfers' latest reports, and the post-confirmation drop watcher; verify with Workflow tests on the time-skipping environment: drop before the deadline then expiry at the deadline, drop after the deadline expires at once, drop of a late deposit, report after its drop, replacement seen before the drop, drop after confirmation runs the Activity and does not change the flow, redelivered drop runs the Activity once

## 6. exchange-service: consumer

- [ ] 6.1 `DepositDropped` domain event, `DepositDroppedHandler` (skip without Exchange ID, ERROR for a confirmed deposit without signalling, signal otherwise), `ExchangeWorkflowSignals.depositDropped`; verify with `DepositDroppedHandlerTest` and `TemporalExchangeWorkflowSignals` tests
- [ ] 6.2 `DepositDroppedConsumer`, mapper, binding with bounded retries and DLQ, inbound routing, dead-letter consumer destination; verify with a consumer integration test (unreadable record and missing transfer ID dead-lettered at once and counted; retries spent when the Workflow never starts)
- [ ] 6.3 Business test: create, publish a deposit notification then a dropped notification; the guest API answers Waiting with no deposit and the Status topic carries Confirming then Waiting

## 7. Docs and checks

- [ ] 7.1 Update `docs/agents/harness.md` (exchange-service and custody-service rows) for the drop topic; verify it names `custody.deposit-dropped-notifications.v1`
- [ ] 7.2 `make check-changed` exits 0

## Workflow follow-up

- Review, learnings, archive and the pull request are issue-to-pr steps 4-8; the PR stays open for a human because it touches custody-service.
