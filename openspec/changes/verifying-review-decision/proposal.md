# Proposal

## Why

An Exchange whose deposit screening holds it (Stage `DEPOSIT_HELD`, Status Verifying) stops for good today: its Workflow ends at `TODO(#38)` and nothing can move the deposit on or back. A compliance operator needs to close the review from the Ops Console, releasing the Exchange to continue or sending its deposit back, and to put the KYC documents a Guest emails to support on record (#38, parent #3).

## What Changes

- **Review decision route.** A new Ops Console route takes an operator's decision on a held Exchange, release or refund, with a reason and an `Idempotency-Key`. It first records the decision in compliance-service, under the operator's name, through `compliance-service-client` (#37). Only then does it move the Exchange out of `DEPOSIT_HELD`: to `DEPOSIT_RELEASED` or `DEPOSIT_REFUSED`, both still Verifying. In that one transaction it also records the operator action (ADR-0026) and schedules the signal to the Exchange Workflow through the outbox. A repeat with the same key changes nothing.
- **Workflow.** The Exchange Workflow waits at the hold for that signal, with no timeout: the Exchange waits for an operator.
  - On a release it goes on as after a clear screening: the amount check, then the sweep, Awaiting Approval, or the refund of an amount outside the limits.
  - On a refund it refunds the deposit with the new reason `REVIEW_REFUSED`: to the Refund Address on file (Status Failed while it is sent), or into Refund Pending when there is none, as every refund does.
- **KYC link route.** A new Ops Console route links a KYC document reference to an Exchange. It is a call to compliance-service alone, plus the operator action; it changes nothing on the Exchange.
- **Audit trail.** Three new operator actions, `RELEASE_FROM_REVIEW`, `REFUND_FROM_REVIEW` and `LINK_KYC_DOCUMENT`, recorded against the Exchange. An operator action may carry the request's idempotency key, so a replayed KYC link is recorded once.
- **Guest-facing reason.** The guest read's `failedReason` gains `REVIEW_REFUSED`. The status page and the Refund-Address-needed email say the deposit is returned after a review.
- **Status page in Verifying.** It already says how to send documents to support by email, quoting the Exchange ID (`exchange-status-page`); this change only proves it stays so.

## Capabilities

### New Capabilities

- `exchange-review`: an operator's review of an Exchange held in Verifying in exchange-service. It covers the release-or-refund decision and its route, the Workflow's wait for it and what follows each outcome, and the KYC document link route.

### Modified Capabilities

- `exchange-deposit-screening`: a hold no longer ends the Exchange's Workflow; it waits for the operator's review.
- `operator-audit-trail`: the review and KYC actions are read under their Exchange, and a replayed action keyed by its request is recorded once.
- `exchange-status-page`: a refund after a review says why.

## Impact

- **exchange-service, domain:**
  - Two new Stages, `DEPOSIT_RELEASED` and `DEPOSIT_REFUSED`, mapped to Verifying, with their transitions.
  - The review decision on the Exchange record.
  - The new refund reason.
  - The sweep and refund guards widened to the new Stages.
  - A new signal and outbox entry.
  - The Workflow's wait at the hold.
- **exchange-service, persistence:** a migration adding the review column to `exchange`, and an idempotency key with a unique index to `exchange_operator_action`.
- **exchange-service, API:**
  - Two ops routes, with their request and response models in `exchange-service-api`.
  - A new error code for a decision on an Exchange that is not held.
  - `FailedReason.REVIEW_REFUSED`, which changes the committed OpenAPI document and the website's generated client.
- **compliance-service:** none. Its review and KYC routes and client exist (#37).
- **website:** the text for `REVIEW_REFUSED` on the status page, and the regenerated client.
- **Docs:** `harness.md`'s exchange-service row.
- **Funds:** this change sends a deposit back (a refund) on an operator's decision. Per `/issue-to-pr` step 8.3, the pull request waits for a human.
