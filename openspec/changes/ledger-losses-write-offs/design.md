# Design

## Context

Two later issues lose coins: #188 (a drop after a return went out) and #166 (the shortfall of a converted deposit's return). The owner decided on 2026-12-11 (#181, #166) that a loss is written off to a new Ledger account, `LOSSES`, and only once an operator approves it. On 2026-12-12 (#186) the owner added that an operator can reject a write-off, and that this change has no exchange-service business test.

Today:
- ledger-service's `Account` has eight constants, stored as `VARCHAR(32)`, so a new constant needs no migration.
- exchange-service routes a `PostingProcessedEvent` by key. One with an Exchange ID goes to `DepositPostedHandler` (extra deposits, then the Exchange Workflow). One with only a Deposit Address goes to `UnassignedDepositPostedHandler`.
- The unassigned deposit (#44, #121, #173) is the model for a state machine with no Workflow. It requests Postings through the outbox, applies results in an event handler, numbers retries, and has keyed Ops orders and a list view.

## Goals / Non-Goals

**Goals:**
- `LOSSES` in ledger-service and in every enum that mirrors its accounts.
- A write-off aggregate with a domain command to record one, Ops routes to approve, reject, retry and list, and result routing.
- ADR-0031, and the `CONTEXT.md` and `harness.md` updates.

**Non-Goals:**
- Raising a write-off from any event. #188 and #166 do that, and call the command added here.
- An exchange-service business test, as decided on 2026-12-12; #188 carries it.
- A second approver or amount thresholds (#186's addendum: not proposed).
- A timeout on the write-off's Posting. Like the unassigned deposit, the write-off has no Workflow and no timer (#44). A Posting that never answers stays `POSTING_TRIGGERED`, visible in the list.

## Decisions

### 1. `LOSSES` is a debit-normal account of its own kind
`Account.LOSSES(Counts.WHAT_WE_LOSE)`, with `WHAT_WE_LOSE` on `Side.DEBIT`. A loss reduces equity, as a fee we pay does, but it is not a fee, so it gets its own `Counts` name rather than borrowing `WHAT_WE_PAY`. The `ledger-service-api` `Account` and both exchange-service `LedgerAccount` enums gain `LOSSES` last. MapStruct maps them by name, and adding an enum constant is a compatible change for japicmp.

### 2. The write-off is its own aggregate in `domain.writeoff`
`WriteOff` is a standard aggregate (learnings: "a record that publishes an event is a standard aggregate"). It has:
- an internal time-ordered `id` and a random `publicId`;
- `version`, nullable `exchangeId` and `depositAddress`;
- `amount` (`CryptoAmount`), `creditedAccount`, `reason` and `origin`;
- `orders` (the operator orders) and `statusHistory`.

Transitions, in a static `StateMachine` table with a `WriteOffStateMachineException`:

| From | To | Action |
| --- | --- | --- |
| `PENDING` | `POSTING_TRIGGERED` | publishes `WriteOffPostingRequested` |
| `PENDING` | `REJECTED` | none |
| `POSTING_TRIGGERED` | `POSTING_COMPLETED`, `POSTING_FAILED` | none |
| `POSTING_FAILED` | `POSTING_TRIGGERED` | publishes `WriteOffPostingRequested` |

Each method returns a `WriteOffChangeResult(writeOff, event)`. A chain of changes goes through `WriteOffStateUpdater`, although each path today is one step; this is kept for symmetry with `UnassignedDepositStateUpdater`.

Its Posting is always two entries: `LOSSES` debit of `amount`, and `creditedAccount` credit of `amount`. Storing the credited account, not a free list of entries, makes the guards simple and the Posting always balanced:
- the amount is positive and within its Asset's decimals (`CryptoAmount` enforces the decimals);
- the credited account is not `LOSSES`;
- there is an Exchange ID or a Deposit Address.

A retry therefore re-sends entries ledger-service can accept. The only refusals left are a ledger-service fault or a rule change, which is what the retry is for. The list shows the entries, derived from the record.

Alternatives considered:
- **Postings on the Exchange or the unassigned deposit:** rejected. A write-off has two kinds of owner, and the Exchange's Stages and Workflow have no place for an operator decision taken long after the Exchange ended.

### 3. Recording a write-off: `WriteOffCommandHandler.record(RecordWriteOff)`
`RecordWriteOff(origin, exchangeId, depositAddress, amount, creditedAccount, reason)` is the entry point #188 and #166 will call.

The handler first looks the write-off up by origin. If one exists, it returns it and logs at INFO. Otherwise it saves a new `PENDING` write-off and logs at ERROR: ID, Exchange ID, Deposit Address, Asset, amount and origin (no operator, since the system records it).

`origin` is unique in the table (`uq_exchange_write_off_origin`). If two recordings race, the insert of the second fails. That surfaces as an exception, so the caller's delivery is retried and then finds the first.

Recording publishes nothing.

### 4. Posting references and routing
- **First request:** reference `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED`, unchanged on a replayed approval, so a repeated approval posts once.
- **n-th retry:** `{writeOffId}:WRITE_OFF_POSTING_TRIGGERED:{n+1}`, counted from the `RETRY` orders (the #121 rule).
- **`awaitedReference()`:** names the current number while in `POSTING_TRIGGERED`, and nothing in any other state.

The request carries the write-off's Exchange ID and Deposit Address, each when it has one, so ledger-service accepts it and the Ops view of an Exchange's Postings shows it. The outbox keys it by the Exchange ID, or by the Deposit Address when there is none (ADR-0014).

`PostingResultConsumer` checks first for `WriteOff.isPostingReference(reference)`, matched with `^[0-9a-f-]{36}:WRITE_OFF_POSTING_TRIGGERED(:[1-9][0-9]*)?$`, before it looks at the key. A match goes to `WriteOffPostedHandler` as `WriteOffPosted(writeOffId, exchangeId, depositAddress, reference, outcome)`. No other reference contains `WRITE_OFF_POSTING_TRIGGERED`, so no Exchange or unassigned-deposit result is diverted.

`WriteOffPostedHandler` (`@Transactional`):
- It locks the write-off by public ID. The write-off must exist, and the result's Exchange ID and Deposit Address must equal the write-off's; otherwise it throws `WriteOffNotFoundException`, which is not retryable and dead-letters.
- It applies the result only when the reference is the awaited one, and otherwise logs INFO and changes nothing.
- It logs a refusal at ERROR.

### 5. Ops routes and orders
`WriteOffController` under `/ops/v1/write-offs`:
- `GET` takes `page` and `size` through `ListWriteOffsQuery` (max page `Integer.MAX_VALUE / 100`).
- `POST /{writeOffId}/approval`, `/rejection` and `/posting-retry` each take `@OperatorIdempotencyKeyHeader String` and `WriteOffOrderRequest(reason)`: `@NotBlank`, `@Size(max = 255)` and `@Pattern("\\P{Cs}*")`.

Each order becomes `WriteOffOrder(idempotencyKey, action, reason, operator)`, with `action` being `APPROVE`, `REJECT` or `RETRY`. Orders are kept in `exchange_write_off_order`, unique on (write-off, key).

`WriteOffCommandHandler.approve`, `reject` and `retryPosting` each run in one transaction:
1. `getAndLock(publicId)`, or 404 `CSW-EXC-0046` (`WriteOffNotFoundException`).
2. If `isReplayOf(order)`, answer the write-off as it stands. The same key with another action or reason is 422 `CSW-EXC-0018` (`IdempotencyException.writeOffKeyReused`).
3. Change the write-off, or answer 409 `CSW-EXC-0047` (`WriteOffActionNotOfferedException`) when its status does not offer the order.
4. Save it, publish its event, and save `OperatorAction.keyed(...)` with `APPROVE_WRITE_OFF`, `REJECT_WRITE_OFF` or `RETRY_WRITE_OFF_POSTING`, on `SubjectType.WRITE_OFF` with the write-off's ID (ADR-0026).

Two orders at once are settled by the row lock: the second sees the new status and answers 409. Log lines carry the write-off ID, key and statuses, never the operator (learnings: an operator identity is personal data).

### 6. Persistence
`V27__186_add_exchange_write_off.sql` creates:
- `exchange_write_off`: `id`, `public_id` (unique), `origin` (unique), `exchange_id` and `deposit_address` (nullable), `asset`, `amount DECIMAL(38,18)`, `credited_account`, `reason`, `status`, `created_at` (TIMESTAMP(6)), `version`;
- `exchange_write_off_history`: position, status, changed_at, changed_by, reason;
- `exchange_write_off_order`: position, key unique per write-off, action, reason, requested_by;
- `exchange_write_off_view`: the row with its last status change time and its order count, newest first by `(created_at, id)`.

It also widens `exchange_operator_action.subject_type` if needed (`WRITE_OFF` fits 32). The adapter follows `UnassignedDepositRepositoryAdapter`: JPA entities, MapStruct, `@Version`, and `getAndLock` with `PESSIMISTIC_WRITE`.

Entries are not stored, since they are derived from `amount` and `credited_account`. The list's reference is computed from the status and the retry count by the view's mapper through the domain (`WriteOff.postingReference(retries)`). That keeps one rule for references.

### 7. ADR-0031
"Losses are written off to `LOSSES` after an operator approves each entry" records:
- what the account holds (coins we no longer have and will not recover, such as a deposit dropped after its return was sent, or a return's shortfall);
- that the system only proposes a write-off and a person approves or rejects it (maker-checker);
- that each Posting has a fixed reference, with numbered retries;
- that a write-off is never reversed in v1. A wrong one is rejected before approval; after posting, a correction is a new Posting, outside this change.

## Risks / Trade-offs

- **A write-off is recorded, but its caller's own change rolls back.** Recording runs in its own transaction. #188 and #166 decide where to call it. They should call it from an event handler after their change commits, so a repeated event records one write-off through the unique origin. → This change makes `record` idempotent on origin and tests that.
- **A Posting with no answer stays `POSTING_TRIGGERED`.** The write-off has no timer. → It is listed with its status and its awaited reference. Operators see it, and ledger-service's dead-letter alert covers a request it could not process.
- **Result routing by the reference's shape.** A result whose reference matched by accident would be diverted. → The pattern needs a UUID and the exact step name, and a consumer test shows an Exchange result and an unassigned-deposit result still reach their handlers.

## Migration Plan

Additive. Deploy ledger-service first, so `LOSSES` is known before exchange-service can request a Posting to it. Until #188 or #166 ships, nothing records a write-off, so the routes list nothing. Rollback: exchange-service's new tables stay unused, and ledger-service keeps accepting `LOSSES`.

## Open Questions

None. The pull request waits for a human at merge because it changes `ledger-service/`.
