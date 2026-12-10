# Proposal

## Why

When ledger-service refuses an unassigned deposit's Posting, the deposit stops in `DEPOSIT_POSTING_FAILED` or `RETURN_POSTING_FAILED` with no way out (#44, #119). A deposit whose own Posting was refused cannot be returned at all. Once the code that builds the entries is fixed, an operator needs a way to send the Posting again, as #40 gives an Exchange (#121).

## What Changes

- New Ops Console route `POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry`. It takes an operator's `Idempotency-Key` and a reason, and is offered only from `DEPOSIT_POSTING_FAILED` and `RETURN_POSTING_FAILED`. In one transaction it:
  - moves the deposit back to the matching `*_POSTING_TRIGGERED`;
  - publishes the Posting request rebuilt from the deposit as it is now, under a new numbered reference;
  - records the operator action `RETRY_UNASSIGNED_POSTING` (ADR-0025, ADR-0026).
- Numbered references, per the maintainer's decision of 2026-12-11 on #121:
  - the deposit Posting's retries are `{key}:DEPOSIT_POSTING_TRIGGERED:2`, `:3`, and so on;
  - the return Posting's retries add their own position after the return attempt, `{key}:RETURN_POSTING_TRIGGERED:{attempt}:2`;
  - first references stay as they are.

  ledger-service answers a reference it has refused only once, so a retry under the same reference would wait forever.
- Idempotency:
  - a request with a key used by any earlier retry of the deposit, with the same reason, answers 200 with the deposit as it stands;
  - the same key with another reason is 422 `CSW-EXC-0018`;
  - a retry from any other status is 409 with the new code `CSW-EXC-0038`.
- A Posting result for a reference the deposit no longer waits on, such as a redelivered refusal of the earlier reference, changes nothing, as today.
- ADR-0024 is not edited. Its retry sentence, amended by #40, already gives the rule this change follows: after a refusal, a retry uses a new numbered reference built again from the record. The 2026-12-10 comment's "amend ADR-0024" step is therefore already done; the 2026-12-11 decision replaces that comment where the two differ.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `unassigned-deposits`: new requirements for the operator's retry of a refused deposit or return Posting, its numbered references, its idempotency, and the business tests that drive it.
- `operator-audit-trail`: the action `RETRY_UNASSIGNED_POSTING`, read under subject type `UNASSIGNED_DEPOSIT`.

## Impact

- **exchange-service only:**
  - the `UnassignedDeposit` aggregate gets two transitions and a list of retry orders;
  - a new child table and Flyway migration;
  - a command handler method, a controller route, an error code and an exception;
  - two enum constants (domain and `-api` `OperatorActionType`);
  - a route constant and request record in `exchange-service-api`.
- No change to ledger-service, custody-service or any other service's contract. No funds move: the step is a Ledger record. So the pull request does not wait for a human under step 8.3.
- **Out of scope:** `DROP_POSTING_FAILED` also has no way out. The 2026-12-11 decision leaves it to its own follow-up issue.
