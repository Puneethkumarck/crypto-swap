# Tasks: Awaiting Approval (#32)

Each task is test-first. Tests follow the Testing standard and `docs/agents/learnings.md` (one call under `// when`, whole objects compared, `@Nested` groups in the existing `{Class}Test`, fixtures in `testFixtures`, signals in `// given`, `shouldWriteNothing...` per new handler method).

## 1. Domain: Stages, metric and Approval

- [x] 1.1 `Exchange.Stage` gains `AWAITING_APPROVAL` (Awaiting Approval) and `UNAPPROVED_REFUND_TRIGGERED` (Refund Pending); the state machine gains D4's transitions; extend the Stage-to-Status test and the transition test (`ExchangeStateMachineTest` or its equivalent), and the api's `ExchangeStage` mirror and its mapper test
- [x] 1.2 `RefundReason` gains `ESTIMATE_DECLINED` and `APPROVAL_TIMED_OUT` with `refundStage()`; `refundSteps`, `recordRefund`, `awaitsRefund`, `settleRefund`, `failRefund` and the handler's `refundWait`, `refundTimedOut`, `applyRefund` use it; tests for the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, a failed and a timed-out unapproved refund (Status change to Failed), and `REFUND_ADDRESS_MISSING` to `UNAPPROVED_REFUND_TRIGGERED` publishing nothing
- [x] 1.3 `ApprovalThreshold` and `ApprovalTimeout` value objects with their own test classes (bounds: 0, 1, negative, zero duration)
- [x] 1.4 `Approval` value object (fresh receive, deadline, answer, key, answeredAt) and `ApprovalAnswer` enum (`APPROVED`, `DECLINED`, `TIMED_OUT`), with tests
- [x] 1.5 `Exchange.hasDrifted(freshReceive, threshold)` with D2's metric: within, exactly at, beyond, better, amount received differing (0.9 BTC example), in `ExchangeTest` (or a `@Nested` group of the existing domain test)
- [x] 1.6 `Exchange.awaitApproval(freshReceive, deadline, clock)`, `awaitsApproval(clock)`, `approvalAnsweredWith(answer, key)`, `answerApproval(answer, key, clock)` (event `ApprovalAnswered`), `closeApproval(clock)` (records `TIMED_OUT` when no answer); domain tests with the whole `ExchangeChangeResult` list compared (`withStages` helper); sweep and refund steps accept `AWAITING_APPROVAL` as their from-Stage; lifecycle fixtures (`ApprovalFixtures`: a drifted Exchange, an approved one, a declined one with and without Refund Address) built through `createNew` and the transitions

## 2. Domain services and the check

- [x] 2.1 `Estimator.quote(pair, received)`: limits and, within them, the Estimate from one terms read; `EstimatorTest` proves one `terms` call
- [x] 2.2 `AmountReceivedChecker` answers `DRIFTED` (new `AmountCheck` value) and calls the handler's `awaitApproval`; re-runs answer from the record (`SWEEP_TRIGGERED`, `AWAITING_APPROVAL`, an `AMOUNT_OUTSIDE_LIMITS` reason) without a read; tests for each, and for a late deposit's Exchange checked against the creation Estimate
- [x] 2.3 `ExchangeCommandHandler.awaitApproval`, `answerApproval`, `closeApproval` in a `@Nested` `ApprovalTests` group of `ExchangeCommandHandlerTest`, each with a `shouldWriteNothing...` test for a re-run
- [ ] 2.4 `ApprovalService.answer` (secret first, then key, then wanted, including a deadline already passed per the clock) with `ApprovalNotWantedException`; `ApprovalServiceTest` covers wrong secret on a non-waiting Exchange (403 path), same key same answer, same key other answer, not wanted, past deadline

## 3. Configuration

- [x] 3.1 `ExchangeProperties.approvalThreshold` and `approvalTimeout` with bounds and beans; `application.yml` 0.02 and 24 h; every test profile and every test that builds `ExchangeProperties` updated; a properties test for the defaults and each refused value (learnings: build the empty map case, `withInitializer` for an empty env value)

## 4. Persistence

- [ ] 4.1 `V12__32_add_exchange_approval.sql` (nullable JSON column `approval`); `ExchangeEntity` `ApprovalJson` with amounts as decimal strings and instants to micros; mapper; repository integration test round-trips an Exchange in `AWAITING_APPROVAL` with and without an answer

## 5. Workflow

- [ ] 5.1 `ApprovalActivities` (`closeApproval`) and the check Activity's answer carrying the deadline; Activity implementation tests
- [ ] 5.2 `ExchangeWorkflow.approvalAnswered()` signal and D6's wait in `ExchangeWorkflowImpl`; `ExchangeWorkflowImplTest` on the time-skipping environment: approved (sweep follows), declined (refund `ESTIMATE_DECLINED`), no answer for 24 h (refund `APPROVAL_TIMED_OUT`), an hour before the deadline (nothing requested), an answer on file when the timer fires with no signal (follows it), a signal after `closeApproval` (ignored), approved then funding address unreadable (`SWEEP_FAILED`), declined with no Refund Address (waits, then refunds on the address signal); the Workflow's header comment updated
- [ ] 5.3 `ApprovalAnswered` to `ApprovalSignalEntry` in `OutboxEventPublisher`; `ExchangeOutboxHandler` signals `approvalAnswered`, drops it with an ERROR on a closed Workflow; tests as for `RefundAddressSignalEntry`

## 6. Guest API

- [ ] 6.1 `exchange-service-api`: `ApprovalRequest` (hidden `toString`), `ApprovalAnswerRequest` enum or field, `ApprovalResponse`, `GuestExchangeResponse.approval`, `FailedReason` values, `GuestRoutes.APPROVAL`; fixtures in `GuestExchangeFixtures` and an `ApprovalRequestFixtures`; `ApprovalRequestTest`
- [ ] 6.2 `GuestExchangeController` route with `ErrorCodes.APPROVAL_NOT_WANTED` (`CSW-EXC-0032`, 409) in `GlobalExceptionHandler`; controller integration tests for every scenario of "The Guest answers with the action secret" and "An answer is refused without the Exchange's action secret"; guest mapper for `approval` and the reasons, with tests for each read scenario
- [ ] 6.3 `exchange-service-client.answerApproval` with its test; the route admission test pins the route; regenerate `exchange-service/openapi/guest-api.json` through `OpenApiDriftIntegrationTest`

## 7. Business tests

- [ ] 7.1 Business tests through `exchange-service-client`: drift then approve (sweep transfer request published, Exchanging), drift then decline with a Refund Address (refund request with `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, Refund Pending), wrong secret (403, still Awaiting Approval, nothing published); shared steps in the existing `{Flow}BusinessTestHelper`

## 8. Website

- [ ] 8.1 Regenerate the guest API client; `status-label` for the two reasons if it names them
- [ ] 8.2 `ExchangeStatus` Awaiting Approval section: both Estimates, the deadline, buttons only with the secret, the read-only note, the answer shown once given; tests for each scenario including "no percentage and no number of hours" in its text
- [ ] 8.3 The answer action: `APPROVE`/`DECLINE` with the secret and one `Idempotency-Key` per answer, kept on retry; disabled while in flight; 403, 409 (`CSW-EXC-0032`: read again), 503 and no answer; `isNews` keeps a late older read from replacing the answer (test with a read released after the action)
- [ ] 8.4 Reason texts for `ESTIMATE_DECLINED` and `APPROVAL_TIMED_OUT` in Failed and Refund Pending, with tests

## 9. Docs and checks

- [ ] 9.1 `docs/agents/harness.md` Layout row for exchange-service (and the website row) describes the drift check, Awaiting Approval, the route and the refund Stage; the comments on `Exchange.Stage`, the state machine and `ExchangeWorkflowImpl` that say a refund is Failed until confirmed are updated; `grep` for "the check ... writes nothing" and fix it
- [ ] 9.2 Grep each new `testFixtures` method for a caller; grep the test classes for each case a task or scenario names
- [ ] 9.3 `make check-changed` passes
