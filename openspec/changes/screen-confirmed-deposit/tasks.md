# Tasks

Each task is done test-first: the named test is written and seen to fail, then the code makes it pass.

## 1. Domain: Stages, transitions and events

- [x] 1.1 Add `DEPOSIT_SCREENING_TRIGGERED`, `DEPOSIT_SCREENING_COMPLETED`, `DEPOSIT_SCREENING_FAILED` (Confirming) and `DEPOSIT_HELD` (Verifying) to `Exchange.Stage`, with the transitions of design.md in the state machine table; extend the Stage-to-Status and transition tests in `ExchangeTest`, and `fitOf`/`depositProgress` for the new Stages (a notification after confirmation changes nothing), and verify `ExchangeTest` passes
- [x] 1.2 Give `DEPOSIT_CONFIRMING → DEPOSIT_CONFIRMED` the action `DepositConfirmed` (reference `{exchangeId}:DEPOSIT_CONFIRMED`, the amount received) and verify with `ExchangeTest` and `ExchangeCommandHandlerTest` that confirming publishes it once and a redelivered deposit publishes nothing
- [x] 1.3 Add `Exchange.requestScreening` (`DEPOSIT_CONFIRMED → DEPOSIT_SCREENING_TRIGGERED` with `DepositScreeningRequested`: reference, Asset, Deposit Address, transaction hash, amount), `screeningSteps(decision)` (to `_COMPLETED`, and to `DEPOSIT_HELD` with a Status change on hold or refuse, from `_TRIGGERED` or `_FAILED`), `failScreening` (`_TRIGGERED → _FAILED`), `isDelayed()` and `verifyingReason()`; verify with `ExchangeTest`
- [x] 1.4 Add `ExchangeCommandHandler.requestScreening` (returns the reference and the configured timeout), `applyScreening` and `screeningTimedOut`, each changing nothing when the Exchange is past its step, each Stage change logged with from and to, the timeout logged at ERROR; verify with `ExchangeCommandHandlerTest`, including run-twice cases and a result applied after the timeout
- [x] 1.5 Add the domain event `DepositScreened`, `ExchangeWorkflowSignals.depositScreened` and `DepositScreenedHandler`; verify with `DepositScreenedHandlerTest`
- [x] 1.6 Add `screening-timeout` to `ExchangeProperties` (`EXCHANGE_SCREENING_TIMEOUT`, `PT30M`), refused when not positive, and wire it to the handler; verify with a properties test that the default applies and zero stops the start

## 2. Outbound: Posting and screening requests through the outbox

- [x] 2.1 Add `ledger-service-api` to exchange-service's build and the routes for `DepositScreeningRequest` and `PostingRequestedEvent` to `application.yml`, with compliance-service's and ledger-service's topic variables and defaults; verify `EventRoutingTest` and the build pass
- [x] 2.2 Map `DepositConfirmed` to `PostingRequestedEvent` (debit `CUSTODY`, credit `OWED_TO_GUESTS`, description `Deposit received`) and `DepositScreeningRequested` to `DepositScreeningRequest` in `ExchangeEventMapper`, and schedule both in `OutboxEventPublisher` keyed by the Exchange ID; verify with `ExchangeEventMapperTest`, `OutboxEventPublisherTest` and an `ExchangeOutboxHandlerIntegrationTest` case reading each record from its topic

## 3. Inbound: screening results to the Workflow

- [x] 3.1 Share the closed/not-started/unreachable logic in `TemporalExchangeWorkflowSignals` and add `depositScreened`; verify with `TemporalExchangeWorkflowSignalsIntegrationTest` cases for a running, a closed and a not-started Workflow
- [x] 3.2 Add the `depositScreeningResult` binding, `DepositScreeningResultConsumer` and its mapper, and add its dead-letter topic to the dead-letter binding; verify with `DepositScreeningResultMapperTest` and `DepositScreeningResultConsumerIntegrationTest` (signalled, unreadable and decision-less records dead-lettered at once and counted, retried while the Workflow is not started)

## 4. Workflow and Activities

- [x] 4.1 Add `ScreeningActivities` and its implementation over the command handler, registered on the worker; verify with `ScreeningActivitiesImplTest`
- [x] 4.2 Add the `depositScreened` signal and the screening wait to `ExchangeWorkflowImpl`: request, wait with the timeout, time out then keep waiting, apply the first result for the reference, complete; verify on the time-skipping environment in `ExchangeWorkflowImplTest`: proceed, hold, a result for another reference ignored, the same signal twice applied once, a result before the wait, a timeout then a late result, and no timeout when the result is in time

## 5. Guest API

- [x] 5.1 Add `delayed` and `verifyingReason` (`VerifyingReason` enum) to `ExchangeResponse` and map them in `GuestMapper`; verify with `GuestMapperTest` and a `GuestExchangeControllerIntegrationTest` read in Verifying and while delayed
- [x] 5.2 Regenerate `exchange-service/openapi/guest-api.json` and verify `OpenApiDriftIntegrationTest` passes

## 6. End to end

- [x] 6.1 Add `ExchangeDepositScreeningBusinessTest`: a confirmed deposit publishes the Posting request and the screening request with their references; proceed leaves Confirming with no Verifying record; hold answers Verifying with `DEPOSIT_SCREENING` and one Verifying record on the Status topic; the same hold result published twice gives one Verifying record; verify it passes

## 7. Website

- [x] 7.1 Regenerate the website's API client from the new OpenAPI document and verify `generated-client-drift.test.ts` passes
- [x] 7.2 Show the Verifying notice with its reason and the support email link carrying the Exchange ID, and the taking-longer notice when `delayed` is true, on the status page; verify with `ExchangeStatus.test.tsx` cases for each scenario of the exchange-status-page delta

## 8. Review fixes: the Posting as a triplet

- [x] 8.1 Move the Posting off `DEPOSIT_CONFIRMING → DEPOSIT_CONFIRMED` onto `DEPOSIT_CONFIRMED → DEPOSIT_POSTING_TRIGGERED` (`DepositPostingRequested`, reference `{exchangeId}:DEPOSIT_POSTING_TRIGGERED`), add `DEPOSIT_POSTING_COMPLETED` and `DEPOSIT_POSTING_FAILED` with `postingSteps`, `failPosting`, `awaitsPosting`, `isDelayed` in `DEPOSIT_POSTING_FAILED`, and `DEPOSIT_POSTING_COMPLETED → DEPOSIT_SCREENING_TRIGGERED`; verify with `ExchangeTest` (Stage-to-Status, transitions, actions, the Posting steps)
- [x] 8.2 Add `ExchangeCommandHandler.requestPosting`, `applyPosting` (a refusal logged at ERROR) and `postingTimedOut`, and `posting-timeout` (`EXCHANGE_POSTING_TIMEOUT`, `PT30M`, refused when not positive); verify with `ExchangeCommandHandlerTest`, `PostingTimeoutTest` and `ResultTimeoutPropertiesIntegrationTest`
- [x] 8.3 Add the `postingResult` binding, `PostingResultMapper`, `DepositPostedHandler`, `ExchangeWorkflowSignals.depositPosted` and the dead-letter topic; verify with `PostingResultMapperTest`, `DepositPostedHandlerTest`, `TemporalExchangeWorkflowSignalsTest` and `PostingResultConsumerIntegrationTest`
- [x] 8.4 Add `PostingActivities` and the Posting wait to `ExchangeWorkflowImpl` before screening; verify on the time-skipping environment in `ExchangeWorkflowImplTest` (recorded, refused, redelivered, another reference, timeout, late result) and in `TemporalExchangeWorkflowSignalsIntegrationTest`
- [x] 8.5 Take contract fixtures from the `-api` modules (`testFixtures` of `ledger-service-api`; `PostingFixtures.posted`/`refused`; `DepositScreeningFixtures.decisionOn`), give the references one fixture each (`postingReference`, `screeningReference`), and move the business tests' shared steps to `ExchangeBusinessTestHelper` and `TestContext`; extend `ExchangeDepositScreeningBusinessTest` with the recorded and refused Posting

## 9. Documentation and checks

- [x] 9.1 Update the exchange-service paragraph of `docs/agents/harness.md` (screening request and result, deposit Posting, screening timeout, `delayed`/`verifyingReason`) and remove the `TODO(#21)` comments; verify with `grep -rn 'TODO(#21)'` finding nothing
- [x] 9.2 Run `make check` and verify it exits 0
