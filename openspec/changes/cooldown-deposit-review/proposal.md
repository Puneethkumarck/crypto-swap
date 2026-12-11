## Why

A cooldown deposit that screening holds or refuses stops in `SCREENING_HELD` with an ERROR line and keeps the Deposit Address for ever: nothing can decide it, and the Guest is not told. #38's review acts only on the Exchange's own deposit. #140's split (decision 2026-12-10, point 1) and the owner's additions on #169 (2026-12-11) call for a review of its own (#169, 140b).

## What Changes

- New Ops Console action `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/review-decision` with outcomes `REFUND` and `KEEP`. It is admitted by the operator key (ADR-0025), takes the operator's `Idempotency-Key`, and is recorded in compliance-service and in the operator audit trail (ADR-0026). It acts on a cooldown deposit in `SCREENING_HELD`, which a `HOLD` or a `REFUSE` leaves it in, or in the new status `KEPT`. A decision on a record in any other state is refused with 409.
  - `REFUND` refunds the deposit to the Refund Address on file, as #168 does. If the hold came from an unavailable screening vendor, the deposit is screened again first, under the next reference. `PROCEED` then refunds it, and a hold puts it back in `SCREENING_HELD` for a new decision.
  - `KEEP` blocks the deposit in `KEPT`. It cannot be returned, closed, retried or refunded until a later `REFUND` decision. The deposit keeps the Deposit Address. Its record shows that a report is due and, once an operator records it, when the report was made.
- New Ops Console action `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/re-screen`: a record held because the screening vendor was unavailable is screened again without a compliance decision. Whether the vendor was unavailable is read from compliance-service's record of the screening (`GET /internal/v1/compliance-records/{exchangeId}`, result `UNAVAILABLE`). The result topic stays as it is.
- New Ops Console action `POST /ops/v1/exchanges/{exchangeId}/cooldown-deposits/{transferId}/report`: an operator records when the report on a kept deposit was made.
- **compliance-service contract change** (`compliance-service-api`, additive):
  - `ReviewDecisionRequest` gains an optional `depositReference`, the screening reference of the deposit decided.
  - `ReviewOutcome` gains `KEEP`.
  - The decision and the compliance record's review decisions carry the reference back.
  - The reference counts towards the idempotency fingerprint.
  - `KEEP` needs a deposit reference, and `RELEASE` refuses one.
  - Adding `KEEP` goes beyond the one field the issue names. It follows from the accepted outcomes, because the compliance record must be able to hold a `KEEP` decision.
- **Verifying overlay reversed for held cooldown deposits:** a cooldown deposit that screening held, and that has not yet settled, makes the Exchange read Verifying on top of its Stage's Status. This covers `SCREENING_HELD`, a re-screen, `KEPT`, and a refund under way after a review. It uses the new `verifyingReason` `DEPOSIT_REVIEW`. The overlay and its Status changes are published once on entry and once on settlement, and the Status then returns to the Stage's own.
- The website's status page says only that a later deposit is under review, never why (SAR confidentiality), and the Guest's answer is the same whatever the cause of the hold.
- The Ops Console's extra-deposit view shows whether each record is under review, its review actions, whether a report is due and when it was made; whether a re-screen fits, the operator reads from the screening result in the Exchange's compliance record.

## Capabilities

### New Capabilities

- `cooldown-deposit-review`: the review of a held cooldown deposit: the decision route, its outcomes, re-screening, the kept deposit's report, idempotency, audit and business tests.

### Modified Capabilities

- `extra-deposits`: a held cooldown deposit now reads Verifying (the overlay requirement), the `KEPT` state, re-screening, and the screening references accepted after a hold.
- `compliance-review`: the optional deposit reference, the `KEEP` outcome, the fingerprint and the validation.
- `exchange-status-page`: Verifying's new reason and its copy.
- `ops-console-exchanges`: the extra-deposit view's review fields, and the search by Verifying.
- `operator-audit-trail`: the new actions, read under their Exchange.

## Impact

- **exchange-service:**
  - Domain: `ExtraDeposit` (status `KEPT`, review decisions, report, re-screen, the screening references accepted), `Exchange` (overlay, `verifyingReason`) and a new `CooldownDepositReviewService`.
  - `ExchangeOperatorCommandHandler`, `ComplianceReviewRecorder` and `ComplianceServiceReviewAdapter`, the compliance record read, three new routes and `OpsRoutes`, the OpenAPI document, and `-api` (request and response models, `ExtraDepositStatus.KEPT`, `VerifyingReason.DEPOSIT_REVIEW`).
  - `OperatorActionType`, and a migration adding the review and report columns to `exchange_extra_deposit`.
  - The Workflow code is unchanged: the decision is applied by the operator's transaction and signalled as a change, as #39's orders are.
- **compliance-service:** the `-api` models, `ReviewDecision`, the controller and mapper, and a migration adding `deposit_reference` to `review_decision`.
- **website:** the regenerated API types and the Verifying copy for `DEPOSIT_REVIEW`.
- **Docs:** ADR-0011's #168 refinement line (reversed), CONTEXT.md (**Status**, **Cooldown deposit**), the exchange-service and compliance-service rows of `harness.md`'s Layout table, and the learnings or specs that state the old "held cooldown keeps the Status".
- `REFUND` sends funds out, so by step 8.3 the pull request waits for a human merge.
