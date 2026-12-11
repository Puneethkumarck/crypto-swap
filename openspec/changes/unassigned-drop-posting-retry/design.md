# Design

## Context

#121 built the operator retry of a refused unassigned-deposit Posting:
- `UnassignedDeposit.postingRetried` records a `PostingRetry` and moves the deposit back to the Posting's `*_TRIGGERED` status;
- the transition action rebuilds the request;
- `numbered(...)` counts the earlier retries of that Posting to number the reference.

`DROP_POSTING_FAILED` is reached only by a refused mirror Posting (`dropPosted(REFUSED)`). Its request comes from `dropPostingRequest`, which debits `OWED_TO_UNKNOWN_SENDERS` and credits `CUSTODY` with the deposit's amount, under `{key}:DEPOSIT_DROPPED`.

## Goals / Non-Goals

**Goals:** give `DROP_POSTING_FAILED` the same retry, through the same route, audit action and idempotency.

**Non-Goals:**
- A new route or action type. The route already names a deposit, and the action's subject is the deposit.
- Returning a dropped deposit. That is refused today and stays refused.

## Decisions

1. **`RetriedPosting.DROP`, with no return attempt.** `PostingRetry`'s guard is extended: only `RETURN` names an attempt. Each deposit is dropped at most once, so no attempt is needed to tell drop retries apart.
2. **The transition `DROP_POSTING_FAILED → DROP_POSTING_TRIGGERED` reuses `dropPostingRequest`.** The entries are therefore rebuilt by the current code, and `postingRetried` picks the next status from the retried Posting.
3. **`dropPostingReference()` goes through `numbered(...)`.** `awaitedReference()` reads it, so a redelivered refusal of the earlier reference changes nothing, as for #121's retries.
4. **No migration.** The `posting` column holds the enum's name in 16 characters with no check constraint, and `DROP` fits. The rollback note of #121 applies: the previous image does not know `DROP` and fails to read such a row, so roll back only while no deposit holds a drop retry.

## Risks / Trade-offs

- **[A rollback finds a `DROP` retry]** → The previous image cannot map the row. Before a rollback, check that `exchange_unassigned_deposit_posting_retry` has no row with `posting = 'DROP'`.
- **[An operator retries before the code is fixed]** → Refused again, back to `DROP_POSTING_FAILED` with an ERROR. The next retry takes `…:3`.
