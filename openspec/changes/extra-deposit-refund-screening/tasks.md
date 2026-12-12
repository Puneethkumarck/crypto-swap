# Tasks

## 1. The record screens before it refunds

- [ ] 1.1 Add `REFUND_SCREENING_TRIGGERED`, `_COMPLETED` and `_FAILED` to `ExtraDeposit.Status` and the api's `ExtraDepositStatus`, the step `REFUND_SCREENING` (wait kind `SCREENING`), the `refundScreening` field, and the transitions design.md lists, with the screening request as the action into `REFUND_SCREENING_TRIGGERED`. Verify with `ExtraDepositTest`'s transition and status-mapping tests (and any enum-parity test the api has).
- [ ] 1.2 Route the four send paths (`dueSteps` from `REFUND_DUE`, from `REFUND_ADDRESS_MISSING` with an address, from `HOLDING_POSTING_COMPLETED` with an address, and `holdingMoveSteps` with an address) into the screening. Re-screen in `REFUND_SCREENING_TRIGGERED`/`_FAILED` when the address on file differs. Add the drop branch for the new states before any move. Narrow `needsRefundFee`. Verify with `ExtraDepositTest` cases: each path enters `REFUND_SCREENING_TRIGGERED` and publishes `AddressScreeningRequested` with `…:REFUND_SCREENING:1`, no address still waits, an operator's new address re-screens under `:2`, a drop requests the drop Posting, and the failed claim's retry screens before `CLAIM:2`.
- [ ] 1.3 Extend `screenedSteps` with the refund screening's decision (address, fee): a proceed refunds from the Deposit Address or claims from the holding wallet (including the `REFUND_UNAVAILABLE`, `NOTHING_TO_REFUND`, `HOLDING_REFUND_FAILED` and dropped outcomes); a hold or refuse stops in `REFUND_SCREENING_FAILED`; an earlier reference or another address changes nothing. Add `needsRefundFeeOn`, the retry in `REFUND_SCREENING_FAILED` and in a delayed `REFUND_SCREENING_TRIGGERED` (next number), and `offersRetry`. Verify with `ExtraDepositTest` cases for each outcome and for the return or close refused in the new states.

## 2. The Exchange, the handler, the stepper and routing

- [ ] 2.1 Pass the address and fee through `Exchange.extraDepositScreenedSteps` (with the cooldown), widen `refundAddressSettable` for a record in `REFUND_SCREENING_FAILED` (not while the Exchange's own refund is under way for the address on file), and tell records in the refund screening states of a changed address in `extraDepositsToldOfRefundAddress`. Verify with `ExchangeExtraDepositTest`: settable per state, told per state, and `awaitsRefundAddress` unchanged.
- [ ] 2.2 Add the fee argument and the ERROR/INFO logs to `ExchangeCommandHandler.applyExtraDepositScreening`, and `ExtraDepositStepper.applyScreening`, which reads the fee only when `needsRefundFeeOn`. Point `ExtraDepositActivitiesImpl.applyScreening` at the stepper. Verify with `ExchangeCommandHandlerTest` (proceed sends once, refusal stops, a `shouldWriteNothing…` run-twice test for the proceed, the refusal and the screening request), `ExtraDepositStepperTest` (fee read or not) and `ExtraDepositActivitiesImplTest`.
- [ ] 2.3 Route `AddressScreened` decisions with an `X` reference through `ExtraDepositResults.screeningResult` in `AddressScreenedHandler`. Verify with its unit test, and with `AddressScreeningResultConsumerIntegrationTest` extended for an `X` reference.
- [ ] 2.4 Add `V29__203_add_extra_deposit_refund_screening.sql`, the embeddable column and the mapper. Verify with a round trip in `ExchangeRepositoryAdapterIntegrationTest`.
- [ ] 2.5 Update the operator's address route tests for a stopped record. Verify with the `OperatorRefundAddressService` or controller test that covers `refundAddressSettable`.

## 3. The Workflow

- [ ] 3.1 Add `ExtraDepositWorkflowImplTest` cases for a refund screening wait: proceed applied, timeout then late decision, and a change (an operator's retry or address) waking the loop. Verify the class passes.
- [ ] 3.2 Record new histories with `recordWorkflowHistories --tests` for: screened and sent; refused then an operator's address; refused then retried; a claim from the holding wallet screened and sent. Re-check the existing recorder scenarios that reach a refund. Run `ExtraDepositWorkflowReplayTest`, and prove a new history covers the step with a deliberate break (a changed result shape for `applyScreening` or an extra Activity call) that the replay test catches.

## 4. End to end and docs

- [ ] 4.1 Add `publishExtraDepositRefundCleared` (and a refusal variant) to the business test helper. Add business tests for a cooldown refund screened and sent (no return before the proceed) and one stopped by a refusal. Update every business test that reaches a cooldown refund (grep `RETURN_DEPOSIT`, `REFUND_FROM_HOLDING`, `stubReturn`). Verify each changed class with `businessTest --tests`.
- [ ] 4.2 Add the extra deposit's refunds to ADR-0024's #201 refinement, and update exchange-service's row in `docs/agents/harness.md` and `CONTEXT.md` where they describe the refund screening or the cooldown refund. Verify by reading the diff.
- [ ] 4.3 Run `make fast` and verify it exits 0.
