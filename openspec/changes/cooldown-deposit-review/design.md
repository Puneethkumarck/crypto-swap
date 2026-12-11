## Context

#168 stops a cooldown deposit that compliance-service holds or refuses in `SCREENING_HELD`. Its Workflow (`ExtraDepositWorkflowImpl`) then waits for a change signal with no result wait, and the record keeps the Deposit Address. #38's review acts only on the Exchange's own deposit, and compliance-service records a decision under the Exchange ID only. The owner's additions on #169 (2026-12-11) govern this change:
- `KEEP` blocks the deposit;
- a deposit that compliance-service refused is reviewed here too;
- a deposit held for an unavailable vendor can be re-screened;
- the Guest is told only that the deposit is under review.

## Goals / Non-Goals

**Goals:**
- An operator review of a held cooldown deposit (`REFUND`, `KEEP`).
- A re-screen of a hold caused by an unavailable vendor, both on its own and before a `REFUND`.
- A kept deposit's report marker.
- The Verifying overlay while the review is open.
- The compliance-service contract change.

**Non-Goals:**
- Refund Pending and the holding move for a cooldown deposit with no Refund Address (#170). A `REFUND` decision on an Exchange with no Refund Address stops in `REFUND_ADDRESS_MISSING`, as #168's refund does, and keeps the address and the overlay.
- A business-day calendar for the report's deadline. The record shows that a report is due and when it was made, as addition 1 says, and no deadline date.
- An Ops Console UI. The Ops Console is the API.

## Decisions

### 1. The decision is applied by the operator's transaction, and the Workflow is unchanged

The routes change the record directly in `ExchangeOperatorCommandHandler`, through `ExchangeStateUpdater.apply` over `Exchange.onExtraDeposit(..., signal = true)`. The steps then publish `ExtraDepositChanged`, which signals the record's Workflow, and the overlay's Status change. The Workflow already waits for a change in `SCREENING_HELD`, and it waits the same way in `KEPT`. The steps do not go through #39's order queue (`ExtraDepositOrder`), which the Workflow carries out in `dueSteps`, for this reason. `ExtraDepositStepper` reads the fee only when the record's status needs one, before the handler runs. An order carried out in `SCREENING_HELD` would therefore move the record into a refund state without a fee, and then wait for a change that never comes. With the direct change, the next `next` call sees `REFUND_DECIDED`, reads the fee and orders the refund. No new Activity or signal is added, and no recorded history changes (ADR-0030). A recorded history for a held deposit refunded after a review is added, so that the replay test covers the path.

*Alternative rejected:* reusing `SCREENING_COMPLETED` for a `REFUND` decision. The record's history would then claim that screening let the deposit go on. `REFUND_DECIDED` keeps the record true, and `needsRefundFee` and `dueSteps` treat it as they treat `SCREENING_COMPLETED`.

### 2. States and transitions

New statuses: `KEPT` and `REFUND_DECIDED`. New transitions:

| From | To | By |
|---|---|---|
| `SCREENING_HELD` | `REFUND_DECIDED` | `REFUND`, vendor answered |
| `SCREENING_HELD` | `SCREENING_TRIGGERED` | `REFUND` or re-screen, vendor unavailable (publishes the next `SCREENING:{n}`) |
| `SCREENING_HELD` | `KEPT` | `KEEP` |
| `KEPT` | `REFUND_DECIDED` / `SCREENING_TRIGGERED` | `REFUND`, as from `SCREENING_HELD` |
| `KEPT`, `REFUND_DECIDED` | `DROP_POSTING_TRIGGERED` | reported drop |
| `REFUND_DECIDED` | `RETURN_TRIGGERED`, `REFUND_ADDRESS_MISSING`, `REFUND_UNAVAILABLE` | the Workflow's next step, as from `SCREENING_COMPLETED` |

`KEPT` is not in `POSTED_WITH_NO_RETURN_IN_FLIGHT`, `SETTLED` or `REFUSED_POSTINGS`. It is therefore not returnable, closable or retryable, and it keeps the address.

### 3. "The hold came from an unavailable vendor" is read from the compliance record

The deposit screening result topic carries no vendor result, by `deposit-screening`'s spec. Widening it would be a second contract change that nobody accepted. The compliance record read (`GET /internal/v1/compliance-records/{exchangeId}`, already behind `ComplianceRecordReader`) returns each deposit screening's `reference` and `result`. `CooldownDepositReviewService` reads it on the request path, which is not an Activity, so ADR-0024 does not apply. It finds the screening under the record's latest screening reference, and treats `UNAVAILABLE` as a re-screen. A missing screening, or a record that cannot be read, answers 503 and changes nothing.

### 4. Check, then act

The service reads the Exchange and the compliance record outside a transaction, and then calls the handler with the screening reference it decided on. Inside its transaction, the handler re-reads the record and requires that the record is still in an admitted state with the same latest screening reference. Otherwise it throws `ConcurrentChangeException` (409 `CSW-EXC-0022`, retryable), following learnings' "a new writer reopens the check-then-act".

### 5. Order of the side effects

The order follows #38's review. For `REFUND` and `KEEP`:
1. Validate the state.
2. Read the compliance record (`REFUND` only).
3. Record the decision in compliance-service under the operator's key, with `depositReference` set to the latest screening reference.
4. Apply the change, record the operator action and write to the outbox, in one transaction.

A failure after step 3 leaves a compliance decision with no change. The operator's retry under the same key is then answered 200 by compliance-service and applies the change. A re-screen and a report skip step 3.

### 6. Review actions on the record

`ExtraDeposit.reviewActions` is a list of `CooldownReviewAction` values: kind (`REFUND`, `KEEP`, `RESCREEN`, `REPORT`), idempotency key, reason, operator, the screening reference decided, whether it re-screened, the report's `madeAt` and `at`. It is stored as a JSON column `review_actions` on `exchange_extra_deposit` (default `JSON_ARRAY()`), with times as ISO-8601 strings (learnings: a JSON column loses microseconds). Derived values:
- `reportDue()`: the record was ever kept and has no `REPORT` action.
- `reportMadeAt()`: the `REPORT` action's `madeAt`.

A key is unique across the Exchange's extra-deposit orders and review actions. A replay of the same kind and body answers the current view. Any other use of a key is `IdempotencyException` (422 `CSW-EXC-0018`).

### 7. Screening references accepted after a hold

`isScreeningReference` today accepts every number up to the requests made, so that a late answer to a timed-out request still applies (#168). It now accepts only numbers above the count of requests made before the latest `SCREENING_HELD` entry. The Workflow's `sameStep` still hands every `SCREENING` result to `applyScreening`, which changes nothing for an old one, and the Workflow then awaits the current reference again.

### 8. Overlay

The new `ExtraDeposit.underReview()` holds for a `COOLDOWN` record whose history holds `SCREENING_HELD` and that is not settled. It is not tied to the current status, so the overlay stays on through a re-screen, `KEPT` and the refund, and publishes nothing in between.

`Exchange.status()` is Verifying when `openExtraDeposits() > 0 || anyUnderReview`. `verifyingReason()` is the first that applies:
1. own Verifying: `DEPOSIT_SCREENING`;
2. an open irregular deposit: `IRREGULAR_DEPOSIT`;
3. a cooldown deposit under review: `DEPOSIT_REVIEW`.

The `open_extra_deposits` column that the search view reads becomes the count of records that put the Exchange under the overlay: open ones plus those under review. The column keeps its name, and a migration comment records the change of meaning. `overlayChanged` already publishes the Status change on any change of `status()`. The Notifier maps Verifying to `ownStatus`, and its notice record keeps the Finished email from being sent twice.

### 9. compliance-service

- `ReviewDecisionRequest.depositReference`: nullable, at most 128 characters, trimmed, well-formed.
- `ReviewOutcome.KEEP`.
- `ReviewDecisionResponse.depositReference` and `ComplianceRecordResponse.ReviewDecision.depositReference`.
- The domain `ReviewDecision` gains `depositReference`, and `isSameDecision` compares it.
- The controller refuses `KEEP` without a reference, and `RELEASE` with one, with 400 `CSW-CMP-0001`.
- Migration: `review_decision.deposit_reference VARCHAR(128) NULL`, binary collation.

The japicmp baseline is empty, so nothing is compared yet. The fields are additive on the wire. exchange-service's #38 adapter sends `depositReference = null`, and the client's Jackson leaves out nulls or sends `null`. Both are valid.

### 10. Routes and errors

The three routes are on `CooldownDepositController` under `OpsRoutes`, with `@Secured(Roles.OPERATOR)`, `@OperatorIdempotencyKeyHeader` and reasons of at most 200 characters. The issue names the `{transferId}` path segment, so it identifies the record. New codes:
- `CSW-EXC-0043`: the review is not open.
- `CSW-EXC-0044`: a re-screen is not offered.
- `CSW-EXC-0045`: no report is due.

An unknown transfer, or an `IRREGULAR` one, answers 404 `CSW-EXC-0042`.

## Risks / Trade-offs

- **The compliance record may lag behind the hold.** compliance-service commits the screening and its result together through the outbox, so the screening is on record once a decision has arrived. A missing screening still answers 503, and the operator retries.
- **The overlay outlives a refund that stops.** A `REFUND` on an Exchange with no Refund Address keeps Verifying until #170 or an operator's close. That is intended, since the deposit is still unresolved.
- **The address stays held for a kept deposit for as long as it is kept.** That is the owner's decision: block until authorised.
- **The pull request waits for a human.** `REFUND` sends funds, so step 8.3 applies.
