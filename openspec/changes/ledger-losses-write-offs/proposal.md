# Proposal

## Why

Coins we lose have nowhere to go in the Ledger: a drop after a return went out (#188, split from #181) and the shortfall of a converted deposit's return (#166) are only logged today. The owner decided on 2026-12-11 (#181, #166) that losses are written off to a new `LOSSES` account, and only after an operator approves each one (#186; #39 decisions B and E left the account to the owner). This issue builds the account and the approval so #188 and #166 can raise write-offs.

## What Changes

- ledger-service gains a ninth account, `LOSSES` (normal side debit), in its domain and in `ledger-service-api`'s `Account`. A Posting may debit or credit it like any other account.
- exchange-service gains a write-off record, kept apart from the Exchange and the unassigned deposit: a standard aggregate with statuses `PENDING`, `POSTING_TRIGGERED`, `POSTING_COMPLETED`, `POSTING_FAILED` and `REJECTED`. It holds the subject (an Exchange ID, a Deposit Address, or both), the Asset and amount, the reason, its origin (unique, so a repeated cause records one write-off) and the Posting it will make (`LOSSES` debit, another account credit).
- A domain command records a pending write-off and logs it at ERROR. Nothing in this change calls it; #188 and #166 will.
- Ops Console routes:
  - `GET /ops/v1/write-offs` lists write-offs, newest first, paged, over a database view.
  - `POST /ops/v1/write-offs/{writeOffId}/approval` approves a pending write-off. This publishes its Posting request under the fixed reference `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`, so a repeated approval posts once.
  - `POST /ops/v1/write-offs/{writeOffId}/rejection` rejects a pending write-off. Nothing is posted, and a rejected write-off can't be approved afterwards.
  - `POST /ops/v1/write-offs/{writeOffId}/posting-retry` retries a refused Posting under the next numbered reference (`…:2`, `…:3`; the #121 rule).
  - Each route takes an operator's `Idempotency-Key` and a reason. Each records an operator action (`APPROVE_WRITE_OFF`, `REJECT_WRITE_OFF`, `RETRY_WRITE_OFF_POSTING`) under the new subject type `WRITE_OFF`, in the transaction of the change (ADR-0026).
- ledger-service's Posting results for a write-off's reference are routed to the write-off, whichever key they carry.
- Both of exchange-service's `LedgerAccount` enums gain `LOSSES`, so the Ops view of an Exchange's Postings can show a write-off.
- A new ADR-0031 records what `LOSSES` is for and that a person approves each entry. `CONTEXT.md` names `LOSSES` and the write-off.

## Capabilities

### New Capabilities
- `write-offs`: pending write-offs, operator approval, rejection and Posting retry, the Ops list, and Posting results for write-offs in exchange-service.

### Modified Capabilities
- `ledger-postings`: the Ledger has nine accounts, `LOSSES` among them.
- `operator-audit-trail`: write-off approvals, rejections and retries are read back under subject type `WRITE_OFF`.

## Impact

- ledger-service: `Account` (domain and `-api`), its tests and fixtures, and a business test of a Posting to `LOSSES`. No migration is needed, since the account is stored as `VARCHAR(32)`. japicmp sees an added enum constant, a compatible change.
- exchange-service:
  - a new `domain.writeoff` package;
  - migration `V27__186_add_exchange_write_off.sql` (the table, its order table and a view);
  - `PostingResultConsumer` routing, the Ops controller, error codes `CSW-EXC-0046` and `CSW-EXC-0047`, and `RouteAdmissionIntegrationTest`;
  - `OperatorActionType` and `SubjectType`, and `LedgerAccount` in the domain and in `exchange-service-api`.
- Docs: ADR-0031, `CONTEXT.md`, the ledger-service and exchange-service rows of `docs/agents/harness.md`.
- Tests: no exchange-service business test, as decided on 2026-12-12; #188 carries the end-to-end one. An exchange-service integration test covers approve, post, retry after a refusal and reject through the Ops routes, against a write-off it inserts.
- The pull request changes `ledger-service/`, so it waits for a human at merge.
