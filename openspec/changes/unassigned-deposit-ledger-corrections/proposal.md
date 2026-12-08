## Why

#44 left two Ledger gaps for unassigned deposits, each now only logged at ERROR for an operator (#120):

- A deposit custody-service reports dropped after its Posting keeps that Posting (`DEBIT CUSTODY / CREDIT OWED_TO_UNKNOWN_SENDERS`), although the coins may never have arrived.
- A return that failed after it was sent paid a network fee that the Ledger never records.

The maintainer decided both on 2026-12-04 (issue #120, "Decisions").

## What Changes

**A late drop is reversed by a mirror Posting.** It applies when the deposit's Posting is recorded and no return has been asked for yet.
- exchange-service publishes a mirror Posting, `DEBIT OWED_TO_UNKNOWN_SENDERS / CREDIT CUSTODY`, for the deposit's full amount, with the reference `{key}:DEPOSIT_DROPPED`. The deposit moves to `DROP_POSTING_TRIGGERED`, then to `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED` (logged at ERROR).
- The original Posting is never changed.
- A drop that arrives while the deposit's own Posting is still waiting for its result is reversed once that Posting is `POSTED`.
- A drop after a return was asked for stays ERROR-only, as today.

**A failed return's network fee is posted.** When custody-service reports a return `FAILED` with a network fee, the deposit moves on to `RETURN_FEE_POSTING_TRIGGERED` and exchange-service publishes `DEBIT NETWORK_FEES / CREDIT CUSTODY` for that fee, with the reference `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}`.
- `POSTED` and `REFUSED` end it as `RETURN_FEE_POSTING_COMPLETED` or `RETURN_FEE_POSTING_FAILED` (logged at ERROR).
- An operator can return the deposit again from either.

**`UnassignedDepositStatus` in `exchange-service-api` gains the three `DROP_POSTING_*` and the three `RETURN_FEE_POSTING_*` values.**

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `unassigned-deposits`:
  - A drop after the deposit's Posting is reversed in the Ledger.
  - A failed return's fee is posted.
  - The Posting-result handling covers both new Postings.

## Impact

- **exchange-service**:
  - the `UnassignedDeposit` aggregate, with new statuses, transitions and Posting requests;
  - `UnassignedDepositDroppedHandler`, `UnassignedDepositPostedHandler` and `UnassignedDepositReturnSettledHandler`;
  - the `-api` enum `UnassignedDepositStatus`;
  - unit, integration and business tests.
- **No migration.** The status columns are `VARCHAR(32)`, and the longest new status, `RETURN_FEE_POSTING_COMPLETED` (28 characters), fits.
- **No change to ledger-service or custody-service.** Both Postings balance per Asset and use existing accounts.
