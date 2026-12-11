## 1. exchange-service domain: the record

- [ ] 1.1 `ExtraDeposit`: the new statuses and transitions (design Decision 1), `Step` `HOLD`/`HELD`/`CLAIM`/`CLAIMED`, `awaitingAddressSince`, the holding-move and holding-refund transfer copies, `awaitsRefundAddress(onFile)`, `keepsTheAddress`/`restartsTheCooldown`/`isSettled` after the move, `NOTHING_TO_REFUND`, `REFUND_ADDRESS_MISSING` with no ERROR. Verify: `ExtraDepositTest` per transition, reference lengths for attempt 999, the refusals of return/close in holding states.
- [ ] 1.2 The record's steps: the wake-up decision (move, too small, refund if an address is on file, release), the move request with the twice-the-fee rule, the move's and claim's results and timeouts, the move and claim Postings with unclaimed-funds' entries, the claim's fee rule, retry in the three failed states, drop handling in holding states. Verify: `ExtraDepositTest`, `ExtraDepositStepperTest`.

## 2. exchange-service domain: the Exchange

- [ ] 2.1 `Exchange.status()`/`ownStatus` with the Refund Pending overlay below Verifying, the waiting count, Status changes published at the first and last wait. Verify: `ExchangeExtraDepositTest`.
- [ ] 2.2 The Refund Address across records: `awaitsRefundAddress`, `lateClaim`, `giveRefundAddress` (hold or put on file and tell each waiting record), `setRefundAddress` and `refundAddressSettable` on Finished/Expired, `decideHeldRefundAddress` release telling every waiting record, the refusal when only failed moves wait; `ExchangeChangeResult` carrying several events and the handlers publishing each. Verify: `ExchangeTest`/`ExchangeExtraDepositTest`, `ExchangeCommandHandlerTest`, `ExchangeOperatorCommandHandlerTest`.

## 3. Workflow and activities

- [ ] 3.1 `next()` step with `wakeAt`; new Activity `wakeUp`; `ExtraDepositWorkflowImpl` timed wait behind `Workflow.getVersion`. Verify: `ExtraDepositWorkflowTest` on the time-skipping environment (move after 7 days not before, address before the timer, release after the move while still running), `ExtraDepositActivitiesTest`.
- [ ] 3.2 Record a history of a deposit that waited, moved, was released and claimed; the four earlier histories replay. Verify: `ExtraDepositWorkflowReplayTest`.

## 4. Persistence, API and routes

- [ ] 4.1 Migration V26 (columns, backfill), entity, JSON copies and mapper, `refund_pending_extra_deposits` written and searched, `ExchangeSummary.status()`. Verify: `ExchangeEntityMapperTest`, `ExchangeRepositoryAdapterIntegrationTest` (round trip, search by Refund Pending, backfill).
- [ ] 4.2 `-api`: `laterDeposits` with `LaterDepositResponse`/`LaterDepositRefundState`, `ExtraDepositStatus` values, `OpsExtraDepositResponse` holding fields; guest and ops mappers; OpenAPI documents. Verify: `GuestMapperTest`, `OpsExchangeMapperTest`, the guest and ops controllers' integration tests (Refund Address on a Finished Exchange with a waiting deposit, held after a move, 409 when only failed moves wait), OpenAPI drift.

## 5. Website

- [ ] 5.1 Regenerate the API types; list later deposits with their state lines; the Refund Address form under a Refund Pending overlay with the Exchange's own details below. Verify: `ExchangeStatus.test.tsx`, typecheck, lint.

## 6. Business tests and docs

- [ ] 6.1 `CooldownDepositRefundPendingBusinessTest`: Refund Pending then refunded on the Guest's address; moved, released, held, released by an operator, claimed. Verify: run with `--tests`.
- [ ] 6.2 ADR-0011 refinement line (Refund Pending overlay), `CONTEXT.md` (**Status**, **Cooldown deposit**), `harness.md` Layout row if needed, the Ops Console spec text. Verify: `grep -rn "keeps the address and raises an ERROR" docs CONTEXT.md` shows no stale statement.
