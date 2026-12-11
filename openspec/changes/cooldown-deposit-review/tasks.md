## 1. compliance-service contract

- [x] 1.1 `compliance-service-api`: `ReviewOutcome.KEEP`, `ReviewDecisionRequest.depositReference` (nullable, ≤128, trimmed, well-formed), `ReviewDecisionResponse.depositReference`, `ComplianceRecordResponse.ReviewDecision.depositReference`; fixtures and invalid-request provider. Verify: `ReviewDecisionRequestTest`.
- [x] 1.2 Domain `ReviewDecision.depositReference`, `isSameDecision` compares it; `ReviewOutcome.KEEP`; controller/service refuse `KEEP` without a reference and `RELEASE` with one (400 `CSW-CMP-0001`); migration `deposit_reference`; entity and mappers. Verify: `ReviewDecisionTest`, `ReviewServiceTest`, `ReviewMapperTest`, `ReviewEntityMapperTest`, `ReviewRecordRepositoryAdapterIntegrationTest`, the controller's integration test (keep recorded, key reused for another deposit, reference where it does not belong).

## 2. exchange-service domain

- [x] 2.1 `ExtraDeposit`: statuses `KEPT`, `REFUND_DECIDED`; `CooldownReviewAction` list; transitions per design Decision 2; `needsRefundFee`/`dueSteps` treat `REFUND_DECIDED` as `SCREENING_COMPLETED`; drop from `KEPT`/`REFUND_DECIDED`; `underReview()`, `reportDue()`, `reportMadeAt()`, `latestScreeningReference()`; review steps (`reviewedSteps(order, rescreen, expectedReference)`, `rescreenedSteps`, `reportedSteps`) with replay and key-reuse checks; screening references accepted only since the latest hold. Verify: `ExtraDepositTest` per transition and refusal, `KEPT` refuses return/close/retry, old reference ignored after a re-screen.
- [x] 2.2 `Exchange`: `status()`/`verifyingReason()` with `DEPOSIT_REVIEW`; the overlay count; review steps through `onExtraDeposit` with the change signal and the overlay's Status change; key unique across orders and review actions. Verify: `ExchangeExtraDepositTest` (Verifying on hold, none published through re-screen/keep/refund, Finished again on settlement, reason order).
- [x] 2.3 `CooldownDepositReviewService` (state check, compliance record read for `REFUND` and re-screen, compliance decision, handler call) and `ExchangeOperatorCommandHandler` methods (re-check in the transaction, `ConcurrentChangeException`, operator action keyed, outbox). `ComplianceReviewRecorder.recordReviewDecision` takes an optional deposit reference. New `OperatorActionType` values and domain exceptions. Verify: `CooldownDepositReviewServiceTest`, `ExchangeOperatorCommandHandlerTest` (each method run twice changes once; concurrent change), `ExtraDepositStepperTest` (fee read in `REFUND_DECIDED`).

## 3. exchange-service persistence, adapters and routes

- [x] 3.1 Migration: `review_actions` JSON column on `exchange_extra_deposit`; comment on `open_extra_deposits`'s new meaning; `CooldownReviewActionJson`; entity mapper; the column written from the overlay count. Verify: `ExchangeEntityMapperTest`, `ExchangeRepositoryAdapterIntegrationTest` round trip (odd microseconds), search by Verifying finds a held cooldown deposit.
- [x] 3.2 `ComplianceServiceReviewAdapter` sends the deposit reference; compliance record reader exposes the deposit screenings' result. Verify: `ComplianceServiceReviewAdapterIntegrationTest`, `ComplianceServiceRecordAdapterIntegrationTest`.
- [x] 3.3 `-api`: `OpsRoutes` paths, `CooldownDepositReviewRequest` (`REFUND`/`KEEP` enum of its own), `CooldownDepositRescreenRequest`, `CooldownDepositReportRequest`, `OpsExtraDepositResponse` (`underReview`, `reviewActions`, `reportDue`, `reportMadeAt`), `ExtraDepositStatus.KEPT`/`REFUND_DECIDED`, `VerifyingReason.DEPOSIT_REVIEW`, `OperatorActionType` values; `CooldownDepositController`; error codes 0043–0045 in `GlobalExceptionHandler`; mappers; OpenAPI document. Verify: `CooldownDepositControllerIntegrationTest` (200, 401, 404, 409s, 422, 400 for `RELEASE` and a future time, 503), `OpsExchangeMapperTest`, `GuestMapperTest`, OpenAPI drift.

## 4. Workflow history

- [ ] 4.1 Record a history of a held cooldown deposit refunded after a review; replay tests pass. Verify: `ExtraDepositWorkflowReplayTest`.

## 5. Website

- [x] 5.1 Regenerate the API types; `DEPOSIT_REVIEW` copy: a later deposit is under review, with the support link, naming no compliance, screening, refund or return. Verify: `ExchangeStatus.test.tsx`.

## 6. Business tests and docs

- [ ] 6.1 `CooldownDepositReviewBusinessTest`: held deposit refunded (Verifying while held, own Status after); kept deposit (Verifying, return refused 409, report recorded); unavailable hold re-screened then refunded; decision refused from another state. Verify: run with `--tests`.
- [ ] 6.2 ADR-0011 refinement line, CONTEXT.md (**Status**, **Cooldown deposit**), `harness.md` Layout rows for exchange-service and compliance-service, learnings that state the old behaviour. Verify: `grep -rn "never counts as open\|keeps the Status" docs CONTEXT.md` shows no stale statement.
