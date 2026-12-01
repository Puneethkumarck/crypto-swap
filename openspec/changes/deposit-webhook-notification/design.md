# Design

## Context

custody-service (#10) holds the Deposit Address pool and a Wallet interface with a BitGo adapter (BitGo Express over OpenFeign). It has no public route, no Kafka and no outbox. ADR-0012 makes `/webhooks/{vendor}/**` public and the webhook a hint; ADR-0014 puts every event on Kafka through the publisher's outbox, keyed by the Exchange ID, and already names the Deposit Address as the key of a notification with no Exchange ID (so the refinement the issue asks for is in place). The Architecture standard fixes the outbox: Namastack Outbox 2.0.0 on JDBC, an `EventPublisher<T>` port, an `OutboxEventPublisher` under `MANDATORY` propagation, one `{Service}OutboxHandler` sending through Spring Cloud Stream's `StreamBridge` to the route `EventRouting` names, and a fallback handler that logs and counts.

BitGo facts this design relies on (BitGo developer docs): a webhook is a POST whose `X-Signature-SHA256` header is the HMAC of the payload under the webhook's secret, 64 lowercase hex characters; BitGo retries a delivery that does not get a 2xx up to 7 more times over about 8 hours; a transfer notification carries `type: "transfer"`, `wallet`, `coin`, `transfer` (the transfer ID), `hash` and `state`; BitGo recommends fetching the transfer (`GET /api/v2/{coin}/wallet/{walletId}/transfer/{transferId}`, which BitGo Express proxies) before acting. A fetched transfer has `id`, `coin`, `wallet`, `txid`, `confirmations`, `state` (`unconfirmed`, `confirmed`, `failed`, `removed`, `replaced` and others), `type` (`send`, `receive`) and `entries`, each with `address`, `wallet` (present for addresses of a wallet we can see) and `valueString` in base units.

## Goals / Non-Goals

**Goals:**
- The signed webhook leads to a deposit notification on Kafka built only from the vendor's API.
- One notification per deposit and confirmation count, however often or concurrently the webhook arrives.
- The first outbox and Kafka publisher in custody-service, built as the standard says, for #22 to reuse.

**Non-Goals:**
- Consuming the notification and the confirmations an Exchange needs (exchange-service, #18). custody-service consumes no topic in this change, so the issue's "bounded retries and a dead-letter topic" criterion has nothing to bind to here; #18 carries it for the consumer.
- Polling BitGo for missed webhooks, and an operator list of unassigned deposits (#44).
- Fireblocks or any second vendor route.

## Decisions

### 1. The webhook is processed synchronously and answered 503 when BitGo is unavailable
The controller verifies the signature, fetches the transfer, records and schedules the notification, then answers 200. When the fetch finds BitGo unavailable it answers 503 (ADR-0019) and records nothing, and BitGo redelivers the webhook on its retry schedule.
*Alternative:* store the hint, answer 200 at once and fetch from a Kafka consumer or job with its own retries and dead-letter topic. It decouples us from BitGo's latency but adds a stored-hint table, a consumer and a topic to recover from an outage BitGo's own redelivery already covers. Rejected for v1.

### 2. Signature check and hint reading belong to the vendor adapter
The Wallet interface gains `Optional<TransferNotice> readTransferNotice(byte[] body, @Nullable String signature)` and `IncomingTransfer fetchTransfer(TransferNotice notice)`. The BitGo adapter computes HMAC-SHA256 over the raw body bytes with the webhook secret and compares with `MessageDigest.isEqual` before parsing; it throws `WebhookSignatureException` (401, `CSW-CUS-0007`) on a missing or wrong signature. It then parses the body, ignores (empty) a type other than `transfer`, and resolves the Asset whose configured wallet ID and transfer coin equal the body's `wallet` and `coin`; a wallet that is not ours is ignored with a WARN log, and a coin no Asset uses arriving in one of our wallets is ignored with an ERROR log for an operator (nothing can express it as a `CryptoAmount`). Only then is the transfer ID read, so a webhook about someone else's wallet is never refused. The route reads at most 64 KiB of body before the signature is checked. The transfer ID must match `^[0-9a-f]{32}$` or the request is refused with 400. The fetch path is built from our configuration (coin and wallet ID of the resolved Asset) and the validated transfer ID, never from body text. The domain never sees a BitGo type, so a second vendor adds an adapter, not domain code (ADR-0004).
*Alternative:* a servlet filter for the signature. It would keep the controller simpler but put vendor knowledge in the application layer and need body caching; the adapter already owns BitGo's formats.

### 3. A fetched transfer becomes credits to our wallet
The adapter maps a fetched transfer to `IncomingTransfer(transferId, transactionHash, confirmations, live, incoming, credits)`, where `live` is state `unconfirmed` or `confirmed` and each credit is an entry whose `wallet` is the Asset's wallet ID and whose value is positive, as `Credit(address, CryptoAmount)`. The amount's Asset is the one whose configured transfer coin equals the fetched transfer's `coin` (USDC arriving at an address handed out for USDT is reported as USDC). The base-unit string is divided by the Asset's decimals, and entries for the same address are added up. A transfer that is not a live receive is reported without credits and without checking its hash or confirmations, so it is acknowledged rather than refused. A transfer whose coin matches no Asset is logged at ERROR and publishes nothing: no `CryptoAmount` can express it, and an operator must handle it by hand.
Each Asset's wallet gets an optional `transfer-coin` (default: its `coin`), because BitGo names ERC-20 transfers by the token (`usdt`, `usdc`) while their addresses are issued by the `eth` wallet.

### 4. A deposit record per transfer and address, serialised by the pool lock
A new `deposit` table holds one row per (vendor transfer ID, address), unique on that pair, with the Exchange ID found at first sight (nullable), the Asset, amount, transaction hash, the confirmations last published, and timestamps. `DepositCommandHandler.record(IncomingTransfer)` runs in one transaction: it takes the Asset's pool row lock (`DepositAddressRepository.lockPool`, the lock assignments already use), and for each credit either inserts a new deposit and publishes, or, when the vendor's confirmations exceed the stored ones, updates the row and publishes; otherwise it does nothing. Two concurrent deliveries therefore run one after the other and the second sees the first's row. The unique key is a second guard.
The Exchange ID comes from the pool slot whose address equals the credited address, found by address alone because the ERC-20 Assets share Ethereum addresses; MySQL's default case-insensitive collation matches an Ethereum address in another case. The deposit takes the pool's spelling of the address, so one address is always one Kafka key. The Exchange ID is fixed at first sight, so a release of the address before confirmations finish does not move the deposit to another Exchange.
*Alternative:* deduplicate on BitGo's notification `idempotencyKey`. It would block a replay of the same delivery but not a second notification for the same state, and it trusts the body; the vendor's own confirmations are the fact we publish.
The deposit record has no lifecycle (no status, only a confirmation count that rises), so the standard's state machine, `ChangeResult` and status history do not apply; it has an internal time-based ID and is identified outside by the vendor's transfer ID and address.

### 5. Contract, topic and key
`custody-service-api` gains `com.cryptoswap.custody.api.event.DepositNotification(@Nullable UUID exchangeId, String depositAddress, String transferId, String transactionHash, int confirmations, AssetCode asset, BigDecimal amount, Instant firstSeenAt)`; `firstSeenAt` is when custody-service first saw the deposit and is the same on every notification of it. `EventRouting` (`application.event-routing.outbound.DepositNotification`) routes it to KAFKA, destination `custody.deposit-notifications.v1`; the version in the topic name lets a breaking contract go to a new topic beside the old. The topic carries no `{env}-cswap-` prefix: the Coding standard puts one on every destination, but ADR-0015 says that prefix names nothing in v1, and the ADR wins. The outbox key, and so the Kafka key, is the Exchange ID, or the Deposit Address when there is none (ADR-0014).

### 6. The outbox as the standard writes it
`OutboxEventPublisher` in `infrastructure.stream` implements `EventPublisher<DepositNotified>` under `@Transactional(propagation = MANDATORY)` and calls `outbox.schedule(contract, key)`. `CustodyOutboxHandler` sends through `StreamBridge` with the key as `KafkaHeaders.KEY` and throws when the send fails; its `@OutboxFallbackHandler(disposition = FAIL)` logs at ERROR and increments `outbox.records.failed`. A Flyway migration creates `custody_outbox_record`, `custody_outbox_instance` and `custody_outbox_partition` from Namastack's MySQL schema; schema initialisation is off and the `namastack.outbox` block is the standard's. The Kafka binder's producer is synchronous (`spring.cloud.stream.kafka.default.producer.sync: true`): by default `StreamBridge.send` returns once the record is handed to the producer, so a broker that never takes it would leave the outbox record completed and the notification lost; with `sync` the send throws and the outbox retries. An `outbox.records` gauge (tag `status`: `NEW`, `FAILED`), read from the outbox table, carries the standard's alerts on failed and stuck records.

## Risks / Trade-offs

- [BitGo stops retrying after about 8 hours of our or its outage] → a deposit could go unnoticed; the operator list of unassigned deposits (#44) and a later reconciliation job are where it would surface. Recorded here, not built.
- [A deposit of a coin we do not support publishes nothing] → logged at ERROR with the transfer ID for an operator; exchange-service never sees it.
- [The pool row lock serialises all deposits of an Asset with its assignments] → each holder runs a few short statements; v1 volumes are small.
- [A transfer whose hash changes (replaced) keeps its first row] → only `unconfirmed` and `confirmed` transfers publish; a replacement arrives as a new transfer ID.
- [Signature header semantics] → BitGo documents the header and the hex shape but not every byte of the computation; we hash the raw body, as its examples do. A business test pins the scheme, and the vendor sandbox check (#47) confirms it.

## Migration Plan

New tables only (V2 migration). Deploy with `BITGO_WEBHOOK_SECRET` and `KAFKA_BOOTSTRAP_SERVERS` set, create the webhook at BitGo for each wallet with that secret, and let the ingress forward `/webhooks/bitgo/**`. Rollback: remove the BitGo webhook; the tables can stay.
