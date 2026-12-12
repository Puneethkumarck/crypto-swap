# Tasks

## 1. The address screening contract

- [x] 1.1 Add `AddressScreeningRequest` (Exchange ID, reference, Asset, address; trimmed, at most 128) and `AddressScreeningDecision` (Exchange ID, reference, decision) to `compliance-service-api`, with `AddressScreeningFixtures` in its test fixtures. Verify with `AddressScreeningRequestTest` covering valid and invalid requests (an `ArgumentsProvider` fixture).

## 2. compliance-service answers address screening requests on Kafka

- [ ] 2.1 Add `AddressScreeningRequestedEvent` and `AddressScreenedEvent` to the domain, and `AddressScreeningCommandHandler.recordAndPublish`, which saves the screening under the Recipient Address policy and publishes the event in one transaction. Verify with unit tests in `AddressScreeningCommandHandlerTest`.
- [ ] 2.2 Add `AddressScreeningRequestedEventHandler`. It screens once per reference (a record under the reference, settled or not, screens nothing and publishes nothing), and refuses a reference on record for another subject, Asset or address with `ReusedScreeningReferenceException`. Add `findFirstByReference` to the repository. Verify with `AddressScreeningRequestedEventHandlerTest`, including a run-twice test, and with a repository integration test.
- [ ] 2.3 Add the consumer `addressScreeningRequest` with its mapper, its `-dlt` dead-letter binding and its dead-letter counter. Route `AddressScreeningDecision` through the outbox to `compliance-address-screening-results`, keyed by the Exchange ID. Verify with `AddressScreeningRequestConsumerIntegrationTest` (screened and published, invalid request dead-lettered, reused reference dead-lettered, redelivery publishes once), `ComplianceOutboxHandlerTest` and the mapper's unit test.
- [ ] 2.4 Add a business test that plays a request on Kafka with Didit clear and flagged, and reads the decision on the result topic. Update compliance-service's row in `docs/agents/harness.md`. Verify the business test passes with `--tests`.

## 3. The Exchange aggregate screens before a refund

- [ ] 3.1 Add the Stages `REFUND_SCREENING_TRIGGERED`, `REFUND_SCREENING_COMPLETED` and `REFUND_SCREENING_FAILED` (Refund Pending) and their transitions as the exchange-workflow delta lists. Verify with the Stage-to-Status and transition tests.
- [ ] 3.2 Add the `RefundScreening` value object, the `AddressScreeningRequested` event, and the `Exchange` methods:
  - `refundScreeningSteps(reason)`, which numbers screenings from 1;
  - `refundScreeningDecisionSteps(reference, decision, fee)`, which on proceed goes through `COMPLETED` to the new refund, `REFUND_UNAVAILABLE` or the next attempt of a failed refund, and otherwise goes to `FAILED`;
  - `refundScreeningTimeout(reference)`.

  Widen the guards the design lists: `refundStillToRequest`, `refundAddressSettable` and the `RefundAddressGiven` emission, `RETRY_STAGES`, `isDelayed`, `retrySteps` for `REFUND_SCREENING_FAILED`, and the failed-refund retry that screens when a screening is on record.

  Verify with domain tests in `ExchangeTest` / `ExchangeRefundTest`: each transition, a late proceed for an earlier reference, an address change, the retry, and the operator's address per Stage.
- [ ] 3.3 Persist `refund_screening` as a JSON column with a Flyway migration and the entity mapper. Verify with a round trip in `ExchangeRepositoryAdapterIntegrationTest`.
- [ ] 3.4 Map `AddressScreeningRequested` to `AddressScreeningRequest` on `compliance-address-screening-requests` in the outbox publisher and the event mapper, and add the topic's configuration. Verify with `ExchangeEventMapperTest` and `OutboxEventPublisherTest`.

## 4. The command handler and Activities

- [ ] 4.1 Add `ExchangeCommandHandler.requestRefundScreening`, `applyRefundScreening` and `refundScreeningTimedOut`, and widen `refundWasDue`, `carryOutRecovery`, `recoveryCarriedOut` and `retried` for the screening Stages and the failed-refund retry. Verify in `ExchangeCommandHandlerTest` with a `RefundScreeningTests` nested group. Each new method gets a `shouldWriteNothing…` run-twice test, plus tests for `refundUnrequested` from the screening Stages.
- [ ] 4.2 Add `RefundScreeningActivities` (`namePrefix`) and its implementation, which reads the fee estimate outside the transaction for a proceed only. Add the `RefundScreeningStart` and `RefundScreeningEnd` results. Verify with `RefundScreeningActivitiesImplTest`.

## 5. The decision reaches the Workflow

- [ ] 5.1 Add the `addressScreened` signal (`AddressScreeningSignal`), `ExchangeWorkflowSignals.addressScreened`, `AddressScreenedHandler`, and the consumer `addressScreeningResult` with its mapper, its `-dlq` dead letters and its configuration. Verify with the handler's unit test, the mapper's unit test and `AddressScreeningResultConsumerIntegrationTest` (relayed; malformed dead-lettered).

## 6. The Workflow screens before every refund send

- [ ] 6.1 Branch `ExchangeWorkflowImpl.requestRefund` on `Workflow.getVersion("refund-screening", DEFAULT_VERSION, 1)` into `screenAndRequestRefund`, and pass a `RESTART` from `refundSent` up to `refund` and `sendRefund`. Verify with a `WhenScreeningARefund` group in `ExchangeWorkflowImplTest`, run on the time-skipping environment. It covers proceed and send, refusal then retry, refusal then a new address, timeout then a late proceed, a late proceed for an earlier reference ignored, the fee read failing to `refundUnrequested`, the holding claim, and the failed-refund retry screening again.
- [ ] 6.2 Update every existing Workflow test that reaches a refund (`ExchangeWorkflowImplTest`, `ExchangeWorkflowExpiryRaceTest` and the others found by grep) to play the screening. Verify each class passes.
- [ ] 6.3 Record two histories with `recordWorkflowHistories --tests` (refund screened and sent; refused, then the operator's address). Run `ExchangeWorkflowReplayTest`, and prove each new history covers the step by a deliberate break that the replay test catches.

## 7. Operator routes and end-to-end

- [ ] 7.1 Prove the Ops routes in the new Stages:
  - the refund address route answers 200 in `REFUND_SCREENING_FAILED` and 409 in `REFUND_SCREENING_TRIGGERED`;
  - the recovery route offers `RETRY` in `REFUND_SCREENING_FAILED`;
  - the guest read answers `REFUND_PENDING`, with `delayed` set in the stop.

  Verify with the controller integration tests.
- [ ] 7.2 Add `RefundScreeningBusinessTest`:
  - a refund screened and sent;
  - a refusal, then an operator's new address screened and sent.

  Update the existing business tests that reach a refund to play a proceed. Verify each changed class with `--tests`.
- [ ] 7.3 Add ADR-0024's refinement for the refund screening's numbered references, and update exchange-service's row in `docs/agents/harness.md` (Stages, topics, signal) and `CONTEXT.md` if a term changes. Grep the docs for "the one request whose retry asks under a new reference" and fix it. Verify by reading the diff.
- [ ] 7.4 Run `make fast` and verify it exits 0.

## Workflow follow-up

- One review round, learnings, archive, the `make check` gate and the pull request, which waits for a human (refund code), per `/issue-to-pr`.
