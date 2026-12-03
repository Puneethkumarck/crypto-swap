# Proposal

## Why

At Exchange creation, exchange-service has compliance-service screen the Recipient Address. When compliance-service answers something exchange-service cannot use (no decision, a body that is not JSON, a 2xx or 3xx it cannot read), creation answers a sanitised 500 and the Guest is told nothing they can act on. ADR-0019 counts such an answer as the called service being unavailable: retry as the standard allows, then answer the retryable 503. The Ops Console's read of the compliance record (#36) already does this; creation's screening does not (#115, found in the review of #36).

## What Changes

- An answer to the Recipient Address screening with no decision, no Exchange ID, or a body that cannot be read (any 2xx or 3xx status) makes creation answer 503 `CSW-EXC-0020` (`Service Unavailable`), not a sanitised 500.
- The screening call is tried up to three times when compliance-service is unavailable (no answer, a body that broke off, a 5xx, or an answer that cannot be used), with the standard's read back-off, before creation answers 503. This is safe because compliance-service's screening is idempotent per Exchange ID, Asset and address (see design.md).
- A decision about another Exchange, or a 4xx, stays a sanitised 500 `CSW-EXC-0500` logged at ERROR, tried once.
- The classification of a failed compliance-service call is shared between the screening and the compliance-record adapters, so the two cannot drift again.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `exchange-creation`: two added requirements beside "Other services unavailable at creation", which they do not contradict: an unusable screening answer counts as compliance-service unavailable, and the screening is retried while compliance-service is unavailable.

## Impact

- exchange-service only: `ComplianceServiceScreeningAdapter`, `ComplianceServiceRecordAdapter` (shared classification), their integration tests, the compliance-service WireMock stub, `GuestExchangeControllerIntegrationTest`, and comments on `DependencyRefusedException` and `ExchangeConfiguration`.
- No contract, `-client`, or other service changes; no path under `ledger-service/` or `custody-service/`, so the pull request need not wait for a human on that account.
- `docs/agents/learnings.md`: the #102/#36 entry that says the creation adapter still answers 500 is corrected.
