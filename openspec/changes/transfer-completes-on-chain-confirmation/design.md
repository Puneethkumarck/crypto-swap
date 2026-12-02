# Design

## Context

See proposal.md. Today a transfer goes `SEND_TRIGGERED` to `SEND_COMPLETED` (publishing the completed result) or `SEND_FAILED` (publishing the failed one) inside `TransferService`, under a committed claim (ADR-0022). The BitGo webhook route (`BitGoWebhookController` → `DepositNotificationService`) accepts only the Deposit Address wallets, fetches the transfer, and ignores anything that is not a live receive. `TransferWebhookService` gives each Deposit Address wallet webhooks at 0 and at each required count; holding wallets have none.

BitGo facts this design rests on (developers.bitgo.com reference, read 2026-12-02):

- `GET /api/v2/{coin}/wallet/{walletId}/transfer/{id}` takes "a transfer or transaction id".
- A transfer has `sequenceId`, `state` (`initialized`, `pendingApproval`, `signed`, `unconfirmed`, `confirmed`, `failed`, `rejected`, `removed`, `replaced`), `feeString`, top-level `replacedBy`/`replaces` (transaction IDs), and `metadata` entries `replacedBy`/`replaces` holding transfer IDs.
- A webhook with `numConfirmations` 0 fires "when the transfer is first seen and when it is confirmed". `listenToFailureStates` makes it fire for transfers that fail on chain.
- `removed` is "a chain reorg removed a confirmed transfer".

## Goals / Non-Goals

**Goals:** complete a transfer only at on-chain confirmation; settle it from a webhook as safely as from a delivery (one result, no guessed result); keep the Kafka contract unchanged.

**Non-Goals:** polling BitGo as a backstop for a missed webhook (would extend ADR-0021); a new operator-facing status (#35, #45); per-Asset confirmation counts for sends (BitGo's `confirmed` is enough); replacing webhooks registered before this change that lack `listenToFailureStates` (nothing is deployed yet).

## Decisions

### Lifecycle

```
SEND_TRIGGERED ──accepted──▶ SEND_COMPLETED ──confirmed──▶ CONFIRMATION_COMPLETED  (publishes completed)
      │                            └──failed/rejected/removed──▶ CONFIRMATION_FAILED (publishes failed)
      └──refused / moved no coins──▶ SEND_FAILED                                  (publishes failed)
```

The send step and the confirmation step are each a triplet (ADR-0011): `SEND_COMPLETED` is the confirmation step's trigger. `SEND_TRIGGERED → SEND_COMPLETED` publishes nothing (`StateMachine.noAction()`). A send already confirmed when first reported (a look-up after a lost answer, or a webhook that comes first) takes both transitions in one change, so the history keeps both. External status: `SEND_COMPLETED` is `PROCESSING`; `CONFIRMATION_COMPLETED` is `COMPLETED`; both failed states are `FAILED`. `TransferSettled.completed` is true for `CONFIRMATION_COMPLETED` only.

Alternative: one new `SEND_ACCEPTED` state between `SEND_TRIGGERED` and `SEND_COMPLETED`. Rejected: it breaks the triplet naming and changes what `SEND_COMPLETED` means silently.

The status columns are `VARCHAR(16)`; `CONFIRMATION_COMPLETED` needs 22, so V5 widens both to 32.

`isInFlight` is split: `awaitsSend()` (`SEND_TRIGGERED` only) guards the claim, the send attempt, the hold and the unclaim, so a redelivered accepted request never claims or sends again; it looks the send up under its dedupe key instead, with no claim, and hands a `Sent` answer to `TransferCommandHandler.report` as a webhook would (any other answer changes nothing, since it cannot prove the dead send is the recorded one); `isSettled()` (one of the three final states) decides whether a result was published. `returnedAlready` keeps treating every return but a failed one (`SEND_FAILED` or `CONFIRMATION_FAILED`) as holding the deposit; a confirmation failure lets the deposit go, as `fail` does.

New columns: `accepted_at` (set at `SEND_COMPLETED`), `overdue_alerted_at`, `overdue_alert_attempts`. Indexes: `(status, accepted_at)` for the overdue job, `vendor_transfer_id` and `transaction_hash` for webhook matching.

### What the vendor reports about a send

`SentTransfer` gains `confirmed` (BitGo state `confirmed`); its `destinationAddress` stays required on the delivery path. `VendorSend` gains `ReplacedUnresolved(reason)`: the adapter follows a `replaced` transfer itself (below) and returns the replacement as `Sent`, or `ReplacedUnresolved` when it cannot. `TransferService` turns `ReplacedUnresolved` into `TransferUnconfirmedException` (stays in flight, dead-lettered, as today).

### Following a replacement (in `BitGoWalletAdapter`)

For a `replaced` transfer: take the replacement's ID from `metadata` `replacedBy` (a transfer ID), else the first top-level `replacedBy` (a transaction ID, which the same route accepts); fetch it from the same wallet; repeat for a replacement that is itself replaced, at most 3 hops. The read is classified as `fetchTransfer` classifies the webhook's own read (ADR-0019): unavailable (timeout, 5xx, 429) → `WalletServerException` (webhook 503), a 4xx → `WalletClientException` (500), an unreadable or empty answer → `WalletResponseException` (500, as custody-service answers every unreadable vendor answer); each leaves the transfer as it is, BitGo delivers the webhook again, and a delivery is retried, then dead-lettered. No ID named, a dead state, or more than 3 hops → `ReplacedUnresolved`, logged at ERROR.

### The webhook route

`TransferNotice` gains the wallet it came from (`WalletSource`). `BitGoWebhookReader` accepts a holding wallet ID too and resolves its Asset by the holding wallet and the coin, as for a Deposit Address wallet (the ERC-20 Assets share the Ethereum holding wallet). `Wallet.fetchTransfer` fetches from that wallet and returns `VendorTransfer`, one of:

- `Receive(IncomingTransfer)`: any type but `send`, built as today;
- `Send(OutgoingTransfer)`: the transfer's ID, hash, `sequenceId`, the IDs and hashes it `replaces`, and its report (`Sent` with `confirmed`, `MovedNoCoins` for `failed`/`rejected`/`removed`, `ReplacedUnresolved`), or no report while it has no hash yet (`initialized`, `signed`, `pendingApproval`).

`DepositNotificationService` becomes `TransferNoticeService` (domain.webhook): it reads the notice, fetches once, and routes. A receive into a holding wallet is logged at INFO and dropped; a receive into a Deposit Address wallet goes to `DepositCommandHandler` as today; a send goes to the new `TransferConfirmationService` (domain.transfer). A move to the holding wallet fires on both wallets: the deposit wallet's send settles the transfer, and the holding wallet's receive publishes nothing.

### Matching and settling a send (`TransferConfirmationService`, `TransferCommandHandler.report`)

Matching, first hit wins: `sequenceId` as a public ID; the transfer's own ID or hash against `vendor_transfer_id` or `transaction_hash`; each ID or hash it replaces, the same way. A send that matches nothing is logged at INFO and answered 200.

On the webhook path the destination of a `Sent` is not known to the adapter; the service fills it from the transfer (its destination, or the holding wallet's address for a move to it, read through `Wallet.holdingAddressOf`, which calls nothing).

`report` is given the ID and hash of the send the webhook named, reads the transfer as it is now and acts on its current state, saving under its version. A dead send the transfer no longer records was replaced by the one it records, which may still confirm, so it fails nothing (ADR-0022). The adapter reports a dead send that itself `replaces` another as `ReplacedUnresolved`, as it does a dead replacement reached through `replacedBy`: the send it replaced may still move the coins.

A failed result names the request's destination, so a move to the holding wallet that failed on chain names none, as the contract says, although `sent_to_address` keeps the holding wallet's address the vendor accepted it for.

| Current | `Sent` unconfirmed | `Sent` confirmed | `MovedNoCoins` | `ReplacedUnresolved` |
| --- | --- | --- | --- | --- |
| `SEND_TRIGGERED` | accept | accept + complete | `SEND_FAILED`, ERROR | ERROR, no change |
| `SEND_COMPLETED` | record a new ID/hash if it differs (a replacement), else nothing | complete | `CONFIRMATION_FAILED`, ERROR, when the webhook's send is the recorded one (its ID or hash); else ERROR, no change | ERROR, no change |
| `CONFIRMATION_COMPLETED` | nothing | nothing (replay) | ERROR, nothing published | ERROR |
| `SEND_FAILED`, `CONFIRMATION_FAILED` | ERROR (coins moved after a failed result) | ERROR | nothing | nothing |

The webhook takes no claim. A webhook that settles a transfer a delivery holds changes its version, so the delivery's later save is refused on the version and retried, and that redelivery finds the transfer accepted or settled and publishes nothing ("Settled by a delivery whose claim was taken"). The delivery's own `accept` likewise reads the current state first and does nothing unless it is still `SEND_TRIGGERED`. Two webhooks racing on one transfer: the loser's save fails on the version, the route answers 409 (`CSW-CUS-0008`, the Architecture Standards' answer to an optimistic lock conflict), BitGo delivers again, and the replay changes nothing.

Alternative: the webhook takes the claim. Rejected: a live claim would make the webhook fail for up to 30 s, and the version already gives one result.

### Overdue alert

`TransferConfirmationOverdueJob` (application.job, ShedLock, `application.schedule.transfer-confirmation-overdue`, on by default, off in both test profiles) calls `TransferOverdueService.alertOverdue()`. It pages through `SEND_COMPLETED` transfers with `accepted_at` before now minus `application.transfer.confirmation-deadline` (default `PT2H`, env `TRANSFER_CONFIRMATION_DEADLINE`) and `overdue_alerted_at` null, 100 at a time, logs each at ERROR and sets `overdue_alerted_at` in its own transaction, which reads the transfer again and skips one a webhook settled or another run alerted on since. It makes no vendor call and changes no status. It follows the Architecture Standards' scheduled-job rule: a failure to record one alert is counted in `overdue_alert_attempts`, and the run goes on; at `application.schedule.transfer-confirmation-overdue.max-attempts` (default 5) the job logs the transfer at ERROR and alerts on it no more, which is the item's failed state (the transfer's own status is not changed, as it may still confirm). Pages are read by keyset (`accepted_at`, then the public ID) after the last transfer of the page before, so a run tries each transfer once and none holds the head.

### Webhook registration

`Wallet.holdingAccountOf(asset)` names each Asset's holding wallet account; `TransferWebhookService` needs `{0}` on each, merged by account, so the Ethereum holding wallet gets one webhook. `holdsTokens` also recognises a holding wallet whose Assets include a token. Added webhooks carry `listenToFailureStates: true`.

## Risks / Trade-offs

- [BitGo never sends a webhook for a send's confirmation (a webhook missed, suspended or misconfigured)] → the overdue job alerts an operator; a redelivered request also looks the send up and completes it if confirmed.
- [A replacement does not keep the `sequenceId`, or BitGo lists `replacedBy` differently] → matching also goes through recorded IDs and `replaces`; checked in BitGo's test environment (#47).
- [Whether a `transfer` webhook fires for `failed`, `replaced` and `removed` without `listenToFailureStates`] → set it on new webhooks; to confirm under #47.
- [`removed` before a completed result is published as failed, yet BitGo calls `removed` a re-org of a confirmed transfer, which may confirm again] → kept as the current spec has it (moved no coins); the ERROR log lets an operator check. Revisit under #47 if a removed send can return.
- [A replacement that BitGo reports without `replaces`, recorded as the send and then reported dead] → it fails the transfer on chain, as nothing in its report says it replaced a send; to check under #47 whether BitGo always lists `replaces`.
- [BitGo does not deliver again a webhook answered 409] → BitGo retries a webhook that is not answered 2xx; to confirm under #47 with the other webhook checks.
- [exchange-service waits minutes to hours for a result] → exchange-service does not consume transfer results yet; the ticket that does must not wait on them with a short timeout.

## Migration Plan

Flyway V5 widens the two status columns, adds the two columns and three indexes. Nothing is deployed, so no row is in `SEND_COMPLETED` with the old meaning. Rollback: revert the commit and drop the V5 columns by hand.
