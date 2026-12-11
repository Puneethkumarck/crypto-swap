# Proposal

## Why

A failed return's network fee is posted as `…:FEE:{attempt}` on an extra deposit and `…:RETURN_FEE_POSTING_TRIGGERED:{attempt}` on an unassigned deposit. When ledger-service refuses that Posting, the record sits in `RETURN_FEE_POSTING_FAILED`, which counts as posted with no return in flight. From there, a drop, a new return or a close moves the record on, and the fee custody-service paid is never posted. An unassigned deposit has no fee retry at all. An unassigned deposit dropped in any state but `DEPOSIT_POSTING_COMPLETED` gets no drop Posting and no action, so it is stuck (#180).

## What Changes

Decided on #180, 2026-12-11.

- **The fee Posting completes first.** `RETURN_FEE_POSTING_FAILED` no longer counts as posted with no return in flight, on both kinds:
  - a return order is refused with 409 until the fee Posting completes, and so is a close on an extra deposit;
  - the transitions from `RETURN_FEE_POSTING_FAILED` to `RETURN_TRIGGERED`, `DROP_POSTING_TRIGGERED` and `CLOSED` are removed;
  - only the fee retry leaves it.
- **An unassigned deposit gets a fee retry.** `POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` is offered from `RETURN_FEE_POSTING_FAILED`. It sends the fee Posting rebuilt from the deposit under `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}:{n+1}`, and records `RETRY_UNASSIGNED_POSTING` (the #121 route and action).
- **A drop waits for the fee.** A drop on a record whose fee Posting was refused or is in flight is recorded, and the fee retry stays available. The drop Posting is requested once the fee Posting is recorded. This applies to both kinds; an extra deposit already does it once the fee completes.
- **An unassigned deposit dropped in any posted state with no return gone out gets its drop Posting.** These are the states:
  - `DEPOSIT_POSTING_COMPLETED`;
  - `RETURN_FAILED` with no fee;
  - `RETURN_FEE_POSTING_COMPLETED`;
  - later, once a return in flight fails, or a fee Posting in flight or retried is recorded.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `unassigned-deposits`: the drop's mirror Posting, the failed return's fee, the operator's retry and its numbered references, and business tests of a refused fee Posting.
- `extra-deposits`: a refused fee Posting holds back a return, a close and a drop's reversing Posting until it is recorded.

## Impact

- **exchange-service only.**
  - `UnassignedDeposit`:
    - the set of posted states;
    - two transitions removed and three added;
    - `RetriedPosting.FEE`;
    - the drop, fee and return-failure steps.
  - `ExtraDeposit`: the set of posted states, and three transitions removed.
- No migration: `FEE` fits the retry table's `posting` column, which has no check on its values.
- No route, error code or action type is added.
- No funds move. The change adds Ledger records and only refuses returns it accepted before, so the pull request does not wait for a human under step 8.3.
