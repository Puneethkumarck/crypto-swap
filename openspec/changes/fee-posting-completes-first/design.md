# Design

## Context

Both aggregates use a set `POSTED_WITH_NO_RETURN_IN_FLIGHT` to decide:
- whether a return (and, for an extra deposit, a close) is accepted;
- whether a drop leads to the reversing Posting.

Both sets contain `RETURN_FEE_POSTING_FAILED`.

- **Extra deposits:**
  - the Workflow carries out the orders and the drop (`dueSteps`);
  - a fee retry exists (`retried`, `RETURN_FEE_POSTING_FAILED → RETURN_FEE_POSTING_TRIGGERED`, under `…:FEE:{attempt}:{n}` by the record's existing numbering).
- **Unassigned deposits:**
  - event handlers drive everything;
  - #121 and #173 added the operator's Posting retry for the deposit, return and drop Postings, numbered by `PostingRetry` rows.

## Goals / Non-Goals

**Goals:**
- No path leaves a fee custody paid unposted.
- Every dropped unassigned deposit that was posted, and whose coins did not leave in a return, reaches its drop Posting.

**Non-Goals:**
- Closing an unassigned deposit. It has no close; #39's close is for extra deposits only.
- A drop after a return went out. It stays as it is: logged, with no Posting.

## Decisions

1. **Remove `RETURN_FEE_POSTING_FAILED` from `POSTED_WITH_NO_RETURN_IN_FLIGHT` on both aggregates, and remove its transitions to `RETURN_TRIGGERED`, `DROP_POSTING_TRIGGERED` and `CLOSED`.** The guards and the state machine then agree. A missed guard fails at the state machine instead of skipping the fee.
2. **`RetriedPosting.FEE` names the return attempt, as `RETURN` does.**
   - `PostingRetry`'s guard becomes "only `RETURN` and `FEE` name an attempt".
   - `returnFeePostingReference()` goes through `numbered(...)` with `FEE` and the attempt.
   - `postingRetried` offers `RETURN_FEE_POSTING_FAILED` and moves to `RETURN_FEE_POSTING_TRIGGERED`, whose existing transition action is replaced by the retry transition's `returnFeePostingRequest`.
3. **The unassigned drop follows the extra deposit's rule.**
   - `dropSteps`: in a state of `POSTED_WITH_NO_RETURN_IN_FLIGHT`, record the drop, then request the drop Posting; anywhere else, only record it.
   - When the record later reaches such a state with the drop recorded, the drop Posting follows in the same change:
     - `postedSteps`: a `POSTED` fee Posting is followed by the drop Posting, as a `POSTED` deposit Posting already is;
     - `returnFailedSteps`: a failed return with no fee is followed by the drop Posting; one with a fee goes to its fee Posting, and the drop follows that.
   - Two transitions are added: `RETURN_FAILED → DROP_POSTING_TRIGGERED` and `RETURN_FEE_POSTING_COMPLETED → DROP_POSTING_TRIGGERED`.
4. **Extra deposits need no new step.**
   - `dueSteps` already requests the reversing Posting for a dropped record in a posted state.
   - With `RETURN_FEE_POSTING_FAILED` out of the set, a drop there is recorded only.
   - The operator's existing retry posts the fee, and the next `dueSteps` sees `RETURN_FEE_POSTING_COMPLETED` and requests the reversal.
   - No ExtraDeposit Workflow code changes, so no history needs recording (ADR-0030).

## Risks / Trade-offs

- **[A record already in `RETURN_FEE_POSTING_FAILED` with a pending return or close order]** → Not reachable for a close or return accepted after this change. An extra-deposit order accepted before the deploy and still pending is marked carried out by `carryOut` with no change of state, and so is dropped: its operator action stays recorded, and the operator orders it again once the retried fee is posted. No environment is deployed (README), so no such record exists.
- **[A deposit dropped before the deploy]** → An unassigned deposit dropped in `RETURN_FAILED` or `RETURN_FEE_POSTING_COMPLETED` under the old rules recorded the drop with no reversal, and nothing requests it later. No environment is deployed (README), so no such record exists and no backfill is added.
- **[Rollback]** The previous image cannot read a `FEE` retry row. Before a rollback, check that `exchange_unassigned_deposit_posting_retry` has no row with `posting = 'FEE'`.
