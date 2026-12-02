# Tasks

## 1. Contract

- [x] 1.1 Add `DepositDroppedNotification` and `CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS` (`custody.deposit-dropped-notifications.v1`) to `custody-service-api` (exchange-service's tests build it in `DepositNotificationFixtures`, as they build `DepositNotification`); verify the module compiles and japicmp passes

## 2. custody-service: the Deposit aggregate

- [x] 2.1 Make `Deposit` a standard aggregate (publicId, `StatusHistory`, `Status {SEEN, DROPPED}` with `external()`, `STATE_MACHINE`, `DepositStateMachineException`, `DepositChangeResult`, `createNew`, `confirmedFurther`, `drop`), test-first in `DepositTest` (transition test, a dropped deposit gains no confirmations, drop publishes `DepositDropped`)
- [x] 2.2 Migration `V6__76_deposit_status.sql`, entity, history embeddable, mapper, and `DepositRepository.findByTransferId`; verify with `DepositRepositoryAdapterIntegrationTest` (round trip with history and status column, find by transfer ID in address order; Flyway applies the backfill in every container test)

## 3. custody-service: telling and publishing a drop

- [x] 3.1 Replace `IncomingTransfer.live` with `ReceiveState {LIVE, DROPPED, OTHER}` and map BitGo's states in `BitGoWalletAdapter`; verify with `IncomingTransferTest` and `BitGoTransferIntegrationTest` (`removed`, `failed`, `replaced` are DROPPED; another state or none is OTHER)
- [x] 3.2 `DepositCommandHandler.record` drops a dropped transfer: find by transfer ID, lock pools, re-read, drop each SEEN deposit and publish; a live report of a dropped deposit publishes nothing and logs ERROR; `TransferNoticeService` hands a dropped receive into the Deposit Address wallet to it and never one into a holding wallet; verify with `DepositCommandHandlerTest` and `TransferNoticeServiceTest`
- [x] 3.3 Outbox: publish `DepositDropped` as `DepositDroppedNotification` (mapper, publisher, `event-routing.outbound`), keyed by the Exchange ID or the Deposit Address; verify with an outbox integration test that the record arrives on the topic with its key
- [x] 3.4 Webhook test over real HTTP (`DepositDropBusinessTest`): replayed and concurrent webhooks for a removed transfer publish one dropped notification
- [x] 3.5 Business test playing BitGo webhooks: unconfirmed deposit, then `removed` delivered twice, one deposit and one dropped notification keyed by the Exchange ID

## 4. exchange-service: Exchange and Activity

- [x] 4.1 Stage table `DEPOSIT_CONFIRMING → AWAITING_DEPOSIT` (status change), `DropFit`, `dropFitOf`, `dropSteps`, `returnToWaiting`; verify with `ExchangeTest` and the transition test
- [x] 4.2 `ExchangeCommandHandler.dropDeposit` (applies the steps, publishes, logs ERROR after the confirmations, idempotent) and `DepositActivities.dropDeposit`; verify with `ExchangeCommandHandlerTest` (applied again it writes nothing)

## 5. exchange-service: Workflow

- [x] 5.1 `depositDropped` signal, `DepositDroppedSignal`, one ordered queue of reports, dropped-transfer memory, reset of deadline and expiry, re-applying other transfers' latest reports, and the post-confirmation drop watcher; verify with Workflow tests on the time-skipping environment: drop before the deadline then expiry at the deadline, drop after the deadline expires at once, drop of a late deposit, report after its drop, replacement seen before the drop, drop after confirmation runs the Activity and does not change the flow, redelivered drop runs the Activity once

## 6. exchange-service: consumer

- [x] 6.1 `DepositDropped` domain event, `DepositDroppedHandler` (skip without Exchange ID, ERROR for a confirmed deposit without signalling, signal otherwise), `ExchangeWorkflowSignals.depositDropped`; verify with `DepositDroppedHandlerTest` and `TemporalExchangeWorkflowSignals` tests
- [x] 6.2 `DepositDroppedConsumer`, mapper, binding with bounded retries and DLQ, inbound routing, dead-letter consumer destination; verify with a consumer integration test (unreadable record and missing transfer ID dead-lettered at once and counted; retries spent when the Workflow never starts)
- [x] 6.3 Business test: create, publish a deposit notification then a dropped notification; the guest API answers Waiting with no deposit and the Status topic carries Confirming then Waiting

## 7. Review fixes

- [x] 7.1 The drop takes every pool's lock before its first read, so a live delivery of the same transfer still recording runs first; verify with `DepositCommandHandlerTest` (lock order before `findByTransferId`, one read)
- [x] 7.2 The deposit's `StatusHistory` gains a nullable `reason` (record, embeddable, `reason` column in `V6__76_deposit_status.sql`), and a drop records BitGo's state as it, carried on `IncomingTransfer.vendorState`; verify with `DepositTest` and `DepositRepositoryAdapterIntegrationTest`

## 8. Docs and checks

- [x] 8.1 Update `docs/agents/harness.md` (exchange-service and custody-service rows) for the drop topic; verify it names `custody.deposit-dropped-notifications.v1`
- [x] 8.2 `make check-changed` exits 0

## Workflow follow-up

- Review, learnings, archive and the pull request are issue-to-pr steps 4-8; the PR stays open for a human because it touches custody-service.
