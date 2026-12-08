# Tasks

## 1. Domain: Stages, the move and the holding refund

- [x] 1.1 Add the seven `HOLDING_*` Stages with Status `REFUND_PENDING` and the transitions design.md lists to `Exchange.STATE_MACHINE`; verify the Stage-to-Status and transition tests in `ExchangeTest` cover each new Stage and pair
- [x] 1.2 Add `HoldingMove` (reference, amount, withheld, state, hash, fee) and the `holdingMove` field on `Exchange`, with `refundableAmount()`; verify `HoldingMoveTest` (guards, `settled`) and `ExchangeTest` for `refundableAmount` before and after a move
- [x] 1.3 Add `Exchange.holdingMoveDueAt(HoldingMoveDelay)` (last `REFUND_ADDRESS_MISSING` entry plus the delay, null elsewhere), `requestHoldingMove(fee, clock)` with the `2 × fee` check and its `HoldingMoveRequested` event, `failHoldingMoveRequest`, `holdingMoveResultSteps`, `failHoldingMove`, `requestHoldingPosting` with its `HoldingPostingRequested` event, `holdingPostingSteps` and `failHoldingPosting`; verify each in `ExchangeTest`, including BTC, ETH and a token, a deposit of exactly `2 × fee`, and a late result after a timeout
- [x] 1.4 Widen `awaitsRefundAddress`, `isRefundDecided`, `refundAddressSettable`, `isDelayed` and `isFinishedWithAddress`, make `refundStage()` answer `HOLDING_REFUND_TRIGGERED` once a move is recorded, and have `recordRefund`, `canRefund` and `refundWithheld` use `refundableAmount()`, with `RefundRequested` and `RefundPostingRequested` carrying `fromHoldingWallet`; verify `ExchangeTest` cases for each holding Stage, `HOLDING_MOVE_FAILED` not wanting an address, and a refund from the holding wallet of `M - fee`

## 2. Command handler and the requesters

- [x] 2.1 Add `HoldingMoveDelay` (positive) and `holdingMoveDueAt`, `requestHoldingMove`, `holdingMoveUnrequested`, `applyHoldingMove`, `holdingMoveTimedOut`, `requestHoldingPosting`, `applyHoldingPosting` and `holdingPostingTimedOut` to `ExchangeCommandHandler`, with `HoldingMoveStart`; the transaction re-checks the Refund Address and answers `ADDRESS_ON_FILE`, so the Workflow requests the refund and a deposit too small moves to `REFUND_UNAVAILABLE`. Verify `ExchangeCommandHandlerTest` has a test for each path and a `shouldWriteNothing…` run-twice test for each new public method
- [x] 2.2 Widen `refundUnrequested`'s guard to `HOLDING_POSTING_COMPLETED` and `HOLDING_POSTING_FAILED`; verify handler tests that enter it from each
- [x] 2.3 Add `HoldingMoveRequester` (address-on-file answer, fee read for BTC and ETH only, nothing read once the move is decided) and confirm `RefundRequester` reads the fee for a claim after the move; verify `HoldingMoveRequesterTest` and a `RefundRequesterTest` case from `HOLDING_POSTING_COMPLETED`

## 3. Infrastructure: mapping, persistence, configuration

- [x] 3.1 Map `HoldingMoveRequested` to `MOVE_TO_HOLDING` with no destination, `HoldingPostingRequested` to the move's Posting, and `fromHoldingWallet` to `REFUND_FROM_HOLDING` and `HOLDING_WALLET` legs, routed in `OutboxEventPublisher`; verify `ExchangeEventMapperTest` (the legs of design.md's ledger check, the token case with no `OWED_TO_GUESTS` entry) and `OutboxEventPublisherTest`
- [x] 3.2 Add `V17__34_add_exchange_holding_move.sql`, `HoldingMoveJson` (amounts as strings), and the entity and mapper fields; verify a round trip in `ExchangeRepositoryAdapterIntegrationTest`
- [x] 3.3 Add `holding-move-delay` (`EXCHANGE_HOLDING_MOVE_DELAY`, 7 days) to `ExchangeProperties`, `application.yml` and the test profile, and the `HoldingMoveDelay` bean; verify `HoldingMoveDelayPropertiesIntegrationTest` (default, not positive)
- [x] 3.4 Have the guest read answer `NO_REFUND_ADDRESS` in the holding Stages through `awaitsRefundAddress`; verify `GuestMapperTest` cases for `HOLDING_POSTING_COMPLETED` and `HOLDING_MOVE_FAILED`

## 4. Workflow

- [x] 4.1 Add `HoldingActivities` and `HoldingPostingActivities` and their implementations, register them in `TemporalConfiguration`, and replace `isRefundPending` with `holdingMoveDueAt`; verify `HoldingActivitiesImplTest`
- [x] 4.2 Rework `ExchangeWorkflowImpl.refund` as design.md decision 8 describes (`RefundEnd`, the timed wait, the move, its Posting, the concurrent cooldown, the claim from the holding wallet, `cooled.get()`); verify `ExchangeWorkflowImplTest` on the time-skipping environment: the timer one hour early and on time, the address before the timer, the address on file at the timer, nothing to move with a cooldown, the move failed or unrequested ending the Workflow, timeouts then late results, the address during the move, the claim 30 days after the release with one release and no second cooldown, and no claim leaving the Workflow running

## 5. Business test, ADR and docs

- [x] 5.1 Add `HoldingWalletBusinessTest` playing Refund Pending through the move, its Posting, the release and a later claim refunded from the holding wallet; verify it passes with `businessTest --tests HoldingWalletBusinessTest`
- [x] 5.2 Amend ADR-0024 with the move's fee read, update the exchange-service row in `docs/agents/harness.md` (the move, its Posting, the holding refund, `EXCHANGE_HOLDING_MOVE_DELAY`, the Workflow staying open), and `grep -rn` the docs and code comments for "no deadline" and "#34" so each now holds; verify by reading the diff
- [x] 5.3 Run `make fast` and verify it exits 0

## Workflow follow-up

- Review, learnings, archive and the `make check` gate follow `/issue-to-pr` steps 4 to 8.
- The pull request carries the deploy note (Workflows in Refund Pending at deploy) and waits for a human (step 8.3).
