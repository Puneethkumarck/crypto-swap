# Tasks

## 1. The aggregate screens before a return

- [ ] 1.1 Add the transitions `VENUE_ORDER_FAILED`, `VENUE_RETURN_ADDRESS_MISSING`, `VENUE_RETURN_FAILED` → `REFUND_SCREENING_TRIGGERED` and `REFUND_SCREENING_COMPLETED` → `VENUE_RETURN_TRIGGERED` with the actions design.md lists. Verify with the transition test in `ExchangeTest`.
- [ ] 1.2 Add `Exchange.returnsFromTheVenue()`, `venueReturnScreeningSteps(clock)` (with the held-address release, the `REFUND_SCREENING_FAILED` new-address case and the `RETURN` order carried out), the return branch of `refundScreeningDecisionSteps` (`recordVenueReturn` or `recordResentVenueReturn` to the address on file), `screensVenueReturnRetry()`, and the screening branch of `venueReturnRetrySteps` and `restartsOnRetry`. Verify with domain tests: a proceed sends the return (not a refund), the resent return goes to the address on file under `:2`, a refusal stops in `REFUND_SCREENING_FAILED`, a late proceed for an earlier reference changes nothing, a timed-out return's retry keeps its reference, and an Exchange with no screening on record keeps the old retry.

## 2. The handler and Activities

- [ ] 2.1 Add `ExchangeCommandHandler.requestVenueReturnScreening`, make `endOf` answer the return's wait, `RefundRequester.applyRefundScreening` read no fee for a return, and `carryOutRecovery` / `restartedOnRetry` answer `RESTART` for a screened failed-return retry. Verify in `ExchangeCommandHandlerTest` with a `VenueReturnScreeningTests` group: each outcome, a `shouldWriteNothing…` run-twice test for the request, for a proceed and for the restarted retry, and in `RefundRequesterTest` that no fee is read for a return.
- [ ] 2.2 Add `RefundScreeningActivities.requestVenueReturnScreening` and its implementation. Verify with `RefundScreeningActivitiesImplTest`.

## 3. The Workflow

- [ ] 3.1 Branch `returnFromTheVenue` on `Workflow.getVersion("venue-return-screening", DEFAULT_VERSION, 1)`, share the screening loop between the refund and the return, and restart the return's screening on `RESTART`. Verify with a `WhenScreeningAReturn` group in `ExchangeWorkflowImplTest`: proceed and send, refusal then an operator's address, timeout then a late proceed, a late proceed for an earlier reference, no address then an address, and a failed return retried and screened again.
- [ ] 3.2 Make `screenEveryRefundAddressClear()` cover the return's start, and update every Workflow test that reaches a return. Verify each changed class passes.
- [ ] 3.3 Record two histories with `recordWorkflowHistories --tests` (return screened and sent; return refused), update the recorder's existing return scenarios only if they no longer record, run `ExchangeWorkflowReplayTest`, and prove each new history covers the step with a deliberate break the replay test catches.

## 4. End to end and docs

- [ ] 4.1 Add a business test for a return screened and sent, and one stopped by a refusal (Refund Pending, `delayed`, no withdrawal). Update the existing business tests that reach a return to play a proceed (`RecoveryBusinessTest` and others found by grep). Verify each changed class with `--tests`.
- [ ] 4.2 Add the return to ADR-0024's #201 refinement, and update exchange-service's row in `docs/agents/harness.md` and `CONTEXT.md` where they describe the return or the refund screening. Verify by reading the diff.
- [ ] 4.3 Run `make fast` and verify it exits 0.
