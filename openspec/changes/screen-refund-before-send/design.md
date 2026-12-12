# Design

## Context

Today every refund the Exchange sends to the Refund Address goes through `ExchangeWorkflowImpl.requestRefund(exchangeId, reason)`. That method calls `RefundRequester.requestRefund`, which reads the fee estimate and moves the Exchange from its source Stage to the refund's `_TRIGGERED` Stage. The call sites are `refund` and `sendRefund`, and they cover:

- the refund from custody, for every reason;
- the holding claim;
- an address given after a failed move;
- the restart of an unrequested refund.

The one other send is the retry of a failed refund. `Exchange.refundRetrySteps` builds it inside `ExchangeCommandHandler.carryOutRecovery`, under `…:REFUND_TRIGGERED:{n}`.

compliance-service screens addresses synchronously (#183, `RecipientAddressScreeningService`) and deposits over Kafka (#20). ADR-0024 requires the Workflow to ask over Kafka and wait for a signal with a timeout.

## Goals / Non-Goals

**Goals**

- One screening step in front of every send above, failing closed.
- Old histories replay unchanged; new histories cover the new path.

**Non-Goals**

- The return from the Venue (#202) and the extra-deposit refunds (#203). Their sends keep their current path. The new topics are shaped for them: keyed by the Exchange ID, and the reference is free text.
- Blocking or reporting a sanctions hit (#195).
- A Guest-facing change: the website already shows Refund Pending with "your refund is being sent", and `delayed` covers the stop.

## Decisions

### compliance-service: one more consumer on the address screening record

`AddressScreeningRequestConsumer` (binding `addressScreeningRequest`, `-dlt` dead letters as the deposit consumer has) validates `AddressScreeningRequest` and hands an `AddressScreeningRequestedEvent` to `AddressScreeningRequestedEventHandler`. The handler:

- reads any screening on record under the reference, unavailable ones included (`findFirstByReference`), so a redelivery never asks the vendor again;
- if one is on record and it is for another subject, Asset or address, throws the existing `ReusedScreeningReferenceException`. The consumer is not told this is retryable, so the request is dead-lettered;
- if one is on record for the same request, changes nothing and publishes nothing, as the deposit handler does;
- otherwise screens through `ScreeningProvider.screenAddress` and calls `AddressScreeningCommandHandler.recordAndPublish`. That method saves the screening under the Recipient Address policy and publishes `AddressScreenedEvent` through the outbox in one transaction.

The outbox routes `AddressScreeningDecision` to `compliance-address-screening-results`, keyed by the Exchange ID.

*Alternative:* a separate table with a unique reference. It is not needed, because Kafka delivers one partition's records in order, so two deliveries of one request do not run at once.

### exchange-service: three Stages and a `refund_screening` JSON column

- **Stages.** `REFUND_SCREENING_TRIGGERED`, `_COMPLETED` and `_FAILED` form the triplet the Architecture standard asks of every asynchronous step. All three read Refund Pending. A Stage has one Status, and the refund's own Stages differ (Failed from custody, Refund Pending for the unapproved and holding refunds). Refund Pending ("the refund waits") is true of every path.
- **`RefundScreening` record.** It holds `number`, `reference`, `address`, `state` (`REQUESTED`, `PROCEEDED`, `STOPPED`) and `decision`. It is kept as the `refund_screening` JSON column (V-next migration), as `sweep` and `refund` are.
- **References.** They are numbered from 1 (`{exchangeId}:REFUND_SCREENING_TRIGGERED:{n}`). compliance-service answers a repeated reference with nothing, so every new screening, the first included, takes a fresh number. ADR-0024 is refined to say so beside the cooldown deposit's screening.

Transitions are added as the exchange-workflow delta lists. Their sources are every Stage that may go to `REFUND_TRIGGERED`, `UNAPPROVED_REFUND_TRIGGERED` or `HOLDING_REFUND_TRIGGERED` today. From `REFUND_SCREENING_COMPLETED` the existing `refundSteps` apply unchanged, because `refundStage()` still decides the refund's Stage.

Guards widened:

- `refundStillToRequest`: true in `REFUND_SCREENING_*`, so `isRefundDecided` is false there and `refundUnrequested` may stop the Exchange in `REFUND_FAILED`.
- `refundWasDue`: also true in `REFUND_SCREENING_TRIGGERED` and `REFUND_SCREENING_FAILED`.
- `refundAddressSettable`: true in `REFUND_SCREENING_FAILED`, false in `REFUND_SCREENING_TRIGGERED` and `_COMPLETED`.
- `setRefundAddress`: tells the Workflow (`RefundAddressGiven`) in `REFUND_SCREENING_FAILED`.
- `RETRY_STAGES` and `isDelayed`: include `REFUND_SCREENING_FAILED`.
- `retrySteps`: in `REFUND_SCREENING_FAILED`, requests the next screening.

### Applying a decision: one Activity, fee read outside the transaction

`RefundScreeningActivities` takes `@ActivityInterface(namePrefix = "RefundScreening")`, since `ScreeningActivities` already registers `requestScreening` and others. It has four methods:

- `requestRefundScreening(exchangeId, reason)` returns `RefundScreeningStart`: a screening wait, the refund's wait when the refund is already requested, or nothing when no address is on file (`REFUND_ADDRESS_MISSING`). It runs twice without a second publish, because it returns the current screening when one is requested for the address on file.
- `applyRefundScreening(exchangeId, reference, decision)` runs under the fee-estimate options (bounded, `DependencyRefusedException` not retried).
  - It first reads the Exchange and returns `IGNORED` unless the reference is the current screening's.
  - For a proceed it reads the fee estimate outside any transaction, but only for BTC or ETH and when no refund transfer exists yet. A retried refund resends its recorded amount.
  - It then calls `ExchangeCommandHandler.applyRefundScreening`, which re-checks inside the transaction that the reference is current, still awaited, and screening the address on file.
  - A proceed applies `SCREENING_COMPLETED` and then the refund steps: a new refund, `REFUND_UNAVAILABLE`, or the next attempt of a failed refund. Any other decision applies `REFUND_SCREENING_FAILED` and logs at ERROR.
  - It returns `RefundScreeningEnd`: the refund's wait, `UNAVAILABLE`, `STOPPED` or `IGNORED`.
- `refundScreeningTimedOut(exchangeId, reference)` moves the Exchange to `REFUND_SCREENING_FAILED` and logs at ERROR. It changes nothing unless that reference is still awaited in `REFUND_SCREENING_TRIGGERED`.
- When `applyRefundScreening` fails for good, the Workflow calls the existing `refundUnrequested`, which moves the Exchange from the screening Stage to `REFUND_FAILED` with no refund, as a failed fee read does today.

### The Workflow: a version branch inside `requestRefund`

`ExchangeWorkflowImpl.requestRefund` is the single call site for every refund send. It checks `Workflow.getVersion("refund-screening", DEFAULT_VERSION, 1)` once per Workflow and caches the answer in a field. At `DEFAULT_VERSION` it runs today's code. At version 1 it runs `screenAndRequestRefund`, which loops:

1. Call `requestRefundScreening`. A refund wait is returned as it is. Nothing ends the loop with `null`, as today's no-address path does.
2. Wait for a decision on the current reference, a new operator order, or a new address (`refundAddresses` grew), for the screening timeout. Past it, call `refundScreeningTimedOut` once and wait on without a timeout.
3. On a decision, apply it:
   - a refund wait is returned;
   - `UNAVAILABLE` returns `null`, which ends the refund as `REFUND_UNAVAILABLE` does today;
   - `STOPPED` waits for an order or an address;
   - `IGNORED` waits for an order or an address, as `STOPPED` does: the decision stays among the signals, so waiting on its reference again would find it at once.
4. On a new address, go back to 1. That screens the new address under the next number, because the address on file no longer matches the current screening.
5. On an order, call `recovery.carryOut(REFUND_SCREENING_FAILED)`. `RETRIED` carries the next screening's wait, and `NONE` keeps waiting.

A failed refund's retry is the one send outside `requestRefund`. `carryOutRecovery` in `REFUND_FAILED` with a failed transfer now requests the next screening when the Exchange has a `refundScreening`, and answers `RESTART`. Only version-1 Workflows set that column, so an old Workflow keeps its old retry. `refundSent` passes a `RESTART` from its wait up to `refund` and `sendRefund`, which call `requestRefund` again; that picks up the requested screening. `recoveryCarriedOut` answers `RESTART` in the same case (a screening on record and a failed transfer, `Exchange.screensRefundRetry`), for an Activity retried after its commit; a timed-out transfer's retry still answers `RETRIED` under its reference.

The signal is `addressScreened(AddressScreeningSignal)`, which is new, so old histories never hold it. `AddressScreeningResultConsumer` (binding `addressScreeningResult`, `-dlq`) and `AddressScreenedHandler` route a decision to `ExchangeWorkflowSignals.addressScreened`.

### Tests and histories

- Unit: the `Exchange` domain and the handler, with a run-twice test for each new handler method; the Workflow on the time-skipping environment (new nested group); and the compliance-service handler and mapper.
- Integration: both consumers through the real binder, dead letters included; the outbox route in each service; the repository round trip of the JSON column; and the Ops route in `REFUND_SCREENING_FAILED`.
- Business: one test in exchange-service for each acceptance criterion's flow, and one in compliance-service for the request and result round trip.
- Every existing Workflow and business test that reaches a refund plays a proceed now. The recorder gains two scenarios, recorded with `--tests`, and each is proven by a deliberate break.

## Risks / Trade-offs

- **Every refund now waits for compliance-service**, so an outage delays refunds and stops them at the timeout. This is fail-closed by the user's decision. The operator retries once compliance-service is back.
- **An operator's address while a screening is in flight is refused** (409). Admitting it would race the decision; the operator waits for the stop, which the timeout bounds.
- **A late decision for an earlier reference is dropped** in the Workflow. compliance-service still records the screening, so the compliance record shows it.
- **Many existing tests reach a refund.** Grep `ExchangeWorkflowImplTest`, `ExchangeWorkflowExpiryRaceTest`, the recorder and `src/business-test` for `requestRefund` and `REFUND_TRIGGERED`, and update each one in the group that changes the Workflow.

## Migration Plan

- Add a Flyway migration in exchange-service for the nullable `refund_screening` JSON column.
- Configure two new topics in each service, with defaults that agree.
- Rollback: the version marker keeps new Workflows on the new branch. Rolling back the code would fail them on replay, so roll forward.
