# Proposal

## Why

A Guest's deposit is the event every later step of an Exchange waits on, and today nothing in crypto-swap notices one. The custody vendor (BitGo) reports transfers into our wallets by webhook; custody-service must turn that report into a deposit notification the rest of the system can trust, so that a forged or replayed webhook cannot record a deposit (ADR-0012, issue #17).

## What Changes

- custody-service serves its first public route, `POST /webhooks/bitgo/transfers` (ADR-0012), and pins it beside `/internal/v1/**`.
- A webhook is accepted only with a valid BitGo signature (HMAC-SHA256 of the raw body under our webhook secret). A missing or bad signature is refused with 401 and nothing else happens.
- The webhook body is only a hint naming a transfer. custody-service fetches that transfer from BitGo through the Wallet interface and acts on BitGo's answer alone: the receiving address, the Asset, the amount, the transaction hash and the confirmations.
- custody-service records each deposit it has seen (vendor transfer ID and receiving address) with the confirmations it last published, and publishes a deposit notification the first time a deposit is seen and again each time its confirmations rise. A replayed webhook, or one whose transfer has not changed, publishes nothing new.
- A deposit notification carries the Exchange ID that holds the Deposit Address (none when no Exchange holds it), the Deposit Address, the vendor's transfer ID, the transaction hash, the confirmations and the amount in the Asset actually received. It is keyed by the Exchange ID, or by the Deposit Address when there is none (ADR-0014).
- Notifications are written through a transactional outbox (Namastack Outbox, as the Architecture standard requires) in the same commit as the deposit record, and sent to a Kafka topic after commit. The contract lives in `custody-service-api` and is checked by japicmp.
- New configuration: the BitGo webhook secret, the BitGo coin name of each Asset's transfers, the resource name prefix and the event routing. Kafka is added to custody-service and its test containers.

## Capabilities

### New Capabilities

- `deposit-notification`: custody-service turns the custody vendor's signed webhook into a trusted deposit notification on Kafka: signature check, re-fetch from the vendor, deduplication by vendor transfer and confirmations, and the published contract.

### Modified Capabilities

- `custody-service`: the route requirement changes from "no public route" to admitting the custody vendor's webhook route `/webhooks/bitgo/**` without a credential, beside `/internal/v1/**`.

## Impact

- `custody-service/custody-service`: new controller, domain service and records for deposits, Wallet interface methods and their BitGo implementation, outbox publisher and handler, Flyway migration for the deposit and outbox tables, configuration.
- `custody-service/custody-service-api`: new `DepositNotification` event contract (additive; japicmp has no baseline yet).
- Dependencies (custody-service only): Namastack Outbox 2.0.0 (`namastackVersion` in the root `gradle.properties`), Spring Cloud Stream with the Kafka binder (from the Spring Cloud BOM already imported), Testcontainers Kafka in the test fixtures.
- Deployment: new environment variables `BITGO_WEBHOOK_SECRET`, `KAFKA_BOOTSTRAP_SERVERS` and `RESOURCE_NAME_PREFIX`; the ingress forwards `/webhooks/bitgo/**` to custody-service (ADR-0017).
- Out of scope: consuming the notification (exchange-service, #18), so this change adds no Kafka consumer and no dead-letter topic; ADR-0014 already names the Deposit Address as the key of a notification with no Exchange ID, so no ADR edit is needed.
