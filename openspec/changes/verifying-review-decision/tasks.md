# Tasks

Each task is test-first: write the failing test, then the code. "Run" means the named test class alone.

## 1. Domain: the review Stages and the refund reason

- [x] 1.1 Add `DEPOSIT_RELEASED` and `DEPOSIT_REFUSED` to `Exchange.Stage`, both mapped to Status Verifying, beside `DEPOSIT_HELD` in the deposit-fit, deposit-progress and other exhaustive Stage switches. Add the transitions:
  - `DEPOSIT_HELD` → each new Stage (`noAction`);
  - `DEPOSIT_RELEASED` → every Stage `DEPOSIT_SCREENING_COMPLETED` reaches;
  - `DEPOSIT_REFUSED` → `REFUND_TRIGGERED`, `REFUND_FAILED`, `REFUND_UNAVAILABLE` and `REFUND_ADDRESS_MISSING`.

  `verifyingReason` answers `DEPOSIT_SCREENING` in all three Stages. Verify: `ExchangeTest` covers each new transition, a refused one (`DEPOSIT_REFUSED` → `SWEEP_TRIGGERED`), the Status of each Stage and the verifying reason; the Stage-to-Status mapping test passes.
- [x] 1.2 Add `RefundReason.REVIEW_REFUSED`, refunding from `REFUND_TRIGGERED`, and `ReviewOutcome` (`RELEASE`, `REFUND`). Add a `Review` value (outcome, key, decided-at) on the Exchange, with these methods:
  - `reviewDecidedWith(outcome, key)`: replay, or `IdempotencyException` on the other outcome;
  - `awaitsReview()`;
  - `decideReview(outcome, key, clock)`: Stage change plus a `ReviewDecided` event; throws `ReviewNotOpenException` outside `DEPOSIT_HELD`;
  - `reviewOutcome()`.

  Verify: `ExchangeTest` (replay, key reused, not held, each outcome's Stage and event, no Status change event).
- [x] 1.3 Widen `ExchangeCommandHandler.sweepUnrequested` to `DEPOSIT_RELEASED`, and `refundUnrequested` to `DEPOSIT_RELEASED` and `DEPOSIT_REFUSED`. Verify: `ExchangeCommandHandlerTest` enters each from each new Stage (`SWEEP_FAILED`, `REFUND_FAILED` with `REVIEW_REFUSED`). Also verify that `requestSweep`, `awaitApproval`, `requestRefund`, `stopWithoutRefundAddress` and the refund-unavailable stop each move a released or refused Exchange on, and write nothing when run again.
- [x] 1.4 Add `ExchangeCommandHandler.reviewOutcome(exchangeId)` (read only; throws when no decision is on record). Verify: `ExchangeCommandHandlerTest`.

## 2. Persistence

- [x] 2.1 Write the Flyway migration `V18__38_add_exchange_review.sql`:
  - `exchange.review JSON NULL`;
  - `exchange_operator_action.idempotency_key VARCHAR(36) NULL`;
  - a unique index on (action, subject_type, subject, idempotency_key).

  Map `review` through a `ReviewJson` record with its time as an ISO string. Verify: `ExchangeRepositoryAdapterIntegrationTest` round-trips a review, its time with odd microseconds included.
- [x] 2.2 `OperatorAction` takes an optional idempotency key. `OperatorActionRepository.save` treats a duplicate (action, subject, key) as already recorded and does not throw. Verify: `OperatorActionRepositoryAdapterIntegrationTest` (same key twice gives one row; same key on another subject gives two; no key twice gives two), plus `OperatorActionTest` and `OperatorActionEntityMapperTest`. The read answers no key: `OperatorActionControllerIntegrationTest`.

## 3. Review decision and KYC link services

- [x] 3.1 Add the domain port `ComplianceReviewRecorder`, with `recordReviewDecision(exchangeId, key, outcome, operator)` and `linkKycDocument(exchangeId, key, reference, operator)`, and its adapter in `infrastructure/client/compliance`. The adapter maps 422 `CSW-CMP-0008` to `IdempotencyException`, other failures as `ComplianceServiceFailures` does, and an answer for another Exchange to unusable. Verify: a new `ComplianceServiceReviewAdapterIntegrationTest` with WireMock (each outcome, the operator and key sent, no `Authorization`, the 422 mapping, 503, an answer for another Exchange).
- [x] 3.2 Add `ExchangeOperatorCommandHandler.decideReview(exchangeId, decision, operator)`. In one transaction it saves the Exchange, publishes `ReviewDecided` and records `RELEASE_FROM_REVIEW` or `REFUND_FROM_REVIEW` with the reason and key; a replay writes nothing. Verify in `ExchangeOperatorCommandHandlerTest`: each outcome, run twice, and a record that cannot be written rolls the change back (ADR-0026).
- [x] 3.3 Add `ReviewDecisionService.decide`. It handles a replay without calling compliance-service, refuses with 409 when the Exchange is not held (before calling compliance-service), calls compliance-service and then the handler, and lets the handler's `ConcurrentChangeException` through. Verify: `ReviewDecisionServiceTest`, in which compliance-service is called before the handler, never on a refusal, and a compliance failure leaves the handler uncalled.
- [x] 3.4 Add `KycDocumentService.link`. It throws 404 for an unknown Exchange, calls compliance-service, then records `LINK_KYC_DOCUMENT` with the key, and records nothing when compliance-service fails. Verify: `KycDocumentServiceTest`.

## 4. Workflow

- [x] 4.1 Add the `reviewDecided()` signal:
  - `ExchangeWorkflow` and `ExchangeWorkflowImpl` (a flag);
  - an outbox entry `ReviewSignalEntry` scheduled by `OutboxEventPublisher` for `ReviewDecided`;
  - `TemporalExchangeWorkflowSignals.reviewDecided`.

  Verify: `OutboxEventPublisherTest`, `TemporalExchangeWorkflowSignalsTest` and `TemporalExchangeWorkflowSignalsIntegrationTest`.
- [x] 4.2 Add `ScreeningActivities.reviewOutcome`. Replace the `TODO(#38)`: wait on the flag with no timeout, then go on to the amount check on `RELEASE`, or refund with `REVIEW_REFUSED` and cool down on `REFUND`. Verify in `ExchangeWorkflowImplTest`, with a nested group `WhenHeld`:
  - released then swept;
  - released outside the limits then refunded;
  - refunded to the address on file;
  - refunded with no address (waits for it);
  - nothing to refund;
  - no decision for days (still running, no Activity past the hold);
  - signal before the hold;
  - signal twice (one `reviewOutcome`).

  Stub every wait each path reaches (#32).
- [x] 4.3 Add `ScreeningActivitiesImpl.reviewOutcome`, delegating to the handler. Verify: `ScreeningActivitiesImplTest`.

## 5. Ops routes and API

- [x] 5.1 In `exchange-service-api`, add:
  - `ReviewDecisionRequest(outcome, reason)` and the API `ReviewOutcome`;
  - `KycDocumentLinkRequest(documentReference, reason)` and `KycDocumentLinkResponse`;
  - `OpsRoutes.EXCHANGE_REVIEW_DECISION` and `EXCHANGE_KYC_DOCUMENTS`;
  - `FailedReason.REVIEW_REFUSED`.

  Add `ErrorCodes.REVIEW_NOT_OPEN` (`CSW-EXC-0036`), with `GlobalExceptionHandler` answering 409 for `ReviewNotOpenException`.
- [x] 5.2 Add both routes to `OpsExchangeController`, with mapper methods tested in `OpsExchangeMapperTest`. Verify in a new `ReviewDecisionControllerIntegrationTest`, with compliance-service on WireMock:
  - release and refund answer 200 with the Stage;
  - replay;
  - same key, other outcome: 422;
  - not held: 409, compliance-service not called;
  - unknown Exchange: 404;
  - compliance 503: 503, Exchange unchanged;
  - compliance 422: 422;
  - invalid body or key: 400;
  - no key: 401;
  - the operator actions are read back.

  Verify the KYC route in a new `KycDocumentControllerIntegrationTest`: linked; replayed with one action; compliance 422; 400 cases; 404.
- [x] 5.3 Pin both routes in `RouteAdmissionIntegrationTest`'s admitted ops list. Regenerate `exchange-service/openapi/guest-api.json` for `REVIEW_REFUSED`, so `OpenApiDriftIntegrationTest` passes.
- [x] 5.4 Map `REVIEW_REFUSED` in `GuestMapper`. Add `NoticeComposer.why(REVIEW_REFUSED)`, naming no vendor or result. Verify: `NoticeComposerTest` (Refund-Address-needed email for a review refund), and a `GuestMapper` test of the guest read in `DEPOSIT_RELEASED` and of `failedReason` `REVIEW_REFUSED`.

## 6. Website

- [x] 6.1 Regenerate the client from the committed OpenAPI document (`npm run generate:api`). Add the `REVIEW_REFUSED` text in `ExchangeStatus.tsx`. Verify in `ExchangeStatus.test.tsx`: Failed with `REVIEW_REFUSED` refunding; Refund Pending with `REVIEW_REFUSED` and the form; Verifying still shows the support email with the Exchange ID. Also run `generated-client-drift.test.ts`.

## 7. Business tests and docs

- [x] 7.1 In a new `ExchangeReviewBusinessTest`, cover: held, released, swept (Exchanging); and held with a Refund Address, refunded (Failed, `REVIEW_REFUSED`, refund request published). Stub compliance-service's review route and assert it was called with the operator. Run with `--tests` for that class alone.
- [x] 7.2 Update `docs/agents/harness.md`'s exchange-service Layout row: the hold now waits for the review, the two ops routes, and the new Stages. Run `make fast` once at the end of the step.
