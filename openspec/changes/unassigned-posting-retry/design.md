# Design

## Context

`UnassignedDeposit` is a state machine with no timers. A refused Posting is its only way into `DEPOSIT_POSTING_FAILED` or `RETURN_POSTING_FAILED`, and today neither status has a transition out.

ledger-service records every reference it refuses. It answers a second request under that reference with silence (same entries) or `ReferenceReusedException` (other entries). A refusal depends only on the entries (`Posting.refusalReasonOf`). So a retry can succeed only under a new reference, once the code that builds the entries is fixed.

The maintainer decided on #121 (2026-12-11) to retry under a new numbered reference, with the Posting rebuilt from the deposit. That decision matches ADR-0024's retry sentence as #40 amended it, so no ADR changes.

Operator actions follow ADR-0025 (key) and ADR-0026 (recorded in the transaction of the change). The return route already keeps every return order in a child table unique on (deposit, key), and this change copies that.

## Goals / Non-Goals

**Goals:**

- Give both refused-Posting statuses one operator transition back to their `*_TRIGGERED` status, and publish the rebuilt request in the same transaction.
- Derive a reference that is new for each retry, and leave every first reference as it is, so recorded data and earlier results still match.

**Non-Goals:**

- `DROP_POSTING_FAILED`. The decision leaves it to its own follow-up issue, and the route answers 409 there.
- Showing the retries in `UnassignedDepositResponse`. The audit trail reads them.
- A `-client` method. No Ops Console route has one, and the business tests call these routes over HTTP, as the return's do.

## Decisions

1. **Retry orders live on the aggregate as `postingRetries`.**
   - Each is a `PostingRetry` holding:
     - the key, reason and operator;
     - which Posting it retried (`RetriedPosting.DEPOSIT` or `RETURN`);
     - for a return, its return attempt.
   - The command `PostingRetryOrder(idempotencyKey, reason, operator)` is what the route gives. `UnassignedDeposit.postingRetried(order, clock)` checks the status, appends the `PostingRetry` and then calls `changeState`, so the transition action builds the request from the deposit with the new retry counted.
   - Stored in `exchange_unassigned_deposit_posting_retry`, an `@ElementCollection` like `exchange_unassigned_deposit_return_order`, unique on (deposit, key). Migration `V21__121_unassigned_posting_retry.sql`.
   - Alternative: a JSON column like the Exchange's `recovery_orders`. It was rejected because the unique key would then not be in the database, which Architecture › Idempotency keys asks for, and the sibling return orders already use a child table.
2. **References are counted from the retries, not from refusals.**
   - `depositPostingReference()` appends `:{n+1}` when `n` deposit retries exist.
   - `returnPostingReference()` appends `:{n+1}` to `…:RETURN_POSTING_TRIGGERED:{attempt}` when `n` retries of that attempt exist.
   - Unlike the Exchange's `refused_postings`, no timeout ever leads here, so every retry follows a refusal and the count of retries is the count of refused references.
   - `awaitedReference()` reads these methods, so a late or redelivered result for an earlier reference is ignored by the existing check in `UnassignedDepositPostedHandler`.
3. **Two transitions**, `DEPOSIT_POSTING_FAILED → DEPOSIT_POSTING_TRIGGERED` and `RETURN_POSTING_FAILED → RETURN_POSTING_TRIGGERED`, reuse the existing actions `depositPostingRequest` and `returnPostingRequest`. Entries are therefore always rebuilt by the current code.
4. **One `@Transactional` method, `UnassignedDepositCommandHandler.retryPosting`.** No other service is called, so no non-transactional service sits in front. Under `getAndLock` it runs these steps in order:
   - replay check (200 as is, in any status);
   - key reuse (422);
   - status guard in the aggregate (`PostingRetryNotOfferedException`, 409 `CSW-EXC-0038`);
   - save, publish the event, then `actions.save(OperatorAction.keyed(... RETRY_UNASSIGNED_POSTING ..., key))`. `save`, not `recordOnce`, so the action joins the transaction (ADR-0026).

   The controller calls the handler directly.
5. **A dropped deposit can be retried.** A drop that came while the deposit Posting was refused sets `droppedAt`. The existing `postedSteps` then carries a `POSTED` for the retry on to the mirror Posting, as it does for a drop while the Posting is in flight. Refusing the retry there would leave the Ledger without the deposit and without its reversal, a status nobody can leave.
6. **Action type `RETRY_UNASSIGNED_POSTING`** (24 characters; the column is 32), added to both the domain and the `-api` enum. Adding a constant is binary compatible for japicmp.

## Risks / Trade-offs

- **[An operator retries before the code is fixed]** → The retry is refused again and the deposit returns to `*_POSTING_FAILED` with an ERROR. The next retry takes the next number. Covered by the "Retried Posting refused again" scenario in `UnassignedDepositTest` and `UnassignedDepositPostedHandlerTest`.
- **[A redelivered refusal of the earlier reference arrives after the retry]** → `awaitedReference()` no longer names it, so nothing changes. A `UnassignedDepositPostedHandlerTest` case covers it.
- **[Two operators press at once]** → The row lock in `getAndLock` serialises them. The second sees `*_TRIGGERED` and answers 409, or, with the same key, a replay. The integration test covers it in `UnassignedDepositControllerIntegrationTest`.
- **[The audit write fails after the state change]** → One transaction, rolled back. An integration test proves it with a temporary check constraint on `exchange_operator_action`.

## Migration Plan

Flyway `V21` creates the child table. Existing rows have no retries, so every reference they derive is unchanged. Rolling back to the previous image is safe only while no deposit waits on a retried Posting: the old image derives the first reference, so it would ignore the `…:2` result and leave the deposit in `*_POSTING_TRIGGERED` with no retry route. Before a rollback, check that no deposit in `DEPOSIT_POSTING_TRIGGERED` or `RETURN_POSTING_TRIGGERED` has a row in `exchange_unassigned_deposit_posting_retry`, or wait for those results.
