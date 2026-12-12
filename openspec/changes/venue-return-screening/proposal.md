# Proposal

## Why

#201 screens the Refund Address again before the Exchange's own refunds, but the return from the Venue (#40) still withdraws to the address on file without a fresh screening. That return can come days after the address was given, and sanctions lists change in between. #193 asks that every send to the Refund Address is screened afresh and fails closed. This slice (#202) covers the Venue return, reusing the screening topics, Stages and stop that #201 added.

## What Changes

- Before the return from the Venue is requested, an Activity moves the Exchange to `REFUND_SCREENING_TRIGGERED` and publishes an address screening request under the next `{exchangeId}:REFUND_SCREENING_TRIGGERED:{n}`, as #201 does for a refund. This applies to the return an operator orders from `VENUE_ORDER_FAILED`, and to the return that waited in `VENUE_RETURN_ADDRESS_MISSING` once an operator gives an address or releases a held one.
- A proceed for the current reference and the address on file moves the Exchange through `REFUND_SCREENING_COMPLETED` to `VENUE_RETURN_TRIGGERED`, and publishes the withdrawal in the same Activity. No custody fee estimate is read, because the Venue takes its own fee from the amount.
- Any other decision, or the screening timeout, stops the Exchange in `REFUND_SCREENING_FAILED` for an operator, logged at ERROR. Nothing is withdrawn, so the coins stay at the Venue. A late decision for the current reference is still applied. An operator's `RETRY` screens again under the next number, and an operator's new Refund Address is screened in turn.
- The retry of a failed return, which withdraws under a new reference (`…:VENUE_RETURN_TRIGGERED:{n}`), screens first and sends to the address on file once screening proceeds. A retry after the return's timeout keeps its reference and is not screened, because it repeats the same withdrawal.
- The Workflow change is behind `Workflow.getVersion("venue-return-screening", DEFAULT_VERSION, 1)`. The recorded histories replay, and new histories are recorded: a return screened and sent, and a return stopped by a refusal.
- ADR-0024's #201 refinement gains the return from the Venue.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `refund-screening`: the screening also runs before the return from the Venue and before the retry of a failed return.
- `exchange-operator-recovery`: the return, its retry after a failure, and the operator's address for a waiting return all go through the screening first.

## Impact

- exchange-service only:
  - the `Exchange` aggregate (new transitions into and out of the screening Stages);
  - the command handler (a new request method; the decision and retry methods learn the Venue return);
  - `RefundScreeningActivities` gains one method; the Workflow gains a version branch in `returnFromTheVenue`;
  - tests, recorded histories, business tests, ADR-0024 and the `harness.md` row.
- No new Stage, topic, column or contract: compliance-service is untouched.
- The change gates a withdrawal to a Guest, so the pull request waits for a human (step 8.3).
