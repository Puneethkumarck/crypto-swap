# Tasks

## 1. Configuration

- [x] 1.1 Add `DepositConfirmationsProperties` (`application.deposit-confirmations.required`), `webhookBaseUrl` on `BitGoProperties`, and `TransferWebhookRegistrationProperties` (`application.transfer-webhooks.registration`); add the keys to `application.yml` (no default for the counts and URL), and to both `application-test.yml` files (runner off, portless base URL); verify `make fast` passes and the existing integration tests still start

## 2. Domain

- [x] 2.1 Add `ConfirmationThresholds` (domain value, rejects a missing or negative count) built in `DomainConfiguration` for every configured wallet Asset, test-first in `ConfirmationThresholdsTest`
- [x] 2.2 Add `WalletAccount`, `TransferWebhook` and the three `Wallet` port methods, plus the new `WalletServerException`/`WalletClientException` factories (covered in `WalletExceptionsTest`)
- [x] 2.3 Add `TransferWebhookService.reconcile()`, test-first in `TransferWebhookServiceTest`: thresholds per account, shared accounts, matching webhooks left alone, stale and unusable webhooks logged at WARN and never removed, nothing added on a second run

## 3. BitGo adapter

- [x] 3.1 Add the list and add routes to `BitGoFeignClient` with their DTOs, and implement the port methods in `BitGoWalletAdapter` (filter by type and our URL, `usable`, `allToken` for token wallets, error translation)
- [x] 3.2 Add `ListWebhooksStubDefinition`, `AddWebhookStubDefinition` and typed `BitGoStubs` methods; cover the adapter in `BitGoWalletAdapterIntegrationTest` (mapping, filtering, request body, 5xx/429/timeout, 4xx, unreadable answer) and the reconciliation run twice in `TransferWebhookServiceIntegrationTest`

## 4. Start-up runner

- [x] 4.1 Add `application.job.TransferWebhookRegistration` (ApplicationReadyEvent, private scheduler, bounded backoff, ERROR logs, `transfer.webhooks.reconciliation.failed` gauge), test-first in `TransferWebhookRegistrationTest` with a mocked `TaskScheduler`
- [x] 4.2 Add `TransferWebhookRegistrationBusinessTest` (BitGo 503 at start-up, then recovers; webhooks added; service up) and `TransferWebhookRegistrationFailureBusinessTest` (BitGo down; service answers; gauge 1)

## 5. Docs and gate

- [x] 5.1 Update the custody-service row of `docs/agents/harness.md` and the comments in `application.yml` naming the new environment variables; verify `make check` exits 0

## Workflow follow-up

- Review by fresh agents, learnings, archive, pull request (stays open for a human: custody-service).
