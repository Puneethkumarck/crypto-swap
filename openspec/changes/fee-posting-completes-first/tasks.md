# Tasks

## 1. Unassigned deposit

- [ ] 1.1 Add `RetriedPosting.FEE`, naming a return attempt as `RETURN` does. Verify with `PostingRetryTest` cases for a fee retry with and without an attempt
- [ ] 1.2 Remove `RETURN_FEE_POSTING_FAILED` from `POSTED_WITH_NO_RETURN_IN_FLIGHT` and its transition to `RETURN_TRIGGERED`. Add `RETURN_FEE_POSTING_FAILED → RETURN_FEE_POSTING_TRIGGERED`, offer it in `postingRetried`, and number `returnFeePostingReference()` through `numbered(...)`. Verify with `UnassignedDepositTest`:
  - a fee retry, its published request compared whole (`…:RETURN_FEE_POSTING_TRIGGERED:1:2`);
  - a return refused in `RETURN_FEE_POSTING_FAILED`;
  - a return accepted once the retried fee is posted;
  - `awaitedReference()` naming the numbered fee reference;
  - the status removed from the not-offered list
- [ ] 1.3 Request the drop Posting from every posted state with no return gone out. Add `RETURN_FAILED → DROP_POSTING_TRIGGERED` and `RETURN_FEE_POSTING_COMPLETED → DROP_POSTING_TRIGGERED`. Extend `dropSteps`, `postedSteps` (fee `POSTED` with a drop recorded) and `returnFailedSteps` (no fee, drop recorded). Verify with `UnassignedDepositTest` cases for each scenario of "A drop after the deposit's Posting is reversed by a mirror Posting", and the transition-table test
- [ ] 1.4 Add `UnassignedDepositPostedHandlerTest`, `UnassignedDepositDroppedHandlerTest` and `UnassignedDepositReturnSettledHandlerTest` cases for:
  - a fee Posting `POSTED` after a drop, publishing the mirror Posting;
  - a drop in `RETURN_FAILED`;
  - a failed return with no fee after a drop.

  Verify they pass
- [ ] 1.5 In `UnassignedDepositControllerIntegrationTest`, add a 200 fee retry with its request and action, refuse a return in `RETURN_FEE_POSTING_FAILED` with 409 `CSW-EXC-0024`, and update the status lists. In `UnassignedDepositRepositoryAdapterIntegrationTest`, round-trip a fee retry. Verify both classes pass

## 2. Extra deposit

- [ ] 2.1 Remove `RETURN_FEE_POSTING_FAILED` from `POSTED_WITH_NO_RETURN_IN_FLIGHT`, and remove its transitions to `RETURN_TRIGGERED`, `DROP_POSTING_TRIGGERED` and `CLOSED`. Verify with `ExtraDepositTest` cases:
  - return and close refused;
  - a retry still offered after a drop;
  - a drop recorded with no reversal;
  - the reversal requested by `dueSteps` once the retried fee is posted;
  - the transition table
- [ ] 2.2 Update the extra-deposit controller integration tests' accepted and refused statuses for return and close, and verify the class passes

## 3. Business tests and docs

- [ ] 3.1 Add to `UnassignedDepositBusinessTest`:
  - `shouldRetryARefusedFeePostingBeforeReturningAgain`;
  - `shouldReverseADepositDroppedWhileItsFeePostingIsRefusedOnceTheFeeIsPosted`.

  Verify with `--tests`
- [ ] 3.2 Add an extra-deposit business test of a drop while the fee Posting is refused, retried to the reversal, and verify with `--tests`
- [ ] 3.3 Update the unassigned- and extra-deposit paragraphs of `docs/agents/harness.md` where they name the retry's statuses, the fee or the drop, and verify with `grep`
