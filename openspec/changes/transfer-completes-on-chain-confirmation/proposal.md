# Proposal

## Why

custody-service publishes a transfer's completed result as soon as BitGo accepts the send (#22), so a refund that never confirms on chain would still show Refunded. An outgoing transfer must complete only when it confirms on chain, as BitGo's transfer webhooks report it (#77), and stay in flight until then (#85).

## What Changes

- A send BitGo accepts no longer publishes a result: the transfer records the vendor's transfer ID and hash and waits for its on-chain confirmation (status `SEND_COMPLETED`, shown outside as processing).
- BitGo's transfer webhook, for a send out of one of our wallets, is matched to its transfer by `sequenceId` (our dedupe key), by the vendor transfer ID or hash recorded on it, or by the transfers it replaces. The transfer is fetched from BitGo's API (ADR-0012), never read from the body.
- A send BitGo reports `confirmed` publishes the completed result, with the hash and the network fee of the confirmed transfer (`CONFIRMATION_COMPLETED`).
- A send BitGo accepted that it later reports `failed`, `rejected` or `removed` before its completed result publishes a failed result (`CONFIRMATION_FAILED`) and is logged at ERROR for an operator.
- A send BitGo reports `replaced` is followed through `replacedBy` to the replacement, which completes the transfer with its own hash and fee. When the replacement cannot be read, the transfer stays in flight and is logged at ERROR.
- A send reported `removed` (or any other dead state) after its completed result publishes nothing more and is logged at ERROR.
- A ShedLock job logs at ERROR, once per transfer, each accepted send that has not confirmed within `application.transfer.confirmation-deadline`. It makes no vendor call and changes no status.
- Each holding wallet gets a transfer webhook at 0 confirmations, so sends out of it are seen; a receive into a holding wallet is never a deposit. Webhooks are added with `listenToFailureStates`, so BitGo also reports sends that fail.
- "An operator is alerted" means an ERROR log, as ADR-0021 set for a parked withdrawal; nothing new is published for the alert.
- The transfer result contract on Kafka does not change; only when it is published does.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `custody-transfers`: a result is published at on-chain confirmation, not at the vendor's acceptance; webhooks of outgoing transfers settle transfers; replaced and removed sends; the overdue alert.
- `transfer-webhook-registration`: holding wallets get a webhook at 0 confirmations; webhooks listen to failure states.
- `deposit-notification`: webhooks from holding wallets are accepted, and a receive into a holding wallet is never a deposit; a send out of our wallet is handed to the transfers.

## Impact

- custody-service only: domain `Transfer` lifecycle (two new statuses), `TransferService`, `TransferCommandHandler`, a new confirmation service, the webhook route's service, `Wallet` port and `BitGoWalletAdapter`, `BitGoWebhookReader`, `TransferWebhookService`, a new scheduled job, a Flyway migration (status columns widened, `accepted_at`, `overdue_alerted_at`, indexes), `application.yml`.
- exchange-service waits longer for a transfer result: minutes to hours instead of seconds. The contract and topic are unchanged.
- No new dependency. The behaviour of BitGo that the design rests on (a 0-confirmation webhook fires again at confirmation; whether a replacement keeps the `sequenceId`; whether failure states are reported) is to be checked in BitGo's test environment (#47).
