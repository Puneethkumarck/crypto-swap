# Proposal

## Why

BitGo fires a transfer webhook only when a transfer reaches that webhook's `numConfirmations`, so custody-service hears about a deposit (0 confirmations) and about each Asset's required confirmations (#18) only if one transfer webhook per threshold is registered on each wallet. Today nothing registers them: if BitGo and the configuration drift apart, Exchanges stall in Confirming (#77).

## What Changes

- custody-service reads, per Asset, the required confirmation count from its configuration (environment variables that exchange-service is to share, #18), alongside the wallets it already configures.
- After start-up, custody-service reconciles each custody vendor wallet's transfer webhooks with the thresholds it needs: 0 and the required count of every Asset the wallet holds. A missing webhook pointing at our public `POST /webhooks/bitgo/transfers` route is added; an existing matching one is left alone, so a second run adds nothing.
- A webhook pointing at our route whose threshold is no longer configured, or that BitGo has suspended, is reported at WARN and never removed.
- The reconciliation runs off the start-up path: BitGo being unavailable does not stop the service from starting. It is retried with backoff a bounded number of times; when every attempt fails it is logged at ERROR and a metric raises an alert.
- A wallet that holds an ERC-20 token Asset gets webhooks that also fire for its tokens (`allToken`).
- New configuration: the public base URL BitGo calls, the required confirmations per Asset, and the reconciliation's retry settings.

## Capabilities

### New Capabilities

- `transfer-webhook-registration`: custody-service keeps the custody vendor's transfer webhooks in line with the confirmation thresholds it is configured with, at start-up, without blocking start-up, and alerts when it cannot.

### Modified Capabilities

None.

## Impact

- custody-service: the `Wallet` port gains webhook listing and adding; the BitGo adapter calls BitGo Express's wallet webhook routes (`GET` and `POST /api/v2/{coin}/wallet/{walletId}/webhooks`); a new domain service does the reconciliation; an application component runs it after start-up and publishes the alert metric.
- Configuration: new required environment variables (`BITGO_WEBHOOK_BASE_URL`, `DEPOSIT_CONFIRMATIONS_{ASSET}`) in every environment; exchange-service is to read the same `DEPOSIT_CONFIRMATIONS_{ASSET}` values when #18 adds them.
- Tests: WireMock stubs for the two BitGo routes, unit tests of the reconciliation, adapter integration tests and business tests of the start-up flow.
- No database change, no Kafka change, no API contract change.
