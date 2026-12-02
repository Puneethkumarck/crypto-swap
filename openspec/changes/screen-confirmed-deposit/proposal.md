# Proposal

## Why

A deposit with the confirmations its Asset needs stops there today: the Exchange Workflow completes and nothing screens it (#18 left a `TODO(#21)`). Under ADR-0001 we hold the Guest's coins and must screen every deposit before it is swept (#3, stories 66 and 67), and the Ledger must show the deposit as owed to the Guest (#3, stories 85 and 87). Issue #21 builds that step; the sweep (#24) and the operator's review (#38) build on it.

## What Changes

- Once a deposit is confirmed, an Activity of the Exchange Workflow moves the Exchange to `DEPOSIT_POSTING_TRIGGERED` and publishes a deposit-received Posting request to ledger-service through the outbox: custody debited and owed-to-Guests credited with the amount received, with the reference `{exchangeId}:DEPOSIT_POSTING_TRIGGERED` (ADR-0024). The Workflow waits for ledger-service's result, as for every other request: recorded completes the step, refused or none within `EXCHANGE_POSTING_TIMEOUT` stops the Exchange for an operator.
- Once the deposit is recorded, an Activity moves the Exchange to a new Stage and publishes a deposit screening request to compliance-service through the outbox, with the reference `{exchangeId}:DEPOSIT_SCREENING_TRIGGERED`.
- exchange-service consumes ledger-service's Posting results and compliance-service's deposit screening results, each with bounded retries and a dead-letter topic, and signals the Exchange's Workflow with each one.
- The Workflow applies the result for its reference once: proceed completes the screening step (the Status stays Confirming until the sweep, #24); hold, or refuse, completes it and holds the Exchange in Verifying.
- The wait for the result has a configurable timeout (`EXCHANGE_SCREENING_TIMEOUT`). When it passes the Exchange stops for an operator: the step is marked failed, the Guest is told it is taking longer than usual, and the Workflow goes on waiting, so a late result is still applied.
- New Stages `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_COMPLETED`, `DEPOSIT_POSTING_FAILED`, `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED`, `DEPOSIT_SCREENING_FAILED` (all Confirming) and `DEPOSIT_HELD` (Verifying), with their transitions; the Stage-to-Status and transition tests are extended.
- The guest read of an Exchange gains `verifyingReason` (`DEPOSIT_SCREENING` while a screened deposit is held) and `delayed` (true while the Exchange waits for an operator). The committed OpenAPI document and the website's generated client follow.
- The website's status page shows Verifying with the reason and how to reach support by email quoting the Exchange ID, and shows the taking-longer notice when `delayed` is true.

## Capabilities

### New Capabilities

- `exchange-deposit-screening`: how exchange-service has a confirmed deposit screened by compliance-service, waits for the decision as a Workflow signal with a timeout, and moves the Exchange on or holds it in Verifying.

### Modified Capabilities

- `exchange-workflow`: new Stages and their Statuses, new transitions in the table, and the Workflow no longer completes when the deposit is confirmed.
- `exchange-deposit`: a confirmed deposit is recorded in the Ledger, a triplet whose result the Workflow waits for, and then screened, rather than being the end.
- `exchange-creation`: the guest read answers `verifyingReason` and `delayed`.
- `exchange-status-page`: Verifying shows its reason and the way to contact support; a delayed Exchange shows the taking-longer notice.

## Impact

- exchange-service: domain (`Exchange` Stages, state machine, events, command handler), Workflow and Activities, two new Kafka consumers and their dead-letter topics, two new outbox routes, configuration, the guest API model and mapper, the OpenAPI document. No database migration: the Stage columns are `VARCHAR(32)`.
- exchange-service's build gains `ledger-service-api` (for `PostingRequestedEvent` and `PostingProcessedEvent`) and its test fixtures; it already has `compliance-service-api` through its client.
- website: the status page and its generated API client.
- Test fixtures only under `ledger-service/` (`PostingFixtures.posted`, `refused`) and `compliance-service/` (`DepositScreeningFixtures.decisionOn`), so consumers share the contracts' fixtures; no production change there, and none under `custody-service/`.
