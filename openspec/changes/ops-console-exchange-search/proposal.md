# Proposal

## Why

An operator answering a Guest has no way to find the Exchange they are asking about or to see where its coins are (#36; #3, stories 71 and 72). The Ops Console can admit operators (#35, ADR-0025) and the Exchange record now holds a deposit and its Posting and screening steps (#18, #21), so the operator's read side can be built.

## What Changes

- `GET /ops/v1/exchanges` searches and lists Exchanges, newest first, a page at a time, by any of Exchange ID, Status, address (Deposit, Recipient or Refund) and transaction hash, the filters given combined.
- `GET /ops/v1/exchanges/{exchangeId}` shows one Exchange: its Status, its Stage, its Stage history, its deposit, its amounts and addresses.
- `GET /ops/v1/exchanges/{exchangeId}/postings` shows the Exchange's Postings, a page at a time, read from ledger-service through `ledger-service-client`.
- `GET /ops/v1/exchanges/{exchangeId}/compliance-record` shows the Exchange's compliance record, read from compliance-service through `compliance-service-client`.
- The operator actions taken on an Exchange are read through the existing `GET /ops/v1/operator-actions` with a new subject type `EXCHANGE` and the Exchange ID as the subject.
- None of these routes ever carries the action secret or its hash; the search reads a database view that does not select the hash.
- exchange-service gains `ledger-service-client` (`application.clients.ledger.url` from `LEDGER_SERVICE_URL`), and retries its reads of ledger-service and compliance-service on no answer or a 5xx, as the Architecture standard's read rule says.
- `ledger-service-api` and `compliance-service-api` test fixtures gain a page of Postings and a compliance record, for exchange-service's tests (Testing standard: another service's contract objects come from its `-api` fixtures). No main code of ledger-service or compliance-service changes.

## Capabilities

### New Capabilities

- `ops-console-exchanges`: the operator's search, list and view of Exchanges, and the reads of an Exchange's Postings and compliance record through exchange-service.

### Modified Capabilities

- `operator-audit-trail`: an Exchange becomes a subject whose operator actions can be read back (subject type `EXCHANGE`).

## Impact

- exchange-service: new Ops Console controller and mapper, query and ports in the domain, two client adapters, a Flyway migration (a generated column for the deposit's transaction hash, search indexes and the search view), `ledger-service-client` dependency and configuration, new contract types and the `EXCHANGE` subject type in `exchange-service-api` (additions only).
- The route list pinned by `RouteAdmissionIntegrationTest` grows by four ops routes.
- Test fixtures in `ledger-service-api` and `compliance-service-api`; because the diff then touches `ledger-service/`, the pull request waits for a human (issue-to-pr step 8).
- `docs/agents/harness.md` names the new client and routes.
