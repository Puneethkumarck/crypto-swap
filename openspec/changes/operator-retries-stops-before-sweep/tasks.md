# Tasks

Each task is test-first: write the failing test, then the code. "Run" means the named test class alone, or, for integration and business tests, one call with a `--tests` per class written.

## 1. Domain: references, attempts and transitions

- [x] 1.1 Add `attempt` to `SweepTransfer`, `HoldingMove` and `RefundTransfer` (1 when requested first), and a nullable `attempt` to `SweepJson`, `HoldingMoveJson` and `RefundJson`, read as 1 when absent (D3). Verify:
  - `SweepTransferTest`, `HoldingMoveTest` and `RefundTransferTest`;
  - `ExchangeEntityMapperTest`, with a row that has no `attempt`;
  - `ExchangeRepositoryAdapterIntegrationTest` round-trips an attempt of 2.
- [x] 1.2 The deposit Posting and the refund Posting read their current reference through `attemptReference`. `postingSteps` and `refundPostingSteps` record a `REFUSED` for the current reference in `_TRIGGERED` (with the move to `_FAILED`) and in `_FAILED` (no Stage change). The handlers' request methods answer the current reference. Verify in `ExchangeTest`: the `:2` reference, a late refusal in `_FAILED` recorded, and a refusal for an older reference ignored.
- [x] 1.3 Add the state machine transitions of D4. Add `movedToHolding()` and use it in `refundStage()`, `refundableAmount()` and `recordRefund`'s from-holding flag (D6). Verify in `ExchangeTest`:
  - each new transition;
  - a refund recorded after a failed move is a `REFUND` from the Deposit Address for the amount received;
  - after a completed move it is still `HOLDING_REFUND_TRIGGERED`.

## 2. Domain: orders and retry steps

- [ ] 2.1 Make these domain changes:
  - `RETRY_STAGES` gains the six Stages;
  - add `RecoveryAction.REFUND` and `RecoveryKind.REFUND` and `RESTART`, with `Recovery.refunding()` and `Recovery.restarted()`;
  - add `refundOffered()`, checked in `orderRecovery`, and `awaitsRefundOrder()`.

  Verify in `ExchangeTest`:
  - a retry is offered in each new Stage;
  - `REFUND` is offered in `SWEEP_FAILED` with the sweep failed or absent, and refused with the sweep `REQUESTED` and in `DEPOSIT_POSTING_FAILED`;
  - `RETURN` is refused in `SWEEP_FAILED`.

  Verify in `RecoveryTest`: the new factories.
- [ ] 2.2 Extend `Exchange.retrySteps` with each row of D4's table. Verify in `ExchangeRecoveryTest`, with one test per row comparing the whole `ExchangeChangeResult` list (`withStages`), including the numbered copies' references and amounts.
- [ ] 2.3 While a `REFUND` order is open, `refundSteps`, `stopWithoutRefundAddress`, `stopRefundUnavailable` and `failRefundRequest` append `carryOutRecovery`, with reason `EXCHANGE_FAILED` from `SWEEP_FAILED`. `isRefundDecided()` is false for `SWEEP_FAILED` with an open `REFUND`, for `REFUND_FAILED` with no refund, and for `HOLDING_MOVE_FAILED` with an address on file and the move not `REQUESTED`. Verify in `ExchangeRecoveryTest`: the refund from `SWEEP_FAILED` with and without an address, and the order carried out.
- [ ] 2.4 Make the held and set address changes in `HOLDING_MOVE_FAILED` (D6):
  - `holdsALateRefundAddress()` gains the Stage;
  - `RELEASE` emits `RefundAddressGiven` there;
  - `refundAddressSettable()` drops `failedMoveWaitsForOperator()`;
  - `setRefundAddress` tells the Workflow there.

  Verify in `ExchangeTest`:
  - release, refuse, set with none on file, and set refused with one on file;
  - the event emitted, per Stage, for both writes (#34's learning);
  - a Guest's address still refused there.

## 3. Handlers and Activities

- [ ] 3.1 Make these changes to `ExchangeCommandHandler.carryOutRecovery`:
  - it answers `REFUND` with no write while a `REFUND` order is open, and `RESTART` for D4's "none" rows (moving the move back to `REFUND_ADDRESS_MISSING`);
  - `retried(...)` answers each new stop's `ResultWait`;
  - `recoveryCarriedOut` answers `REFUND` and `RESTART` from the last carried-out order.

  Verify in `ExchangeCommandHandlerTest.RecoveryTests`: each new case, and a `shouldWriteNothing…` test for a second run.
- [ ] 3.2 Widen the guards (D4):
  - `sweepWasDue`, with `SWEEP_FAILED` and no sweep kept there at ERROR on a second failure;
  - `refundWasDue`;
  - `SweepRequester`;
  - `requestRefund` and `stopWithoutRefundAddress`, which re-check in the transaction that no sweep or move is `REQUESTED` or `COMPLETED` before a refund from the Deposit Address (`ConcurrentChangeException`).

  Verify in `ExchangeCommandHandlerTest`, entering each `*Unrequested` method from the new Stages (#32's learning), and in `SweepRequesterTest` and `RefundRequesterTest`.
- [ ] 3.3 `ExchangeOperatorCommandHandler` records `REFUND_FROM_CUSTODY` for a `REFUND` order. `OperatorActionType.REFUND_FROM_CUSTODY` is added in the domain and in `exchange-service-api`, and the API's recovery action gains `REFUND`, mapped in `OpsExchangeMapper`. `decideHeldRefundAddress` and `setRefundAddress` work in `HOLDING_MOVE_FAILED`. Verify:
  - `ExchangeOperatorCommandHandlerTest`;
  - `RecoveryOrderControllerIntegrationTest`, for `REFUND` answering 200 in `SWEEP_FAILED` and 409 in `DEPOSIT_POSTING_FAILED`;
  - the held-address controller integration test, for a release in `HOLDING_MOVE_FAILED`.
- [ ] 3.4 Add `RecoveryActivities.stopOf(exchangeId)`, which answers the current Stage when it is in `RETRY_STAGES` and `null` otherwise. Verify: `RecoveryActivitiesImplTest`.

## 4. Workflow

- [ ] 4.1 Run `post` and `screen` through `untilApplied` on their stops (D5). Verify in `ExchangeWorkflowImplTest` groups `WhenTheDepositPostingStops` and `WhenTheScreeningStops`:
  - a refusal retried under `:2` to success;
  - a timeout then a late result;
  - a timeout then a retry;
  - an order and a late result in one Workflow task;
  - `NONE`, after which it waits for the next signal.
- [ ] 4.2 Run the amount check and the sweep as one loop with `RESTART` and `REFUND` (D5). Verify in group `WhenTheSweepStops`:
  - a failed sweep retried;
  - a timed-out sweep retried;
  - a failed check restarted to a sweep;
  - an unrequested sweep restarted;
  - a `REFUND` to the refund and the cooldown;
  - a late result beside an order.
- [ ] 4.3 Make the `refund` and `refundSent` loops on `REFUND_FAILED`, and run the refund Posting's recovery as an `Async.procedure` awaited before `run` returns (D5). Verify in group `WhenTheRefundStops`:
  - a failed refund retried;
  - an unrequested refund restarted;
  - a timed-out refund retried;
  - a refused refund Posting where the cooldown starts and the Workflow stays open, then a retry posts it and the Workflow completes.
- [ ] 4.4 Make the move loop on `HOLDING_MOVE_FAILED` (D5). Verify in group `WhenTheMoveStops`:
  - a failed move retried to the holding Posting;
  - an unrequested move restarted;
  - an address after a failed move refunded from the Deposit Address;
  - an address while the move timed out, followed by a late completed move, refunded from the holding wallet;
  - a refused address, then a retry.
- [ ] 4.5 Make the Workflow tests that called `getResult` past one of these stops await the stop instead (#38's learning), in `ExchangeWorkflowImplTest` and `ExchangeWorkflowExpiryRaceTest`. Remove every `TODO(#167)`. Verify: `grep -rn "TODO(#167)" exchange-service` prints nothing, and both classes pass.
- [ ] 4.6 Record the histories (D9). Run `ExchangeWorkflowReplayTest`, delete and re-record each history that fails, and add the `deposit-posting-refused-then-retried` and `sweep-failed-then-refunded` recorder scenarios. Verify: the replay test passes, and fails with a deliberate break at the deposit Posting's retry, which is then reverted.

## 5. Business tests and docs

- [ ] 5.1 Add the three business tests of the `exchange-operator-recovery` delta to `RecoveryBusinessTest`, with helpers in `common/`, and check the stubs before creation (#40's learning). Run with `--tests` for that class.
- [ ] 5.2 Update `harness.md`'s exchange-service row: the stops before the sweep that wait, `REFUND`, and the numbered deposit, sweep, move, refund and refund Posting references. Grep `docs/` and `learnings.md` for "goes no further" and `#167`. Verify by reading the diff, then run `make fast`.
