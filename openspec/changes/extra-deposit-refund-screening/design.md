# Design

## Context

The extra deposit's Workflow (`ExtraDepositWorkflowImpl`) is step-driven. The `next` Activity (`ExtraDepositStepper.next` → `ExchangeCommandHandler.nextExtraDepositStep`) applies `ExtraDeposit.dueSteps` and answers what to wait for: a `ResultWait` for the record's awaited `Step` (Posting, transfer or screening, each with its timeout), a wake-up time, or a change. The Workflow then waits for a signal whose reference matches that wait. For screenings, any earlier number of the same step also matches (`sameStep`). On a match it runs `applyPosting`, `applyTransfer` or `applyScreening`. Past the timeout it runs `timedOut`, which marks the record delayed with a retry offered, and goes on waiting.

A cooldown deposit's refund to the Refund Address is ordered in four places:

- `dueSteps` from `REFUND_DUE` (`SCREENING_COMPLETED` for #168, `REFUND_DECIDED` for #169), via `refunded`;
- `dueSteps` from `REFUND_ADDRESS_MISSING` once an address is on file, via `refunded`;
- `holdingMoveSteps` (the `wakeUp` Activity at the holding-move timer) with an address on file, via `refunded`;
- `dueSteps` from `HOLDING_POSTING_COMPLETED` with an address on file, via `claimed` (#170).

The retry of a failed claim (`HOLDING_REFUND_FAILED` → `HOLDING_POSTING_COMPLETED`) goes through the fourth path with the next `CLAIM` number. `ExtraDepositStepper` reads the fee estimate before `next` or `wakeUp` when `needsRefundFee()` is true.

#201 added `AddressScreeningRequested` (outbox → compliance-service's address screening topic), the `RefundScreening` record (number, reference, address, state, decision) and `AddressScreenedHandler`, which signals the Exchange's Workflow.

## Goals / Non-Goals

**Goals**

- The four send paths above, and the claim's retry, screen the address on file first and fail closed.
- The extra deposit's Workflow code stays as it is, so every recorded history replays without a version marker.

**Non-Goals**

- An operator's return order (`RETURN`) to an address they type: #187 screens that destination when the order is given.
- Irregular extra deposits: they are never refunded to the Refund Address.
- A close or return order from the new stop. The issue asks for a retry or another address, and the stop refuses both orders as the other screening states do.

## Decisions

### A new step with wait kind `SCREENING`, not a Workflow change

`ExtraDeposit.Step` gains `ADDRESS(REFUND_SCREENING_TRIGGERED, SCREENING)`, with reference `{exchangeId}:X{hash}:ADDRESS:{n}`, where `n` is the number of entries into `REFUND_SCREENING_TRIGGERED`. Through `awaitedStep()` → `extraDepositStep`, the `next` Activity answers a `ResultWait` with the screening timeout. The Workflow waits on `screeningResult` signals as it does for the deposit screening, and `sameStep` keeps the two steps apart (`…:SCREENING:` against `…:ADDRESS:`). A decision reaches `applyScreening`, a timeout reaches `timedOut`, and an operator's order or another address reaches the Workflow as `changed`. None of these adds a Workflow command, so old histories replay unchanged and running Workflows pick up the step at their next `next`.

*Alternative:* a separate signal and wait loop like the Exchange Workflow's `screenAndRequestRefund`. It needs a version branch and adds nothing that the step loop does not already do.

### The record keeps a `RefundScreening` copy

`ExtraDeposit` gains `@Nullable RefundScreening refundScreening`, reusing #201's record. It is stored as the JSON column `refund_screening` on `exchange_extra_deposit` (V29), mapped as the Exchange's is (`RefundScreeningJson`). The copy holds the address that was screened, which the stop and a later address change are judged against.

### States and transitions

- `SCREENING_COMPLETED`, `REFUND_DECIDED`, `REFUND_ADDRESS_MISSING` and `HOLDING_POSTING_COMPLETED` → `REFUND_SCREENING_TRIGGERED`. The transition's action publishes `AddressScreeningRequested(exchangeId, reference, asset, address)`.
- `REFUND_SCREENING_TRIGGERED` → `REFUND_SCREENING_TRIGGERED`: a retry after a timeout, or another address.
- `REFUND_SCREENING_TRIGGERED` → `_COMPLETED` or `_FAILED`.
- `REFUND_SCREENING_FAILED` → `REFUND_SCREENING_TRIGGERED`.
- `REFUND_SCREENING_TRIGGERED` and `_FAILED` → `DROP_POSTING_TRIGGERED`, for a drop before any move.
- `REFUND_SCREENING_COMPLETED` → `RETURN_TRIGGERED`, `REFUND_UNAVAILABLE`, `HOLDING_REFUND_TRIGGERED`, `HOLDING_REFUND_FAILED`, `NOTHING_TO_REFUND` or `DROP_POSTING_TRIGGERED`.

`ExtraDepositStatus` in exchange-service-api gains the three names, which are at most 40 characters as the column requires.

### Where the screening starts

A private `refundScreened(refundAddress, clock)` replaces the calls to `refunded` and `claimed` in the four paths when an address is on file. It records `RefundScreening.requested(n, referenceOf(ADDRESS, n), address)` and enters `REFUND_SCREENING_TRIGGERED`. With no address, `refunded(null, …)` still enters `REFUND_ADDRESS_MISSING`.

`dueSteps` also re-screens:

- in `REFUND_SCREENING_TRIGGERED` and `REFUND_SCREENING_FAILED` when the address on file differs from the one screened. That is an operator's new address.

`retried` re-screens under the next number in `REFUND_SCREENING_FAILED`, and in a delayed `REFUND_SCREENING_TRIGGERED`, because compliance-service answers a repeated reference with nothing (ADR-0024). `offersRetry` adds `REFUND_SCREENING_FAILED`; the delayed `TRIGGERED` is already offered by `(delayed && awaitedStep().isPresent())`.

The drop branch of `dueSteps` adds `REFUND_SCREENING_TRIGGERED` and `_FAILED` when `!movedToHolding()`.

### Applying a decision: the stepper reads the fee, the handler sends in one transaction

`ExtraDepositActivitiesImpl.applyScreening` calls a new `ExtraDepositStepper.applyScreening(exchangeId, transferId, reference, decision)`. It reads the fee estimate outside any transaction when `record.needsRefundFeeOn(reference, decision, addressOnFile)` is true: the record awaits that refund screening reference, the decision is proceed, the screened address is on file, and the Asset pays its own fee. It then calls `ExchangeCommandHandler.applyExtraDepositScreening(exchangeId, transferId, reference, decision, fee)`.

`ExtraDeposit.screenedSteps(reference, decision, refundAddress, fee, clock)` dispatches on the state:

- In `SCREENING_TRIGGERED` it does what it does today.
- In `REFUND_SCREENING_TRIGGERED` it acts only when `refundScreening.screens(reference, refundAddress)`:
  - A proceed applies `REFUND_SCREENING_COMPLETED` (screening `decided`, `delayed` false), then one of:
    - the drop Posting, when the record was reported dropped and was never moved to the holding wallet;
    - `claimed(address, fee)`, when `movedToHolding()`;
    - otherwise `refunded(address, fee)`.
  - Hold or refuse applies `REFUND_SCREENING_FAILED`.
- Anything else, such as an earlier reference, another address, or another state, answers no steps.

The Exchange's wrapper passes the address cooldown, since a `NOTHING_TO_REFUND` settles the record and restarts the cooldown. A fee needed but not read (the record changed between the read and the transaction) throws as `refunded` already does, so Temporal retries the Activity, which reads again.

`needsRefundFee()` is no longer true in the four states that now screen first, so `next` and `wakeUp` read no fee for them.

### Routing address screening decisions

`AddressScreenedHandler` first offers the decision to `ExtraDepositResults.screeningResult`, as `DepositScreenedHandler` does. An `X` reference is signalled to the record's Workflow (`screeningResult`). Anything else goes to the Exchange's Workflow as before.

### Another address for a stopped record

`Exchange.refundAddressSettable()` admits an operator's address when a record is in `REFUND_SCREENING_FAILED`, or in a `REFUND_SCREENING_TRIGGERED` whose screening timed out, and `!refundUnderWayForAddressOnFile()`. The second condition keeps the Exchange's own in-flight refund screening from having its address replaced under it. `awaitsRefundAddress()`, which the Guest's route and the notices read, is not widened. `extraDepositsToldOfRefundAddress(after)` also answers `ExtraDepositChanged` for each record in `REFUND_SCREENING_TRIGGERED` or `_FAILED` when the address on file changed. The record's next `next` then screens the new address under the next number, and a decision for the old one changes nothing. The Exchange's own Stage gets no signal from this path unless `setRefundAddress` already gave it one.

### Logs

- `REFUND_SCREENING_FAILED` logs at ERROR with the Exchange ID, the transfer ID and the reference.
- A timeout already logs at ERROR in `extraDepositTimedOut`.
- `REFUND_SCREENING_TRIGGERED` logs at INFO.

## Risks / Trade-offs

- **[Tests that reach a cooldown refund now wait for a decision]**: `ExtraDepositBusinessTest`, the cooldown review, refund-pending and holding business tests, `ExtraDepositTest`, `ExchangeExtraDepositTest`, `ExtraDepositStepperTest` and the handler tests expect `RETURN_TRIGGERED` or `HOLDING_REFUND_TRIGGERED` straight after a step. Mitigation: grep for those states, `stubReturnDeposit`, `RETURN_DEPOSIT` and `REFUND_FROM_HOLDING`, and have each test play a proceed. The business helper gains `publishExtraDepositRefundCleared`, which awaits the screening request for the record and publishes a proceed under its reference.
- **[Recorded histories whose recorder scenarios reach a refund]**: the committed files still replay, because the Workflow code is unchanged. Re-recording them is not needed, but a recorder scenario that runs again (only with `--tests`) must answer the screening.
- **[A Workflow test proves less than it seems]**: `ExtraDepositWorkflowImplTest` mocks the Activities, so the domain path is proved in the domain and handler tests. The Workflow tests prove the wait, the timeout and the order of signals.
- **[Operator's address widens a route]**: `refundAddressSettable` also gates the Exchange's own Stages. The new clause only adds the stopped records, and a domain test pins it per state (learning #34).

## Migration Plan

- V29 adds the nullable `refund_screening` JSON column to `exchange_extra_deposit`. Records written before have none and never needed one.
- A running extra deposit Workflow waiting for a change in `REFUND_ADDRESS_MISSING` or `HOLDING_POSTING_COMPLETED` screens at its next `next`. One already past the send is unaffected.
- Rollback: roll forward. An older build would fail on the new status names.
