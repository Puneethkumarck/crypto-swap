## Context

**Where the Exchange Workflow stands today.**
- After a proceed decision it requests the sweep at once (#24). `SweepRequester` reads the Venue's funding address through `FundingAddressProvider`, then `ExchangeCommandHandler.requestSweep` moves the Exchange to `SWEEP_TRIGGERED` and publishes the `SWEEP_TO_VENUE` transfer request.
- The sweep's request Activity runs under `SWEEP_REQUEST` options: at most 10 attempts, with `VenueServiceClientException` and `VenueServiceResponseException` not retried. Once it fails for good, `sweepUnrequested` stops the Exchange in `SWEEP_FAILED`, unless an earlier attempt requested the sweep.

**What the refund can build on.**
- The pair's limits come from `Estimator.limits(pair)`. It reads `VenueTermsProvider` (`VenueServiceTermsAdapter`) and builds `Pricing.limits()`: the larger of the Venue's minimum and twice the network fee over the rate, and the Venue's maximum. Creation and the Estimate API use the same read, and `Pricing.requireWithin` treats both bounds as included.
- The adapter throws:
  - `VenueServiceClientException` on a 4xx;
  - `VenueServiceResponseException` for an answer that is not a quote, or a quote for another pair;
  - `VenueUnavailableException` or `VenueServiceServerException` otherwise.
- custody-service's fee estimate is read only by the Ops Console's return of an unassigned deposit (#44), through `NetworkFeeProvider` (`CustodyServiceNetworkFeeAdapter`). That adapter retries three times itself (`@Retryable`) and calls an unusable answer `DependencyUnavailableException`, as ADR-0019 wants on a request path.
- custody-service already takes a `REFUND` transfer request. It names an Exchange and a destination, and no deposit fields, which its `RequestTransfer` refuses for any purpose but `RETURN_DEPOSIT`. It is sent from the Asset's deposit wallet, the fee is paid on top of the amount, and the result comes on `custody.transfer-results.v1` like the sweep's. `TransferResultConsumer` already signals every result that names an Exchange to its Workflow, which tells results apart by reference.
- #119's return Posting for an unassigned deposit:
  - debits `OWED_TO_UNKNOWN_SENDERS` the deposit;
  - credits `CUSTODY` the amount sent;
  - credits `NETWORK_FEES` the amount withheld;
  - debits `NETWORK_FEES` and credits `CUSTODY` the fee reported.

## Goals / Non-Goals

**Goals:**
- The decisions of 2026-12-05 on #30, as written: ADR-0024 amended with "a fresh Estimate before the sweep"; the limits read and the fee read bounded with no retry of a refusal or an unusable answer; `REFUND_UNAVAILABLE` with no Posting; and `REFUND_ADDRESS_MISSING` as a Stage of its own.
- The refund as one more request-and-wait triplet (ADR-0024), with a timeout and an operator stop, followed by its Posting triplet.
- Failed while the refund is in flight, Refunded once confirmed; the guest read and the status page show the reason, what happens next and the refund's hash.

**Non-Goals:**
- Refund Pending, the refund form, and the Refund Address email (#31). An Exchange with no Refund Address stops in `REFUND_ADDRESS_MISSING`, and #31 moves it on.
- The drift check and Awaiting Approval (#32). It will reuse the limits read's Activity and its ADR wording.
- The operator's retry of a failed refund, of an unread fee or of a refused refund Posting (#40). The Workflow completes at those stops with a `TODO(#40)`, as the sweep's do.
- Refunds for other causes: a screening refusal (#38), a deposit during the cooldown (#33), and a failure after the sweep (#40).
- The Ops Console's view of the refund transfer (#45). The new Stages show through `ExchangeStage`.

## Decisions

### The check is a Sweep Activity of its own, under the sweep's bound

`SweepActivities.checkAmountReceived(exchangeId)` returns `AmountCheck.WITHIN_LIMITS` or `OUTSIDE_LIMITS`, and the Workflow calls it on the `sweepRequest` stub (`SWEEP_REQUEST` options).
- **Answering from the record.** It writes nothing. When the Exchange has been in `SWEEP_TRIGGERED` it answers `WITHIN_LIMITS` without a read; when a refund reason is recorded, it answers `OUTSIDE_LIMITS`. The Workflow's history holds its answer, so a replay never reads again.
- **When the read fails for good.** The Workflow calls the existing `sweepUnrequested(exchangeId, cause)`, which stops the Exchange in `SWEEP_FAILED` (Exchanging, `delayed` true) with no sweep transfer.
  - The decision says only "under the same conditions as 1" for the limits read. Its failure is, like an unread funding address, a sweep that could not be requested, so it takes the same Stage and the same ERROR line.
  - The ADR amendment says so, and the human reviewing the pull request at step 8.3 can change it.
- **No change to the sweep request.** The sweep's own Activity keeps reading only the funding address. A first Activity that answered "within" never runs again.

Alternative: put the check inside `requestSweep`. Rejected because its answer would then be a union (a wait, or "refund instead"), which Temporal's data converter writes poorly, and because #32 needs the check on its own.

### The fee read gets its own port, with no retry of its own

The new port is `RefundFeeProvider.refundFeeOf(Asset)` in `domain.exchange`. `CustodyServiceRefundFeeAdapter` implements it:
- it throws `DependencyRefusedException` for a 4xx and for an unusable answer;
- it throws `DependencyUnavailableException` for no answer, a 5xx, custody-service's vendor unavailable, or a body cut off while read (`BrokenOffAnswers`);
- it has no `@Retryable`, so a refusal is tried exactly once.

The refund's request Activity runs under `REFUND_REQUEST` options: at most 10 attempts, with `DependencyRefusedException` not retried. Temporal matches that list by type name, so the adapter throws that class itself and no subclass.

The call and the usability test are shared with the Ops Console's adapter through a package-private helper, so the Ops Console's behaviour (three tries, 503) is unchanged. A second `NetworkFeeProvider` bean would have broken the Ops return's injection, and the Ops return needs the unusable answer to stay retryable (ADR-0019 on a request path). The decision on #30 needs it not retried here.

Which Assets pay their own fee moves to `Asset.paysItsOwnNetworkFee()`, which `UnassignedDeposit.paysItsOwnFee` now calls, so both refunds read the same rule.

### The refund request: `RefundRequester`, then the command handler in one transaction

`RefundRequester.requestRefund(exchangeId, reason)`, like `SweepRequester`, works in this order:
1. **Already started.** When the Exchange has left `DEPOSIT_SCREENING_COMPLETED` for a refund Stage, it answers from the record (`refundWait`): the wait when a refund transfer was requested, none otherwise.
2. **No Refund Address.** `commandHandler.stopWithoutRefundAddress` moves the Exchange to `REFUND_ADDRESS_MISSING` with no fee read.
3. **The fee.** For BTC and ETH it reads the estimate outside any transaction.
4. **The request.** `commandHandler.requestRefund(exchangeId, reason, fee)` moves the Exchange to `REFUND_UNAVAILABLE` when the deposit is not greater than the fee (`!deposit.isGreaterThan(fee)`, as #44's return). Otherwise it takes `refundSteps`: the move to `REFUND_TRIGGERED` publishing the Status change, then `recordRefund` publishing `RefundRequested`. This is the same two-step shape as `sweepSteps` and `payoutSteps`, committed together.

`refundUnrequested(exchangeId, reason, cause)` mirrors `sweepUnrequested`:
- it gives the wait when the Exchange has been in `REFUND_TRIGGERED`;
- it changes nothing and gives none outside `DEPOSIT_SCREENING_COMPLETED`;
- otherwise it moves the Exchange to `REFUND_FAILED` with the reason and no transfer, and logs at ERROR.

The Workflow passes the reason (`AMOUNT_OUTSIDE_LIMITS`) to both, so #32 can pass its own.

### Stages, Statuses and `delayed`

The new Stages and the Status each maps to:

| Stage | Status |
| --- | --- |
| `REFUND_TRIGGERED` | Failed |
| `REFUND_FAILED` | Failed |
| `REFUND_UNAVAILABLE` | Failed |
| `REFUND_ADDRESS_MISSING` | Failed |
| `REFUND_COMPLETED` | Refunded |
| `REFUND_POSTING_TRIGGERED` | Refunded |
| `REFUND_POSTING_COMPLETED` | Refunded |
| `REFUND_POSTING_FAILED` | Refunded |

Transitions that publish a Status change:
- from `DEPOSIT_SCREENING_COMPLETED` into each Failed Stage (Confirming to Failed);
- from `REFUND_TRIGGERED` and from `REFUND_FAILED` into `REFUND_COMPLETED` (Failed to Refunded).

`REFUND_TRIGGERED` to `REFUND_FAILED` publishes none. `REFUND_COMPLETED` to `REFUND_POSTING_TRIGGERED` publishes `RefundPostingRequested`.

`isDelayed()` is true for `REFUND_FAILED` and `REFUND_ADDRESS_MISSING`: both wait for an operator, and the Guest is told so. It is false for `REFUND_UNAVAILABLE`, which nobody will move, and for `REFUND_POSTING_FAILED`, since the Guest has the coins (as for `PAYOUT_POSTING_FAILED`). `fitOf` and `depositProgress` list the new Stages as after confirmation.

Status Failed is not final in the code, so the status page keeps polling in `REFUND_UNAVAILABLE`. That is harmless and leaves #31 and #40 free to move these Exchanges.

### What the Exchange keeps

- **`refundReason`** (`RefundReason.AMOUNT_OUTSIDE_LIMITS`) is set by every move into a refund Stage. The Exchange then knows why it is Failed even with no transfer.
- **`refund`** (`RefundTransfer`) is set when a transfer is requested. It holds the reference, amount sent, amount withheld, destination, state, hash and network fee, like `SweepTransfer` plus the withheld amount.
- **Storage.** The reason is a `refund_reason` VARCHAR column and the transfer a `refund` JSON column (`RefundJson`, amounts as decimal strings), added by Flyway `V9__30_add_exchange_refund.sql`.

### Refund wait and Posting

- **The wait.** `EXCHANGE_REFUND_TIMEOUT` (`exchange.refund-timeout`, default `PT2H`, positive) becomes a `RefundTimeout` value, as `SweepTimeout` is.
- **Applying the result.** `applyRefund` returns nothing, as `applySweep` does: the Workflow goes on from the outcome in the signal it applied, and a re-run of the Activity changes nothing once the result is recorded.
- **The Posting.** The refund Posting is its own triplet. Its Posting request maps in `ExchangeEventMapper.toPostingRequest(RefundPostingRequested)` with the description `Refund to the Guest`. Zero figures get no entries. The payout Posting's mapping is not touched.

### Guest API

`ExchangeResponse` gains two fields, added last with the 12- and 13-argument constructors kept for japicmp:
- **`failedReason`** (`FailedReason`: `AMOUNT_OUTSIDE_LIMITS`), present whenever a refund reason is recorded, so in Failed and in Refunded.
- **`refund`** (`RefundResponse(state, amount, transactionHash)`, with `RefundState`):

| Stage | `state` |
| --- | --- |
| `REFUND_ADDRESS_MISSING` | `NO_REFUND_ADDRESS` |
| `REFUND_UNAVAILABLE` | `NOTHING_TO_REFUND` |
| a completed refund transfer | `REFUNDED` |
| any other refund Stage | `REFUNDING` |

The amount is the amount sent once a transfer is requested, and the hash appears once completed. The response never carries the Refund Address.

### Status page

The Failed section reads `failedReason` and `refund.state`. The Refunded section shows the amount and the hash, linked through `explorer-link.ts` by the network of the refund amount's Asset, which is the Asset sent. The fee note states no figure (learnings, #16). The no-Refund-Address case reuses `support-mailto.ts`.

### ADR-0024 amendment

The Consequences paragraph gains "a fresh Estimate before the sweep":
- The Activity that checks the amount received reads the pair's terms from venue-service, as the Estimate does.
- The Activity that requests a BTC or ETH refund reads custody-service's network-fee estimate.
- Both reads have no side effects and must be fresh, since a stale limit or fee would exchange an amount the pair cannot take or send a refund the fee eats.
- Both keep #24's conditions. A failed limits read stops the Exchange in `SWEEP_FAILED`; a failed fee read stops it in `REFUND_FAILED` with no transfer.
- #32's drift check reuses the terms read.

ADR-0008's refinement note, the harness row and `FundingAddressProvider`'s comment ("the one synchronous call") are reworded to match.

## Risks / Trade-offs

- **A quote read now runs before every sweep.** A venue-service outage past the bound stops clear Exchanges in `SWEEP_FAILED` that would earlier have been swept. That is the price of a fresh limit, which the decision chose, and the ADR records it.
- **The limits can move between creation and the deposit.** A deposit equal to the amount the Guest was shown can be refunded if the pair's minimum rose. That is the behaviour story 60 asks for, on fresh terms, and the Guest is told the reason.
- **The fee estimate is not the fee paid.** The gap stays in `NETWORK_FEES`, as the decision accepts. It is visible per Exchange through the refund Posting.
- **Running Workflows at deploy time.** Inserting an Activity before the sweep changes the command sequence for Workflows waiting on a screening decision at deploy time. No such Workflow exists outside tests yet, since nothing is deployed, so no `Workflow.getVersion` branch is added.
