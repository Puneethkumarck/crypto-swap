# Proposal

## Why

custody-service already publishes a deposit notification when a Guest's deposit is first seen and each time it gains confirmations (#17), but exchange-service does not consume it: every Exchange stays in Waiting whatever the Guest sends. #18 moves the Exchange to Confirming when its deposit is seen, keeps it there until the Asset's required confirmations are reached, shows the Guest what it is waiting for, and starts the Status topic that later consumers (the Notifier, Delegate webhooks; ADR-0006) follow.

## What Changes

- exchange-service consumes `custody.deposit-notifications.v1` through Spring Cloud Stream's Kafka binder, with bounded retries, a dead-letter topic (`custody.deposit-notifications.v1-dlq`, the suffix `CustodyTopics` names) and a dead-letter binding counted on `messaging.dlq.messages`, whose alert fires on any record (ADR-0014). The binder replaces Spring Boot's Kafka starter in exchange-service.
- The consumer only signals the Exchange's Workflow (ADR-0024). A notification with no Exchange ID (a deposit to an address no Exchange holds) is skipped: it is the operator's (#44). A signal to a Workflow that has closed is logged and dropped; a signal to a Workflow not yet started (its start lags creation) is retried.
- The Exchange Workflow waits for a deposit or the deposit deadline, whichever comes first. Once a deposit is seen, the deadline no longer ends it; it applies each deposit signal through an Activity, ignores a redelivered or stale one, and ends its wait once the required confirmations are reached (screening is #21).
- The Exchange aggregate gains its first Stage changes: `AWAITING_DEPOSIT` to `DEPOSIT_CONFIRMING` (Status Confirming) when the deposit is first seen, and `DEPOSIT_CONFIRMING` to `DEPOSIT_CONFIRMED` (Status still Confirming, until screening) when its confirmations reach the required count. It records the deposit: the vendor's transfer ID, the transaction hash, the amount received, the confirmations reached and the confirmations required.
- The confirmations each Asset needs are configuration, read from the same variables as custody-service (`DEPOSIT_CONFIRMATIONS_BTC`, `_ETH`, `_USDT_ERC20`, `_USDC_ERC20`) with the same defaults (2, 12, 12, 12).
- Each Status change is published through the outbox as an `ExchangeStatusChangedEvent` on `exchange-exchange-status-notifications`, keyed by the Exchange ID. The contract and the topic name live in `exchange-service-api`.
- `GET /v1/guest/exchanges/{exchangeId}` answers the deposit once one is recorded: its transaction hash, the amount received, and the confirmations reached and needed. The committed OpenAPI document and the website's generated client are regenerated.
- The website's status page shows Confirming with the confirmations reached and needed, and the deposit's transaction hash linked to a block explorer for its network.
- A deposit in an Asset other than the expected one, or a second transfer, is logged and changes nothing yet: moving such an Exchange to Verifying is #39.

## Capabilities

### New Capabilities

- `exchange-deposit`: how exchange-service takes custody-service's deposit notifications to an Exchange's Workflow, records the deposit and moves the Exchange to Confirming until its required confirmations are reached.
- `exchange-status-notifications`: the Status topic exchange-service publishes every Status change to, through the outbox.

### Modified Capabilities

- `exchange-workflow`: the state machine table lists the deposit's Stage changes, and the Workflow waits for a deposit as well as for the deadline.
- `exchange-creation`: reading an Exchange by Exchange ID also answers its deposit.
- `exchange-status-page`: Confirming shows the confirmations reached and needed and the deposit's transaction hash linked to a block explorer.

## Impact

- exchange-service: the Spring Cloud Stream Kafka binder in place of Spring Boot's Kafka starter; a deposit notification consumer and its dead-letter consumer; a Temporal signal and an Activity; the Exchange aggregate's deposit and Stage changes; a Flyway migration adding the deposit's columns to `exchange`; the outbox handler sending Status changes through `StreamBridge`; new configuration (`application.deposit-confirmations`, `application.event-routing`).
- exchange-service-api: `ExchangeStatusChangedEvent`, `ExchangeTopics`, `DepositResponse`, and a nullable `deposit` on `ExchangeResponse`. japicmp is still skipped (no baseline is published, #5).
- `exchange-service/openapi/guest-api.json` and `website/src/api/generated/` regenerated; the website's status page.
- custody-service is not changed: its `DepositNotification` contract is consumed as it is.
- `docs/agents/harness.md`: the exchange-service layout row and the build differences line.
