# Tasks

## 1. Transfer lifecycle

- [x] 1.1 Add `CONFIRMATION_COMPLETED` and `CONFIRMATION_FAILED` to `Transfer.Status` with the transitions of design.md (`SEND_TRIGGERED → SEND_COMPLETED` publishes nothing), the external status map, `awaitsSend()`/`isSettled()`, `acceptedAt`, `overdueAlertedAt`, and the changes `report(SentTransfer)`, `failOnChain(reason)` and `markOverdueAlerted()`; `TransferSettled.completed` only for `CONFIRMATION_COMPLETED`. Verify with `TransferTest` (state-machine transitions table, accept, accept + confirm in one change, replacement IDs recorded, failure lets the deposit go) under `make fast`.
- [x] 1.2 Flyway V5: widen both status columns to 32, add `accepted_at`, `overdue_alerted_at`, indexes `(status, accepted_at)`, `vendor_transfer_id`, `transaction_hash`; map them in `TransferEntity` and `TransferEntityMapper`; add `TransferRepository.findBySentReference` and `findOverdue`. Verify with `TransferEntityMapperTest` and `TransferRepositoryAdapterIntegrationTest`.

## 2. Delivery path

- [x] 2.1 `SentTransfer.confirmed`, `VendorSend.ReplacedUnresolved`; `TransferCommandHandler.accept` (reads the current state, accepts or accepts and completes, ERROR after a failed result) and `fail` for a transfer that no longer awaits its send; `record` returns an accepted transfer unclaimed; `unclaim`/`returnedAlready` per design. `TransferService` accepts on `Sent` and throws `TransferUnconfirmedException` on `ReplacedUnresolved`. Verify with `TransferCommandHandlerTest` and `TransferServiceTest`.
- [x] 2.2 `BitGoWalletAdapter`: `Sent` carries `confirmed`; a `replaced` send is followed through `replacedBy` (metadata transfer ID, else the transaction ID), at most 3 hops, unavailable → `WalletServerException`, a refused read → `WalletClientException`, an unreadable one → `WalletResponseException`, no replacement named, a dead one or past the bound → `ReplacedUnresolved`; `BitGoTransferResponse` reads `sequenceId`, `replacedBy`, `replaces`, `metadata`. Verify with `BitGoSendIntegrationTest`/`BitGoTransferIntegrationTest` cases for confirmed, unconfirmed, replaced → confirmed, replaced → unresolved, replaced → refused (500), replaced → 503.
- [x] 2.3 A redelivered request for an accepted transfer looks its send up with no claim and reports a `Sent` answer through `TransferCommandHandler.report`. Verify with `TransferServiceTest` and `TransferBusinessTest`.

## 3. Webhook path

- [x] 3.1 `TransferNotice` carries its `WalletSource`; `BitGoWebhookReader` accepts holding wallets and resolves their Asset; `Wallet.fetchTransfer` fetches from that wallet and returns `VendorTransfer` (`Receive` or `Send` with an `OutgoingTransfer`); `Wallet.holdingAddressOf`. Verify with `BitGoWebhookReaderTest` and `BitGoTransferIntegrationTest` (send, receive, holding wallet, send without a hash yet).
- [x] 3.2 `TransferConfirmationService` (match by `sequenceId`, recorded ID or hash, then `replaces`; fill the destination) and `TransferCommandHandler.report` per the table in design.md. Verify with `TransferConfirmationServiceTest` and `TransferCommandHandlerTest` for every row of the table, ERROR logs included.
- [x] 3.3 Replace `DepositNotificationService` with `TransferNoticeService` routing receives, holding-wallet receives and sends; point `BitGoWebhookController` at it. Verify with `TransferNoticeServiceTest` and `BitGoWebhookControllerIntegrationTest`.

## 4. Overdue alert

- [x] 4.1 `TransferProperties.confirmationDeadline` (`application.transfer.confirmation-deadline`, default `PT2H`), `TransferOverdueService.alertOverdue`, `TransferConfirmationOverdueJob` under ShedLock with `application.schedule.transfer-confirmation-overdue` (switched off in both test profiles). Verify with `TransferOverdueServiceTest`, a job unit test and a repository integration test that an alerted transfer is not found again.

- [x] 4.2 The overdue alert re-reads each transfer in its own transaction, counts a failed alert in `overdue_alert_attempts` up to `application.schedule.transfer-confirmation-overdue.max-attempts` (default 5) and pages by keyset. Verify with `TransferOverdueServiceTest`, `TransferCommandHandlerTest` and `TransferRepositoryAdapterIntegrationTest`.

## 5. Webhook registration

- [x] 5.1 `Wallet.holdingAccountOf`; `TransferWebhookService` adds `{0}` per holding account; `holdsTokens` covers holding wallets; `BitGoAddWebhookRequest` sends `listenToFailureStates: true`. Verify with `TransferWebhookServiceTest`, `TransferWebhookServiceIntegrationTest` and the reconciliation business tests.

## 6. Business tests and docs

- [x] 6.1 Rewrite `TransferBusinessTest` so accepted sends publish no result until a signed webhook reports them confirmed, and add webhook business tests for: confirm (sweep, refund out of holding, USDT fee in ETH), fail on chain, replaced → confirmed, replacement's webhook first, replaced → unreadable, removed after completed, replay and concurrent webhooks once, holding-wallet receive, overdue alert. Verify with `make check`.
- [x] 6.2 Update `docs/agents/harness.md`'s custody-service line for the confirmation webhooks and the overdue job, and the comments in `application.yml`. Verify `make check` exits 0 on the committed tree.
