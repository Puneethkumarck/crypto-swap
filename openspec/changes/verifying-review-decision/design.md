# Design

## Context

See proposal.md for the reasons behind this change. Where things stand now:

- **The hold ends the Workflow.** `ExchangeWorkflowImpl.run` returns at `TODO(#38)` once `screen` answers hold or refuse. The Exchange stays in `DEPOSIT_HELD` (Verifying) with a completed Workflow, so nothing can follow a decision today.
- **compliance-service's side exists (#37).** `ComplianceServiceClient.recordReviewDecision` and `linkKycDocument` take an idempotency key and answer the decision or link on record. A replay gets the same body, so the caller cannot tell a first call from a replay. A key reused for another decision answers 422 `CSW-CMP-0008`.
- **The Ops Console's write pattern is set.** `OperatorRefundAddressService` (#42) checks and calls out, then `ExchangeOperatorCommandHandler` saves the Exchange, publishes its event (the outbox schedules the signal) and records the `OperatorAction` in one transaction (ADR-0026).
- **Learnings this change must heed:**
  - A new Stage that feeds existing steps needs every `*Unrequested` guard widened (#32).
  - A Stage that admits a write must emit the signal its Workflow waits for (#34).
  - A new writer of a field reopens the check-then-act of every Activity that reads it (#42).

## Goals / Non-Goals

**Goals:**
- One decision per held Exchange, recorded in compliance-service before the Exchange changes, applied once whatever is retried.
- A released Exchange takes exactly the path a clear screening takes, through the code that path already uses.

**Non-Goals:**
- **Undoing a decision.** A decided Exchange is no longer held, so the route refuses a second decision with 409.
- **Storing KYC documents in exchange-service.** The reference lives in compliance-service, as #37 decided.
- **A timeout on the review.** A held Exchange waits for an operator however long it takes; `delayed` stays false because the Guest is told it is in review.
- **A web Ops Console UI.** The Ops Console is exchange-service's `/ops/v1/**` API (#36).

## Decisions

1. **Two new Stages carry the decision: `DEPOSIT_RELEASED` and `DEPOSIT_REFUSED`, both Verifying.** The ops handler moves `DEPOSIT_HELD` to one of them in the transaction that records the operator action. The state machine then admits only the right next steps:
   - from `DEPOSIT_RELEASED`: the same transitions `DEPOSIT_SCREENING_COMPLETED` has (sweep, sweep failed, Awaiting Approval, the four refund entries);
   - from `DEPOSIT_REFUSED`: the four refund entries only.

   *Alternatives:*
   - *Keep `DEPOSIT_HELD` and store the outcome in a field.* Then `DEPOSIT_HELD` would admit a sweep whatever the field says, and every guard would have to read the field.
   - *Go back to `DEPOSIT_SCREENING_COMPLETED` on a release.* That rewrites history as if screening had passed, and publishes a Status change to Confirming, which no Guest should see.

   Both Stages map to Verifying with `noAction`, so a decision publishes no Status change. The Workflow's next step publishes the change the Guest sees (Exchanging, Awaiting Approval, Failed, Refund Pending).
2. **The decision's key, outcome and reason are kept on the Exchange** in a `review` JSON column (outcome, idempotency key, reason, decided-at as an ISO string, per the #32 learning). The route uses it to tell a replay (same key, outcome and reason) from a key reuse (same key, another outcome or reason: 422), without calling compliance-service. The operator is not stored on the Exchange: it is in compliance-service and the audit trail.
3. **The route's order:**
   1. Read the Exchange: answer a replay, or refuse an Exchange not in `DEPOSIT_HELD` with 409 `CSW-EXC-0036` (`REVIEW_NOT_OPEN`).
   2. Call compliance-service.
   3. Run the transactional handler. It reads the Exchange again and applies its own replay and Stage checks, so a concurrent decision loses with 409 `CSW-EXC-0022`.

   A failure after step 2 leaves the decision in compliance-service only. The same request again replays there (200) and applies here. compliance-service's 422 `CSW-CMP-0008` becomes `IdempotencyException` (422 `CSW-EXC-0018`). Any other failure is translated as `ComplianceServiceFailures` does (503 or 500, ADR-0019).
4. **The Workflow waits on a flag and reads the outcome through an Activity.** A new signal `reviewDecided()` sets a flag, as `approvalAnswered()` does. After a non-proceed screening, `run` waits on that flag with no timeout, then calls `ScreeningActivities.reviewOutcome(exchangeId)`. That Activity answers `RELEASE` if the Exchange has been in `DEPOSIT_RELEASED`, and `REFUND` if it has been in `DEPOSIT_REFUSED`.
   - A release goes on to the existing `checkAmountReceived` and the code after it.
   - A refund calls `refund(exchangeId, RefundReason.REVIEW_REFUSED)` and then cools down, as the outside-limits refund does.

   The signal carries no data, so a duplicate or early signal is harmless. Workflows that are running when this deploys passed the hold already or have not reached it, so the new code replays deterministically and needs no `Workflow.getVersion`. Exchanges already held under the old code have completed Workflows and are not resumed; none exist outside tests.
5. **`REVIEW_REFUSED` refunds from `REFUND_TRIGGERED`**, as `AMOUNT_OUTSIDE_LIMITS` does (Status Failed while sent). Refund Pending is only for an Exchange with no Refund Address. The reason flows to:
   - `FailedReason` in the API, the committed OpenAPI document and the website's generated client;
   - the status page's reason text;
   - `NoticeComposer.why`, so the Refund-Address-needed email says it.
6. **Guards widened (learning #32):**
   - `ExchangeCommandHandler.sweepUnrequested` admits `DEPOSIT_RELEASED`.
   - `refundUnrequested` admits `DEPOSIT_RELEASED` (a refund outside the limits) and `DEPOSIT_REFUSED`.
   - `requestSweep`, `awaitApproval`, `requestRefund`, `stopRefundUnavailable` and `stopWithoutRefundAddress` rely on the state machine, which the new transitions open.
   - The Exchange's exhaustive Stage switches (deposit fit, deposit progress, Status) take the two Stages beside `DEPOSIT_HELD`.
   - `refundAddressSettable` already admits them: Verifying is not excluded and no refund is recorded.
   - `awaitsRefundAddress` stays as it is: the Workflow does not wait for an address in these Stages, and the refund request re-checks the address inside its transaction (#42).
7. **The KYC link is audited once per key through the operator action table.** `exchange_operator_action` gains a nullable `idempotency_key` and a unique index on (action, subject type, subject, key).
   - The KYC route calls compliance-service, then records `LINK_KYC_DOCUMENT` with the key through `OperatorActionRepository.recordOnce`. It inserts in a transaction of its own, as `NoticeRepositoryAdapter.record` does (#41). A violation of that unique constraint (checked by name) is a replay when the operator and reason match, and a key reuse (422) when they differ.
   - The review actions carry no key: the Exchange's `review` field already makes them once per key, and an insert that could conflict inside the decision's transaction would mark it rollback-only.
   - A KYC link has no Exchange change to commit with, so ADR-0026's single transaction does not apply to it; if the database fails after compliance-service answered, the operator's retry with the same key records the action.

   *Alternative:* a per-key KYC table like `ActionLinkReissue`. It stores what compliance-service already holds.
8. **Validation mirrors compliance-service.** Both routes take the `Idempotency-Key` through `OperatorIdempotencyKeyHeader`, whose 3 to 36 visible ASCII characters match compliance-service's rule. The document reference mirrors `KycDocumentLinkRequest` (at most 256 characters, trimmed, well-formed). The operator name comes from the admitted key and is already at most 64 characters. compliance-service therefore never answers 400 to a request exchange-service admitted.

## Risks / Trade-offs

- **[A concurrent second decision is recorded in compliance-service but not applied.]** Two operators decide the same Exchange at once under different keys: both pass the first check and both are recorded in compliance-service, then one loses the version check with 409. → The audit trail and the Exchange show the applied decision. The 409 tells the losing operator their decision was not taken. The compliance record's list, oldest first, shows both, which #37's "a second review" scenario already allows.
- **[A decision applied but its compliance answer lost.]** This cannot happen: the Exchange changes only after compliance-service answered.
- **[Held Exchanges from before the deploy.]** Their Workflows completed. → None exist in any environment that keeps data; if one did, an operator would need #40's restart. This is recorded, not handled.

## Migration Plan

- Flyway `V18__38_add_exchange_review.sql`: adds `exchange.review JSON NULL`, plus `exchange_operator_action.idempotency_key VARCHAR(36) NULL` and the unique index. Both are additive; rolling back the code leaves unused columns.
- Deploy order needs nothing special: compliance-service's routes exist already.
