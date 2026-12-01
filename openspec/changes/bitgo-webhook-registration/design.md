# Design

## Context

custody-service already verifies BitGo's transfer webhooks at `POST /webhooks/bitgo/transfers` (#17), signed with the one webhook secret of the BitGo account; the secret is not per webhook, so registering a webhook sends none. `BitGoProperties` configures one BitGo wallet per Asset, and the Ethereum wallet holds ETH, USDT and USDC (their transfers carry the token's coin, `transferCoin`). Nothing yet says how many confirmations each Asset requires: exchange-service will read the same counts when #18 lands.

BitGo's wallet webhook routes, passed through by BitGo Express like the get-transfer route:

- `GET /api/v2/{coin}/wallet/{walletId}/webhooks` answers `{"webhooks": [{id, type, url, numConfirmations, allToken, state, ...}]}`; `state` is `active` or `suspended`, and no pagination is documented (at most 10 webhooks per type per wallet).
- `POST /api/v2/{coin}/wallet/{walletId}/webhooks` takes `{type, url, numConfirmations, allToken, label}`. `numConfirmations` 0 or omitted means "first seen, then confirmed". `allToken` (default false) makes an Ethereum wallet's webhook fire for its token transfers too.

## Goals / Non-Goals

**Goals:**

- Reconcile each wallet's transfer webhooks with the configured thresholds once per start-up, never blocking start-up.
- Keep the reconciliation rules in the domain, unit-tested and under PIT, with the vendor's shape in the BitGo adapter.

**Non-Goals:**

- Removing or repairing webhooks (drift is reported, not fixed, apart from adding missing thresholds).
- Periodic reconciliation while running, or coordination between replicas.
- Creating or rotating BitGo's webhook secret.
- exchange-service's use of the confirmation counts (#18).

## Decisions

### Required confirmations are custody-service configuration, with no default

`application.deposit-confirmations.required.{ASSET}` from `DEPOSIT_CONFIRMATIONS_{ASSET}`, bound and validated (`@NotNull @PositiveOrZero`) in a new `DepositConfirmationsProperties`. The counts are undecided (#3 lists them as configurable), so they have no default, like the wallet IDs; a configured wallet Asset without a count fails start-up. #18 is to read the same variables in exchange-service. Alternative: ask exchange-service for its counts over HTTP; rejected, as ADR-0010 allows no new synchronous call and start-up would depend on another service.

Our public URL is `application.clients.bitgo.webhook-base-url` (`BITGO_WEBHOOK_BASE_URL`), and the route path `/webhooks/bitgo/transfers` is appended in code, so the path BitGo calls is the one the controller maps.

### The domain reconciles; the adapter speaks BitGo

New in `domain.wallet`: `WalletAccount(String coin, String walletId)`, the vendor wallet that holds an Asset (several Assets can share one), and `TransferWebhook(int confirmations, boolean usable)`. The `Wallet` port gains:

- `WalletAccount accountOf(Asset)`: from configuration, no call.
- `List<TransferWebhook> transferWebhooks(WalletAccount)`: the account's transfer webhooks calling our route; `usable` is false for a suspended webhook or, on a wallet that holds a token Asset, one without `allToken`. Webhooks of another type or URL are left out, as they are not ours.
- `void addTransferWebhook(WalletAccount, int confirmations)`: adds one calling our route, with `allToken` on a wallet that holds a token Asset.

`domain.webhook.TransferWebhookService.reconcile()` groups the configured Assets by account, needs `{0} ∪ {required(asset)}` per account, adds each needed threshold with no usable webhook, and logs at WARN each webhook whose threshold is not needed and each unusable one. It never removes. The thresholds are a domain value, `ConfirmationThresholds(Map<Asset, Integer>)`, built in `DomainConfiguration`.

Alternative: one adapter method that does the whole diff. Rejected: the rules (which thresholds, what counts as ours, what is reported) are business rules and belong in the domain where PIT checks them; the adapter stays a translator (its class comment).

Failures use the existing exceptions with new factories: `WalletServerException.whileListingWebhooks/whileAddingWebhook`, `WalletClientException` likewise, `WalletResponseException` for an unreadable list (a webhook without `url` or `type` is skipped, as it cannot be ours; a list body without `webhooks` is broken). `isUnavailable`/`isRefusal` classify as for the other calls.

### A start-up runner off the start-up path, with bounded backoff

`application.job.TransferWebhookRegistration` listens for `ApplicationReadyEvent` and schedules the first attempt on its own single-thread `ThreadPoolTaskScheduler`, which it shuts down with the context. An attempt calls `reconcile()`; on any `RuntimeException` it logs at ERROR with the attempt number and schedules the next at `clock.instant() + backoff`, the backoff starting at `initial-backoff`, multiplied by `multiplier` and capped at `max-backoff`. After `max-attempts` failures it logs at ERROR that registration gave up and sets the `transfer.webhooks.reconciliation.failed` gauge to 1 (an alert rule fires on 1). Every attempt lists again before adding, so an add that timed out is never repeated blindly.

Settings: `application.transfer-webhooks.registration.{enabled, max-attempts, initial-backoff, multiplier, max-backoff}`, defaults `true`, 10, 10s, 2.0, 5m (about 25 minutes in all). Every exception is retried, a 4xx too: BitGo refusing our token can be fixed in BitGo's console without a restart.

Alternative: a `@Scheduled` job with ShedLock. Rejected: the work runs once per start-up rather than polling items, so the standard's scheduled-job rules (lock table, per-item attempts) do not fit, and adding them needs an ADR. Alternative: run in `ApplicationRunner` with Spring `@Retryable`; rejected, it blocks start-up while BitGo is down.

The scheduler is private to the runner rather than a `TaskScheduler` bean, which would replace the one Spring Boot configures for other components.

### Tests

- Unit: `TransferWebhookService` (thresholds per account, shared accounts, idempotency, WARN for drift via log capture on the service, never removing), `ConfirmationThresholds`, and `TransferWebhookRegistration` with a mocked `TaskScheduler` (retry, backoff cap, give-up gauge).
- Integration: the adapter against WireMock (list mapping, filtering, `usable`, add request body, error translation) and the reconciliation run twice against a WireMock scenario (the second list returns what the first added). The integration profile switches the runner off, as its cached contexts would otherwise reconcile against the shared WireMock in the background.
- Business: the business profile switches the runner off too; two business test classes switch it on, each with its own context. One makes BitGo answer 503 when the service starts and then recover, and asserts the webhooks added; the other keeps BitGo down and asserts the service still answers and the gauge reads 1. Each stubs BitGo in a static `@BeforeAll`, which runs before the context and its first attempt start, and stubs again in the test body after the base class resets WireMock; an attempt in between gets WireMock's 404, which fails it and is retried.
- WireMock: `ListWebhooksStubDefinition` and `AddWebhookStubDefinition` (matching the body with `equalToJson`), with typed `BitGoStubs` methods.

## Risks / Trade-offs

- [Two replicas starting together can both add the same webhook] → BitGo then delivers twice, which the webhook's idempotency absorbs (#17); duplicates at a needed threshold are not reported. Coordination waits for a reason to run more than one replica at start-up.
- [The counts in custody-service and exchange-service could differ] → both read `DEPOSIT_CONFIRMATIONS_{ASSET}`; #18 is to use the same names.
- [Registration gives up after about 25 minutes of failures] → the gauge stays 1 until the next start-up, so the alert stays raised; a restart or redeploy retries.
- [`allToken` behaviour when false is not documented by BitGo] → we always set it on wallets that hold a token Asset and treat a webhook without it as unusable there.

## Migration Plan

Set `BITGO_WEBHOOK_BASE_URL` and `DEPOSIT_CONFIRMATIONS_{BTC,ETH,USDT_ERC20,USDC_ERC20}` in every environment before deploying; without them the service does not start. Webhooks registered by hand earlier at other thresholds are reported at WARN on the first start and can then be removed in BitGo by an operator. Rollback: deploy the previous version; the webhooks it added stay and keep working.
