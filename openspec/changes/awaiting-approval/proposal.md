# Proposal: Awaiting Approval (#32)

## Why

Rates are floating (ADR-0003), so the Estimate a Guest saw at creation can be well off by the time their deposit is confirmed, screened and ready to sweep, and a late deposit to an Expired Exchange can be days old. A Guest must never be converted at a rate much worse than the one they saw: before the sweep, a fresh Estimate on the amount received is compared with the original, and one more than the configured threshold (2%) worse waits for the Guest's answer, with a refund when they decline or do not answer within the configured timeout (24 hours).

## What Changes

- The check before the sweep (#30) makes a fresh Estimate from the same terms read it already makes for the pair's limits (ADR-0024: "#32's drift check ... reuses the terms read"). Within the limits, it compares the fresh Estimate's receive amount with the original receive amount scaled to the amount received (the user's decision on #32: original receive x amount received / original send). More than the threshold worse moves the Exchange to a new Stage `AWAITING_APPROVAL` (Status Awaiting Approval) and stores the fresh Estimate and the answer's deadline on the Exchange; at the threshold or better the Exchange proceeds to the sweep as today.
- A late deposit to an Expired Exchange goes through the same check against the original Estimate.
- A new public route, `POST /v1/guest/exchanges/{exchangeId}/approval`, takes the Guest's answer, approve or decline, with the action secret (ADR-0009) and an `Idempotency-Key`, only while the Exchange waits for one. The answer is saved with an outbox entry that signals the Workflow, as the Refund Address is (#31). New error code `CSW-EXC-0032` (409) when no answer is wanted.
- The Workflow waits for the answer signal up to the deadline (a durable timer, tested on Temporal's time-skipping environment). Approve continues to the sweep. Decline, or no answer by the deadline, refunds the deposit with the reason `ESTIMATE_DECLINED` or `APPROVAL_TIMED_OUT`. An answer saved before the timer's Activity runs wins over the timeout.
- A refund after Awaiting Approval reads Refund Pending while in flight (parent spec #3), through a new Stage `UNAPPROVED_REFUND_TRIGGERED`. With no Refund Address on file it waits in `REFUND_ADDRESS_MISSING` (Refund Pending) as today and then goes to that Stage. Its confirmation, failure, timeout and Posting are as for any refund.
- The drift threshold (`application.exchange.approval-threshold`, 0.02) and the answer timeout (`application.exchange.approval-timeout`, 24 h) are configuration (#3, story 77).
- The guest read carries an `approval` object in Awaiting Approval: the new Estimate (the amount received and the new receive amount), the deadline, and the answer once given. The new `failedReason` values appear on a refund after Awaiting Approval.
- `exchange-service-client` gets the new route, and the OpenAPI document and the website's generated client are regenerated.
- The website's status page shows the original and the new Estimate side by side with approve and decline buttons, held to the action secret, with an `Idempotency-Key` per answer and no figure that is configuration in its copy. Refund Pending describes a refund after a decline or timeout.
- The Stage-to-Status and transition tests are extended.

## Capabilities

### New Capabilities
- `exchange-approval`: the drift check before the sweep, Awaiting Approval, the Guest's approve or decline answer and its route, the answer's timeout, and the refund that follows a decline or timeout.

### Modified Capabilities
- `exchange-workflow`: the Stage-to-Status map and the transition table gain `AWAITING_APPROVAL` and `UNAPPROVED_REFUND_TRIGGERED`.
- `exchange-refund`: the check before the sweep now also checks drift and can move the Exchange to Awaiting Approval, and the refund after a Refund Address is given goes to `UNAPPROVED_REFUND_TRIGGERED` for a refund after Awaiting Approval.
- `exchange-creation`: the guest read carries `approval` and the new `failedReason` values; the public routes include the approval route.
- `exchange-status-page`: Awaiting Approval shows both Estimates with approve and decline, and Refund Pending describes a refund after a decline or timeout.

## Impact

- exchange-service: the `Exchange` aggregate (two Stages, an `Approval` value object stored as a JSON column, Flyway `V12`), `AmountReceivedChecker` and `Estimator`, `ExchangeCommandHandler`, a new `ApprovalService`, `ExchangeWorkflowImpl` and its Activities, the outbox relay's signal, `GuestExchangeController`, `ErrorCodes`, `ExchangeProperties`, the guest mapper, the OpenAPI document; `exchange-service-api` (request and response models, `ExchangeStage`) and `exchange-service-client`.
- website: `ExchangeStatus`, the generated guest API client, `status-label`.
- No other service changes: the refund's transfer request and Posting carry no reason, so custody-service and ledger-service see a refund as today. No change under `ledger-service/` or `custody-service/`.
- The pull request will wait for a human (`/issue-to-pr` step 8.3): a decline or timeout sends a refund.
- Out of scope: Delegates' Minimum Receive (ADR-0006, not built in v1), the approval-needed email and emailed action tokens (#41), operator actions on Awaiting Approval.
