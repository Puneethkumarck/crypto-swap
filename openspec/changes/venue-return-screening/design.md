# Design

## Context

#201 added the refund screening: the Stages `REFUND_SCREENING_TRIGGERED`, `_COMPLETED` and `_FAILED`, the `refundScreening` record on the Exchange (number, reference, address, state), the `addressScreened` signal, and `RefundScreeningActivities` (`requestRefundScreening`, `applyRefundScreening`, `refundScreeningTimedOut`). `ExchangeWorkflowImpl.screenAndRequestRefund` runs the wait: decision, timeout, an operator's order, or a new address (`refundAddresses`).

The return from the Venue (#40) is outside it. `ExchangeWorkflowImpl.returnFromTheVenue` calls `ReturnActivities.requestVenueReturn`, whose handler applies `Exchange.venueReturnSteps`: from `VENUE_ORDER_FAILED` (an operator's `RETURN`) or `VENUE_RETURN_ADDRESS_MISSING` (an address given, or a `RETURN` releasing a held one) to `VENUE_RETURN_TRIGGERED` with the withdrawal recorded. The retry of a failed return (`venueReturnRetrySteps`) resends to the address the first attempt used.

## Goals / Non-Goals

**Goals**

- The return and its retry after a failure screen first, failing closed, with #201's Stages, record and stop.
- Old histories replay; new ones cover the screened return.

**Non-Goals**

- The extra-deposit refunds (#203).
- New Stages. The issue reuses #201's stop. A screening Stage reads Refund Pending, which is true of a waiting return as well (`VENUE_RETURN_ADDRESS_MISSING` reads Refund Pending too).

## Decisions

### Telling a return from a refund: the coins are at the Venue

The screening Stages and record are shared, so the decision and retry steps must know which send follows. `refundReason` cannot say, because `EXCHANGE_FAILED` is also the reason of the custody refund after `SWEEP_FAILED`. The discriminator is `Exchange.returnsFromTheVenue()`: the sweep completed. Once the sweep completed the deposit is at the Venue, and the only send to the Refund Address is the return. Before it, the coins are at the Deposit Address or in the holding wallet, and the send is a refund. No field is added to `RefundScreening`, so rows #201 wrote still read.

*Alternative:* a `kind` on `RefundScreening`. It would need a default for rows already written and says nothing the sweep does not.

### The aggregate

- **Transitions** (exchange-workflow's table):
  - `VENUE_ORDER_FAILED` → `REFUND_SCREENING_TRIGGERED` (`statusChanged`: Exchanging to Refund Pending);
  - `VENUE_RETURN_ADDRESS_MISSING` → `REFUND_SCREENING_TRIGGERED` (no action: Refund Pending both);
  - `VENUE_RETURN_FAILED` → `REFUND_SCREENING_TRIGGERED` (`statusChanged`: Failed to Refund Pending), for the retry;
  - `REFUND_SCREENING_COMPLETED` → `VENUE_RETURN_TRIGGERED` (`statusChanged`: Refund Pending to Failed, as the return reads today).
- **`venueReturnScreeningSteps(clock)`** mirrors `venueReturnSteps`: it releases a held address the same way. With an address on file it applies `REFUND_SCREENING_TRIGGERED` (reason `EXCHANGE_FAILED`) and `recordRefundScreening` instead of `VENUE_RETURN_TRIGGERED` and `recordVenueReturn`. Without one it goes to `VENUE_RETURN_ADDRESS_MISSING` as before. It carries out an open `RETURN` order as before.
- **The decision** (`refundScreeningDecisionSteps`): on a proceed with `returnsFromTheVenue()`, it applies `REFUND_SCREENING_COMPLETED`, then `VENUE_RETURN_TRIGGERED`, then either `recordVenueReturn` (no return yet) or `recordResentVenueReturn` (a failed return: attempt + 1, reference `…:VENUE_RETURN_TRIGGERED:{attempt+1}`, the same amount, to the Refund Address on file, which is the one screened). The fee argument is ignored. A non-proceed and the timeout are unchanged.
- **Retry**: `screensVenueReturnRetry()` is true when a refund screening is on record and the return failed. Then `venueReturnRetrySteps` takes `nextRefundScreeningSteps` instead of resending, and `restartsOnRetry` answers true in `VENUE_RETURN_FAILED`, as #201 did for `REFUND_FAILED`. Only a screened Workflow has a screening on record, so an old Workflow keeps its old retry. A timed-out return (state `REQUESTED`) is retried under its reference with no screening.
- **The operator's address in `REFUND_SCREENING_FAILED`** is already admitted and signalled (#201). The next request screens it under the next number, because the address on file no longer matches the screening.

### The handler and Activities

- `ExchangeCommandHandler.requestVenueReturnScreening(exchangeId)` returns `RefundScreeningStart`:
  - `SCREENING` with the screening's wait when one is awaited for the address on file (run twice), or after it requested one (from `VENUE_ORDER_FAILED`, `VENUE_RETURN_ADDRESS_MISSING`, or `REFUND_SCREENING_FAILED` with a new address on file);
  - `REFUND_REQUESTED` with the return's wait (`payoutTimeout`) when the return is already requested;
  - `NONE` when the Exchange waits for an address.

  It does not call `requireCoinsAtTheirSource`, which is for coins at the Deposit Address.
- `applyRefundScreening` keeps its signature. `endOf` answers the return's wait when `returnsFromTheVenue()`. `RefundRequester.applyRefundScreening` reads no fee for a return.
- `carryOutRecovery` / `restartedOnRetry` answer `RESTART` for the screened retry of a failed return, run once or twice.
- `RefundScreeningActivities` gains `requestVenueReturnScreening(exchangeId)`. Its registered type is `RefundScreeningRequestVenueReturnScreening`, which is unique. The other methods are reused unchanged, so #201's recorded histories still deserialize.

### The Workflow: a version branch in `returnFromTheVenue`

`returnFromTheVenue` checks `Workflow.getVersion("venue-return-screening", DEFAULT_VERSION, 1)` once and caches it, as `requestRefund` does. At `DEFAULT_VERSION` it runs today's code. At version 1 it loops:

1. Get the return's wait through the screening loop, which `screenAndRequestRefund` shares. The loop is parameterised by what it sends:
   - for the return, its start is `requestVenueReturnScreening`;
   - it applies a decision with the plain Activity options. A return reads no fee, so there is no bounded fee read and no `refundUnrequested` fallback.

   `NONE` means no address: wait for a new address (`refundAddresses`) or an order, and ask again.
2. Wait for the return's result as today (`untilApplied` on `VENUE_RETURN_FAILED`). A `RESTART` from a retried failed return goes back to 1; anything else goes on to the Posting.

`refundAddresses` (a counter) replaces the `refundAddressGiven` boolean in the new branch, so a second address after a refusal wakes the loop.

## Risks / Trade-offs

- **[A return now waits for compliance-service]** → fail-closed by the user's decision; the timeout brings an operator, who retries.
- **[Existing tests that reach a return now wait for a decision]** → `ExchangeWorkflowImplTest`'s `screenEveryRefundAddressClear()` stubs the new start Activity too. Business tests that reach a return play `publishRefundAddressCleared`. The recorder's return scenarios do the same. Grep `requestVenueReturn`, `VENUE_RETURN_TRIGGERED` and `stubWithdraw` in tests.
- **[Status timeline]** → a return reads Refund Pending during its screening, then Failed as before. The status notification timelines in the return business tests gain that step.
- **[`returnsFromTheVenue` misread]** → a domain test per send path asserts which transfer follows a proceed.

## Migration Plan

- No schema or topic change. Rollback: roll forward, since new Workflows hold the version marker.
