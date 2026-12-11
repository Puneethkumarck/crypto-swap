# Proposal

## Why

When ledger-service refuses the mirror Posting of an unassigned deposit reported dropped, the deposit stops in `DROP_POSTING_FAILED`, logged at ERROR, with no way out. The Ledger then still shows the deposit as owed to an unknown sender although custody-service no longer holds it. #121 gave `DEPOSIT_POSTING_FAILED` and `RETURN_POSTING_FAILED` an operator retry and left `DROP_POSTING_FAILED` to this issue (#173).

## What Changes

- `POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` is also offered from `DROP_POSTING_FAILED`. In one transaction it:
  - moves the deposit back to `DROP_POSTING_TRIGGERED`;
  - publishes the drop Posting rebuilt from the deposit under a new numbered reference;
  - records the operator action `RETRY_UNASSIGNED_POSTING`, as #121's retries do.
- The drop Posting's n-th retry uses `{key}:DEPOSIT_DROPPED:{n+1}`. Its first reference, `{key}:DEPOSIT_DROPPED`, is unchanged. This follows the maintainer's decision of 2026-12-11 on #121 and ADR-0024's retry sentence: after a refusal, the retry takes a new numbered reference, built again from the record.
- Idempotency, the 409 `CSW-EXC-0038` from any other status, and the audit trail are #121's, unchanged.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `unassigned-deposits`: the retry is offered from `DROP_POSTING_FAILED` too, with its numbered reference, and the business tests drive a refused drop Posting to completion.

## Impact

- **exchange-service only:**
  - `RetriedPosting.DROP`;
  - one transition, `DROP_POSTING_FAILED → DROP_POSTING_TRIGGERED`, reusing `dropPostingRequest`;
  - `dropPostingReference()` numbered from the drop retries.
- No migration: `exchange_unassigned_deposit_posting_retry.posting` is a `VARCHAR(16)` with no check on its values.
- No route, error code or action type is added, and no other service's contract changes.
- No funds move: the step is a Ledger record. So the pull request does not wait for a human under step 8.3.
