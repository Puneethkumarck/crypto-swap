# Tasks

Each task is test-first: write the failing test, then the code. "Run" means the named test class alone.

## 1. Domain: Stages, references and the stop's cause

- [x] 1.1 Add the return Stages:
  - `VENUE_RETURN_ADDRESS_MISSING`, mapped to Refund Pending;
  - `VENUE_RETURN_TRIGGERED` and `VENUE_RETURN_FAILED`, mapped to Failed;
  - `VENUE_RETURN_COMPLETED` and `VENUE_RETURN_POSTING_TRIGGERED`/`_COMPLETED`/`_FAILED`, mapped to Refunded.

  Add them to every exhaustive Stage switch (deposit fit, deposit progress), and to the API's `ExchangeStage`. Add the retry transitions of design D4 and the return transitions of D5. `isDelayed()` gains `VENUE_RETURN_FAILED`. `isFinishedWithAddress` gains the two return Posting end Stages. Grep every `default ->` over `Stage` and decide each. Verify: `ExchangeTest` covers each new transition and one refused (`VENUE_CREDIT_FAILED` → `VENUE_RETURN_TRIGGERED`); the Stage-to-Status and transition tests pass.
- [x] 1.2 Add `refusedPostings` (a list of references). The sweep Posting and the Venue Order Posting read their current reference from it (D2), and `sweepPostingSteps` and `venueOrderPostingSteps` record a `REFUSED` for the current reference in `_TRIGGERED` and in `_FAILED`. Verify in `ExchangeTest`:
  - attempt-2 and attempt-3 references;
  - a late refusal in `SWEEP_POSTING_FAILED` recorded with no Stage change;
  - a refusal for an older reference ignored;
  - the event's reference is the current one.
- [x] 1.3 Add `attempt` to `PayoutTransfer` (default 1), and add `VenueReturnTransfer` (D5). Verify: `PayoutTransferTest` and a new `VenueReturnTransferTest` (requested, settled completed and failed, guards).
- [x] 1.4 Add `RefundReason.EXCHANGE_FAILED` and the API's `FailedReason.EXCHANGE_FAILED`. Verify: `ExchangeTest` (its `refundStage()`), and `GuestMapperTest` maps it.

## 2. Domain: recovery orders, retry and return

- [x] 2.1 Add `RecoveryOrder`, `RecoveryAction` (`RETRY`, `RETURN`) and the `recoveryOrders` list. Add these methods:
  - `recoveryOrderedWith(order)`: replay, or `IdempotencyException` (422 `CSW-EXC-0018`) for another action or reason;
  - `retryOffered()` and `returnOffered()` (D6);
  - `orderRecovery(order, clock)`: appends the order and emits `RecoveryOrdered`, or throws the new `RecoveryNotOfferedException`;
  - `openRecoveryOrder()`.

  Verify in `ExchangeTest`: each of the six retry Stages offered; the stops before the sweep refused; a second order while one is open refused; a lapsed order is not open; return offered only when every order failed after a recorded sweep Posting; refused from `VENUE_CREDIT_FAILED`, `SWEEP_POSTING_FAILED`, a timed-out order, a part-sold order and the cap; offered in `VENUE_RETURN_ADDRESS_MISSING` only with a held address. Add `RecoveryOrderTest` too.
- [x] 2.2 Add `Exchange.retrySteps(clock, venueOrderCap, margin)`, which builds the steps for the open RETRY order by its Stage (D4):
  - the credit and Postings under their current reference;
  - a timed-out order requested again;
  - a failed order as the next number for the same amount;
  - the cap as the next order for the remainder;
  - the payout republished, or its copy replaced under `:{attempt+1}` after a failure, or worked out again when none was recorded;
  - the return republished or numbered.

  The last step marks the order carried out. Verify: `ExchangeRecoveryTest` (new, after `ExchangeRefundTest`), with one test per case comparing the whole `ExchangeChangeResult` list.
- [x] 2.3 Add the return to the Exchange:
  - `returnSteps(clock)`: to `VENUE_RETURN_TRIGGERED` with `VenueReturnRequested` for the swept amount rounded down to `min(decimals, 8)`, or to `VENUE_RETURN_ADDRESS_MISSING`, each with reason `EXCHANGE_FAILED` and the order carried out; a held address is released first;
  - `returnResultSteps`;
  - `failReturn`;
  - `requestReturnPosting`, with `VenueReturnPostingRequested`;
  - `returnPostingSteps` and `failReturnPosting`;
  - `awaitsReturn`.

  Verify: `ExchangeRecoveryTest` (BTC, ETH with 12 decimals, no address, held address released, completed, failed, late failure after a timeout, Posting posted, refused and late).
- [x] 2.4 Add the held Guest address (D7):
  - `heldRefundAddress`;
  - `awaitsRefundAddress()` in `VENUE_RETURN_ADDRESS_MISSING` while nothing is held;
  - `giveRefundAddress` holding it with no event there;
  - `refundAddressGivenWith` comparing the held address;
  - `refundAddressSettable()` there;
  - `setRefundAddress` clearing the held address and emitting `RefundAddressGiven`.

  Verify: `ExchangeTest`, including that a second Guest address is refused with `RefundAddressNotWantedException` and that the operator's address replaces a held one.
- [x] 2.5 `transfers()` adds the return as `TransferKind.VENUE_RETURN`, with the API's `OpsTransferKind.VENUE_RETURN`. Verify: `ExchangeTest` and `OpsExchangeMapperTest`.

## 3. Handlers and services

- [x] 3.1 Add `ExchangeOperatorCommandHandler.orderRecovery(exchangeId, order, operator)`. In one transaction it saves the order, publishes `RecoveryOrdered` and records `RETRY_STEP` or `RETURN_FROM_VENUE` with the key (domain and API `OperatorActionType`). A replay writes nothing. Verify in `ExchangeOperatorCommandHandlerTest`: each action, a replay, not offered, and a record that cannot be written rolls the change back.
- [x] 3.2 Add `ExchangeCommandHandler.carryOutRecovery(exchangeId)`, returning `Recovery` (`RETRIED` with its `ResultWait` and Venue Order number, `RETURN`, or `NONE`). Verify in `ExchangeCommandHandlerTest`, in a `@Nested RecoveryTests`: each retry case of 2.2 publishes its request, a RETURN order answers `RETURN` with no write, no open order answers `NONE`, and run twice writes nothing (`shouldWriteNothing…`).
- [x] 3.3 Add `requestReturn`, `applyReturn`, `returnTimedOut`, `requestReturnPosting`, `applyReturnPosting` and `returnPostingTimedOut` to `ExchangeCommandHandler`, each logging its stop at ERROR. Verify: `ExchangeCommandHandlerTest`, with one `shouldWriteNothing…` test per method for a second run (ADR-0011).
- [x] 3.4 Make `applySweepPosting` and `applyVenueOrderPosting` record a late refusal (1.2), and `requestSweepPosting`, `requestVenueOrderPosting` and `requestPayout` answer the current reference. Verify: `ExchangeCommandHandlerTest`.
- [x] 3.5 `ExchangeEventMapper` maps `VenueReturnRequested` to a `WithdrawCommand` and `VenueReturnPostingRequested` to the three legs (zero figures left out). Add both to `EventRouting`. Verify: `ExchangeEventMapperTest` and `ExchangeOutboxHandlerTest`.

## 4. Persistence

- [x] 4.1 Write migration `V20__40_add_exchange_recovery.sql`:
  - JSON columns `recovery_orders`, `refused_postings` and `venue_return`;
  - `held_refund_address VARCHAR(128) NULL`;
  - a stored generated `venue_return_hash` guarded by `JSON_TYPE … = 'STRING'`;
  - `exchange_search_view` and the hash search widened.

  Map the columns through `RecoveryOrderJson` and `VenueReturnJson` (times and amounts as strings), and `PayoutJson.attempt` (absent reads 1). Verify in `ExchangeRepositoryAdapterIntegrationTest`: a round trip of each, with odd microseconds; a payout row without `attempt`; the search by the return's hash, in another case; and a search for `null` against an unset hash.

## 5. Workflow

- [x] 5.1 Add the `recoveryOrdered()` signal: `ExchangeWorkflow`, a counter in `ExchangeWorkflowImpl`, `RecoverySignalEntry` from `OutboxEventPublisher`, and `TemporalExchangeWorkflowSignals.recoveryOrdered` (drop at ERROR when closed). Verify: `OutboxEventPublisherTest`, `TemporalExchangeWorkflowSignalsTest` and `TemporalExchangeWorkflowSignalsIntegrationTest`.
- [x] 5.2 Add `RecoveryActivities` (`carryOut`) and `ReturnActivities` (request, apply, timeout and Posting), with their `Impl` delegating to the handler, registered on the worker. Verify: `RecoveryActivitiesImplTest` and `ReturnActivitiesImplTest`.
- [x] 5.3 Make the five step waits and the return loops of design D3, the return path of D5, and the cooldown after the return Posting. Repoint the pre-sweep `TODO(#40)` comments to `TODO(#167)`. Verify in `ExchangeWorkflowImplTest`, with nested groups per step (`WhenTheVenueCreditStops`, `WhenTheSweepPostingStops`, `WhenAVenueOrderStops`, `WhenAVenueOrderPostingStops`, `WhenThePayoutStops`, `WhenReturningFromTheVenue`). Each group covers:
  - a stop by failure or refusal, then a retry to success;
  - a stop by timeout, then a late result with no order;
  - a stop by timeout, then a retry;
  - an order signal and the late result in one Workflow task (the result wins);
  - a `NONE` answer, after which it waits for the next signal.

  The order group also covers the cap retry. The payout group also covers nothing-to-pay-out. The return group covers a return with an address, no address then an operator's address, no address then a release, a failed return retried, and a refused return Posting followed by the cooldown. Stub every wait each path reaches (#32). Tests that awaited `getResult` past a stop now await the stop (#38).
- [x] 5.4 Record the histories again (ADR-0030):
  - delete `converted-then-stopped.json` and record it again;
  - add recorder scenarios `sweep-posting-refused-then-retried` and `returned-from-venue`;
  - run `recordWorkflowHistories`.

  Verify: `ExchangeWorkflowReplayTest` passes, and fails with a deliberate break at the retry step (#132's learning), which is reverted afterwards.

## 6. Ops Console and guest read

- [x] 6.1 Add `POST /ops/v1/exchanges/{exchangeId}/recovery` (`OpsRoutes.EXCHANGE_RECOVERY`), with `RecoveryOrderRequest` (`action`, `reason` as `ReviewDecisionRequest` has it) in `exchange-service-api` and its fixtures. Add `CSW-EXC-0037` in `ErrorCodes` and `GlobalExceptionHandler`, and `ExchangeServiceClient.orderRecovery` in `-client`. Verify:
  - `OpsExchangeControllerIntegrationTest`: 200, 400 (blank reason, no action, surrogate), 404, 409, 422 and replay;
  - `RouteAdmissionIntegrationTest`: the route needs an operator key;
  - `DefaultExchangeServiceClientIntegrationTest` for the client method.

  Done differently: `ExchangeServiceClient` holds only the guest routes, so no `orderRecovery` was added to it; the route is tested in its own `RecoveryOrderControllerIntegrationTest`, as the review decision is.
- [x] 6.2 Add `RefundState.ADDRESS_HELD`. `GuestMapper` reads the return's copy for `refund` and answers `ADDRESS_HELD`. Verify: `GuestMapperTest` and `GuestExchangeControllerIntegrationTest` (a Guest address held in `VENUE_RETURN_ADDRESS_MISSING`, then the same address again); `OpenApiDriftIntegrationTest` after copying the generated document over `exchange-service/openapi/guest-api.json`.

## 7. Business tests

- [x] 7.1 Add `RecoveryBusinessTest`, with helpers in `common/`:
  - a refused sweep Posting retried under `:2` to Finished;
  - a failed payout retried under `PAYOUT_TRIGGERED:2` to Finished;
  - a timed-out Venue Order retried under the same reference;
  - a failed order returned to the Refund Address, with the withdrawal and its three-leg Posting checked, read Refunded;
  - a return with no Refund Address held for a Guest's address, then released by an operator;
  - a retry refused with 409, and its operator actions read back.

  Run with `--tests` for this class alone.

  Done differently: the business tests run with the timeouts the service ships, so the timed-out Venue Order is covered by `ExchangeWorkflowImplTest` and `ExchangeRecoveryTest` instead; the sweep Posting retry is followed to the first Venue Order, and the payout retry to Finished.

## 8. Website

- [x] 8.1 Run `npm run generate:api`. The delayed notice in Exchanging and Sending says the funds are safe; `EXCHANGE_FAILED` gets its reason text; `ADDRESS_HELD` gets the being-checked text and no form. Verify: `ExchangeStatus.test.tsx` cases for each scenario of the `exchange-status-page` delta, and `./gradlew :website:unitTest`.

## 9. Docs

- [x] 9.1 Amend ADR-0024's retry sentence (design D9). Update `harness.md`'s exchange-service row: the recovery route, the return and its Posting, the stops that wait, and `refused_postings`. Grep the docs for the old sentence ("publishes the same request with the same reference") and for `TODO(#40)`. Verify: `grep -rn "TODO(#40)" exchange-service` prints nothing, and `make fast` passes.
