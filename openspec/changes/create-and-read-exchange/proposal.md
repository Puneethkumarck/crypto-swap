# Proposal

## Why

A Guest can see an Estimate but cannot yet act on it: there is no Exchange to create, no Deposit Address to send to and no status to come back to (#12, parent #3). Creation is also where the Exchange lifecycle starts, so this change brings in the Exchange record with its Stage and Status, and the Exchange Workflow on Temporal (ADR-0005, ADR-0024).

## What Changes

- `POST /v1/guest/exchanges` creates an Exchange with no account. It takes the pair, the amount and the side it was entered on, a Recipient Address, an optional Refund Address, an optional email and the browser-made action secret. It needs an `Idempotency-Key` header that is a random (version 4) UUID, scoped to the web channel. It answers with the Exchange ID, the Status Waiting, the amount to send, the Estimate, the Deposit Address and the deadline for the deposit.
- Creation runs in this order. It makes a fresh Estimate within the pair's limits. It validates the Recipient Address and any Refund Address through custody-service, and screens the Recipient Address through compliance-service. Only then does it ask custody-service for a Deposit Address under the Exchange ID. It then records the Exchange, Stage `AWAITING_DEPOSIT` and Status Waiting, with channel `web` and only a hash of the action secret.
- The Exchange ID is a random UUID. The idempotency key and a hash of the payload map to the Exchange ID before the first call to another service. A retry with the same key therefore reuses the same Exchange ID and gets the same Deposit Address. The same key with a different payload is refused, and a refused creation leaves no Exchange.
- `GET /v1/guest/exchanges/{exchangeId}` reads an Exchange: its Status, amounts, Deposit Address and deadline. It never shows the Stage and has no side effect.
- Creation writes the Exchange and a Workflow start entry to a new transactional outbox (Namastack) in one transaction. The outbox relay starts the Exchange Workflow on Temporal, with the Exchange ID as Workflow ID. It retries until the start succeeds, and counts a Workflow already started, running or closed, as started. The Workflow arms the expiry timer to the deposit deadline. What happens when it fires is #29.
- exchange-service runs a Temporal worker. Workflow tests use Temporal's time-skipping test environment, and business tests use the Temporal dev server in a container.
- The Exchange aggregate has a Stage, a Stage-to-Status map and a state machine table. A Stage-to-Status test and a transition test prove them.
- New error codes `CSW-EXC-0015` to `CSW-EXC-0020`: invalid Recipient Address, invalid Refund Address, Recipient Address refused by screening, idempotency key reused, Exchange not found, and a 503 for a crypto-swap service that is unavailable at creation (ADR-0019, #80).
- `exchange-service-client` gains `createExchange` and `exchange`, and a retryable exception for the new 503. The committed OpenAPI document and the website's generated client are regenerated.

## Capabilities

### New Capabilities
- `exchange-creation`: creating an Exchange as a Guest and reading it back by Exchange ID. Covers the request and answer, validation, screening, Deposit Address assignment, idempotency, the action secret and the errors.
- `exchange-workflow`: the Exchange's Stage and Status, and the Exchange Workflow on Temporal. Covers the Stage-to-Status map, the Stage state machine, the start through the outbox and the expiry timer armed at the start.

### Modified Capabilities
None.

## Impact

- exchange-service. New domain packages `exchange` and `statemachine`, adapters for custody-service and compliance-service, persistence (Flyway V1: the Exchange, its Stage history, the creation request, and the Namastack outbox tables), an outbox publisher and handler, a Temporal worker and Workflow, controller routes and error codes.
- `exchange-service-api` and `exchange-service-client`. New request and response types, routes and a client exception. The changes are additive.
- The build. `temporalVersion` and `temporalImage` go in `gradle.properties`. `temporal-sdk`, Namastack Outbox, `uuid-creator`, `custody-service-client` and `compliance-service-client` are added to exchange-service.
- Tests. A Temporal dev server container joins `TestcontainersConfiguration`. WireMock stubs are added for custody-service and compliance-service.
- `exchange-service/openapi/guest-api.json` and `website/src/api/generated/` are regenerated. No website page changes; #13 builds the form.
- `docs/agents/harness.md`: the layout row, the build additions and the "runs today" table.
- No change to custody-service, compliance-service or ledger-service.
