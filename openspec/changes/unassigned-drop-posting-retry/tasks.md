# Tasks

## 1. Domain

- [x] 1.1 Add `RetriedPosting.DROP` and extend `PostingRetry`'s guard so only `RETURN` names a return attempt. Verify with `PostingRetryTest` cases for a drop retry with and without an attempt
- [x] 1.2 Add the transition `DROP_POSTING_FAILED → DROP_POSTING_TRIGGERED` (action `dropPostingRequest`), offer it in `postingRetried`, and number `dropPostingReference()` through `numbered(...)`. Verify with `UnassignedDepositTest` cases:
  - a drop retry, with its published request compared whole (`…:DEPOSIT_DROPPED:2`);
  - a drop retry refused again, then retried under `…:3`;
  - a deposit retry followed by a drop retry giving `…:DEPOSIT_DROPPED:2`;
  - `awaitedReference()` naming the numbered drop reference;
  - `DROP_POSTING_FAILED` removed from the not-offered statuses
- [x] 1.3 Add the new transition to the state machine's transition-table test, and verify it passes
- [x] 1.4 Add `UnassignedDepositPostedHandlerTest` cases: `POSTED` for the retried drop reference completes the drop; a refusal of the earlier drop reference after a retry changes nothing. Verify they pass

## 2. Persistence and route

- [x] 2.1 Extend the round trip in `UnassignedDepositRepositoryAdapterIntegrationTest` with a deposit holding a drop retry, and verify it passes
- [x] 2.2 In `UnassignedDepositControllerIntegrationTest`, add a 200 case from `DROP_POSTING_FAILED` with the published request and the recorded action, and remove `DROP_POSTING_FAILED` from the 409 statuses. Verify the class passes

## 3. Business test and docs

- [x] 3.1 Add `UnassignedDepositBusinessTest.shouldRetryARefusedDropPostingToItsRecord`: drop, `REFUSED`, the retry, `POSTED` for `…:DEPOSIT_DROPPED:2`, the deposit in `DROP_POSTING_COMPLETED` and one `RETRY_UNASSIGNED_POSTING` in the trail. Verify it passes with `--tests`
- [x] 3.2 Update the unassigned-deposit paragraph of `docs/agents/harness.md` (or the docs that name the offered statuses) to say the retry covers `DROP_POSTING_FAILED`, and verify with `grep`
