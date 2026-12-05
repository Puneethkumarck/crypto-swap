# Design: Awaiting Approval (#32)

## Context

Before the sweep, `AmountReceivedChecker` (#30) reads the pair's terms once from venue-service through `Estimator.limits` and answers `WITHIN_LIMITS` or `OUTSIDE_LIMITS`, writing nothing; the Workflow then sweeps or refunds. ADR-0024 admits that read and says #32's drift check reuses it. The Exchange stores the original Estimate as `sendAmount` and `receiveAmount`, not the price behind it. #31 left the shape for a Guest action on a waiting Exchange: a domain service checks the action secret first, the command handler saves the change with an `Idempotency-Key` on the aggregate, an aggregate event becomes an outbox entry, and the outbox handler signals the Workflow. A refund's in-flight Stage `REFUND_TRIGGERED` maps to Failed; #3 wants a refund after a decline or timeout to read Refund Pending.

## Goals / Non-Goals

**Goals**
- The drift check from the same terms read as the limits check, with the user's metric (decision comment on #32).
- Awaiting Approval with the Guest's approve or decline, a durable deadline, and a refund after a decline or timeout that reads Refund Pending.
- The status page's side-by-side Estimates and the answer buttons.

**Non-Goals**
- Delegates' Minimum Receive (ADR-0006): no Delegate channel exists in v1 (`Channel` is `WEB` only).
- The approval-needed email and emailed action tokens (#41): the route takes the action secret only.
- An operator's action on an Exchange in Awaiting Approval.

## Decisions

### D1. One terms read gives the limits and the fresh Estimate
`Estimator` gains `quote(Pair, CryptoAmount received)` returning the limits and, when the amount is within them, the Estimate for that send amount, from one `Pricing` (one `VenueTermsProvider.terms` call). `Pricing.estimate` throws outside the limits, so the limits are compared first and the Estimate made only within them. `AmountCheck` gains `DRIFTED`.

### D2. The metric
`expected = receiveAmount x received / sendAmount`; drifted when `fresh.receive < expected x (1 - threshold)`, computed in `BigDecimal` with `MathContext.DECIMAL128` and no rounding of `expected`, so "exactly at the threshold" proceeds. The comparison is a method on the `Exchange` (it owns the original Estimate) taking the fresh receive amount and an `ApprovalThreshold` value object (0 < t < 1).

### D3. The check writes on a drift
On `DRIFTED`, `AmountReceivedChecker` calls `ExchangeCommandHandler.awaitApproval(exchangeId, freshReceive)`, which moves the Exchange to `AWAITING_APPROVAL` (publishing the Status change) and stores an `Approval` value object: the fresh receive amount, the deadline (`clock.instant()` plus `approval-timeout`, truncated to micros), and later the answer, its `Idempotency-Key` and when it was given. It is one nullable JSON column `approval` (`@JdbcTypeCode(SqlTypes.JSON)`, amounts as decimal strings) added by `V12__32_add_exchange_approval.sql`. On a re-run the checker answers from the record before any read: `hasBeen(SWEEP_TRIGGERED)` gives `WITHIN_LIMITS`, `hasBeen(AWAITING_APPROVAL)` gives `DRIFTED`, a refund reason `AMOUNT_OUTSIDE_LIMITS` gives `OUTSIDE_LIMITS`. The Activity returns the answer and, on `DRIFTED`, the deadline, so the Workflow arms its timer from the record.

### D4. Stages
- `AWAITING_APPROVAL` (Status Awaiting Approval), entered from `DEPOSIT_SCREENING_COMPLETED` with `statusChanged`.
- From it: `SWEEP_TRIGGERED` and `SWEEP_FAILED` (approved; the existing sweep steps and `sweepUnrequested` accept it as their from-Stage), and the refund Stages `UNAPPROVED_REFUND_TRIGGERED`, `REFUND_FAILED`, `REFUND_UNAVAILABLE`, `REFUND_ADDRESS_MISSING`, each with `statusChanged`.
- `UNAPPROVED_REFUND_TRIGGERED` (Status Refund Pending) is the in-flight refund after a decline or timeout. It leads to `REFUND_COMPLETED` and `REFUND_FAILED`, both with `statusChanged` (the Status moves). `REFUND_ADDRESS_MISSING` to `UNAPPROVED_REFUND_TRIGGERED` publishes nothing (Refund Pending to Refund Pending).
- `RefundReason` gains `ESTIMATE_DECLINED` and `APPROVAL_TIMED_OUT`, with a method `refundStage()`: `REFUND_TRIGGERED` for `AMOUNT_OUTSIDE_LIMITS`, `UNAPPROVED_REFUND_TRIGGERED` otherwise. `refundSteps`, `recordRefund`, `awaitsRefund`, `settleRefund` (the failed branch) and `ExchangeCommandHandler.refundWait`, `refundTimedOut` and `applyRefund` read the refund's Stage through it instead of naming `REFUND_TRIGGERED`; the refund's reference is `{exchangeId}:{refundStage}`. `failRefund` from `UNAPPROVED_REFUND_TRIGGERED` moves to `REFUND_FAILED` with the Status change to Failed.
- The api's `ExchangeStage` mirror gains both Stages (an added enum constant; japicmp accepts it as compatible, checked by `make check`).

### D5. The answer route
`POST /v1/guest/exchanges/{exchangeId}/approval` (`GuestRoutes.APPROVAL`), body `ApprovalRequest(answer: APPROVE|DECLINE, actionSecret)` with the same secret pattern and a hidden `toString`, header `Idempotency-Key` through the guest resolver. `ApprovalService.answer` checks, in order: the secret (403 `CSW-EXC-0030`), `approvalAnsweredWith(answer, key)` (same key and answer: 200 unchanged; same key, other answer: `IdempotencyException`, 422 `CSW-EXC-0018`), `awaitsApproval(clock)` (Stage `AWAITING_APPROVAL`, no answer, deadline not passed; else `ApprovalNotWantedException`, 409 `CSW-EXC-0032`, `ErrorCodes.APPROVAL_NOT_WANTED = code(32)`). `ExchangeCommandHandler.answerApproval` re-reads in its transaction, records the answer, and returns the aggregate event `ApprovalAnswered`; `OutboxEventPublisher` schedules `ApprovalSignalEntry`, and `ExchangeOutboxHandler` signals `approvalAnswered()`, dropping it with an ERROR on a closed Workflow as #31 does. A race is settled by the record's optimistic lock: the loser's retry finds an answer and answers 409 (or 200 when it was the same key).

### D6. The Workflow
After `checkAmountReceived` answers `DRIFTED` with a deadline, the Workflow awaits `answered` (set by the signal) until the deadline, then always runs the Activity `closeApproval(exchangeId)`: it returns the answer on file, or, with none, records `TIMED_OUT` and returns it (re-run: returns the recorded one). `APPROVED` runs the existing `sweep(...)` and everything after; `DECLINED` and `TIMED_OUT` run the existing `refund(...)` with `ESTIMATE_DECLINED` or `APPROVAL_TIMED_OUT`, which already handles a missing Refund Address (Refund Pending, wait for the address signal). The record decides the race between the timer and a saved answer: the route refuses once `closeApproval` committed a timeout, and `closeApproval` follows an answer saved before it ran even if its signal had not arrived. A signal that arrives after `closeApproval` is ignored.

### D7. Configuration
`ExchangeProperties` gains `@NotNull @DecimalMin(exclusive) @DecimalMax(exclusive) BigDecimal approvalThreshold` and `@NotNull Duration approvalTimeout` (positive, checked in the record), with beans `ApprovalThreshold` and `ApprovalTimeout` as the other timeouts are. Every test context and `application*.yml` that sets the properties gets both.

### D8. Guest read and website
`GuestExchangeResponse` gains `approval` (`ApprovalResponse`: `received`, `receive`, `deadline`, nullable `answer` `APPROVED|DECLINED`), present only in Awaiting Approval; `FailedReason` gains the two values. The client gets `answerApproval(exchangeId, request, key)`. The OpenAPI document and the website's generated client are regenerated. The website's `ExchangeStatus` adds an Awaiting Approval section (both Estimates, the deadline through the existing `deadline` helper, buttons only with the secret), an answer action that keeps one `Idempotency-Key` per answer, numbers its request for `isNews` as the Refund Address form does, and two reason texts; no copy states a configured figure.

## Risks / Trade-offs

- **An answer saved after the deadline passes and before the timer's Activity runs**: `awaitsApproval` compares the deadline with the clock, so the route refuses it with 409 and the Guest sees the refund follow. Tested in `ApprovalServiceTest`.
- **A small under-deposit can trip the check** because the network fee is fixed (the user's accepted trade-off on #32): the Guest is asked rather than traded short.
- **Exchanges already past the check** are unaffected: the check runs only before a sweep, and the new column is nullable.
- **The PR waits for a human** (step 8.3): a decline or timeout sends a refund.

## Migration Plan

`V12__32_add_exchange_approval.sql` adds the nullable JSON column `approval` to `exchange`; renumber after any merge of `main` (learnings).
