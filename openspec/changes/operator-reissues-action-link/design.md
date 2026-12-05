## Context

#41 made action tokens: 32 random bytes, stored only as a SHA-256 in `exchange_action_token` with the Exchange, a purpose and an issue time, each standing in for the action secret on the guest routes. The Notifier (`ExchangeStatusChangedHandler`) makes one for an approval or Refund Address notice, saves its hash through `ActionTokenRepository.save` (`REQUIRES_NEW`, so the link works on arrival) and sends through `EmailSender` (Postmark, ADR-0028). #42 (PR #137, which this branch builds on) is the closest operator route: a non-transactional service reads and checks, then an `ExchangeOperatorCommandHandler` method writes the change and its `OperatorAction` in one transaction (ADR-0026). The decisions below were taken on #43 after a review by a fresh agent.

## Goals / Non-Goals

**Goals:** an operator emails a Guest a new action link without seeing the token; the order and action are audited; a retry is safe.

**Non-Goals:**
- Revoking earlier tokens or the action secret (ADR-0009: a reissue adds a token; #42 is the lever when a link is compromised).
- Making the entered address the Exchange's email.
- Any change to the website or the guest routes.
- A cap on reissues per Exchange: the audit trail is the control (ADR-0025).

## Decisions

**Sent in the operator's request, no transaction across the vendor call.** `ActionLinkReissueService` (not transactional):
1. reads the Exchange (404) and the order with this key, if any;
2. an order with another address or reason: 422 `CSW-EXC-0018`; with an outcome: answers it, sends nothing;
3. refuses an Exchange that waits for nothing from the Guest (`awaitsApproval(clock) || awaitsRefundAddress()`), 409 `CSW-EXC-0034`;
4. a new order: `ActionLinkReissueCommandHandler.order` (a handler of its own, beside #42's) saves it and `OperatorAction.record(operator, REISSUE_ACTION_LINK, EXCHANGE/{exchangeId}, reason, clock)` in one `@Transactional`;
5. makes a token, saves its hash through `ActionTokenRepository.save` (`REQUIRES_NEW`, as the Notifier does; the Architecture standard allows it for a step that must commit before an outbound side effect), composes the email and sends it;
6. `ActionLinkReissueCommandHandler.settle` records the outcome (`SENT` and Postmark's message ID, or `UNDELIVERABLE`).

`EmailUnavailableException` answers 503 `CSW-EXC-0035` and leaves the order unsettled; the operator's retry with the same key passes step 2, makes another token and sends again (step 5), with no second action. `EmailRefusedException` answers a sanitised 500 (ADR-0019, learning on vendor exceptions).
- *Alternative*: the outbox, with the token made by its handler at send time. Rejected: the operator would get no outcome without a new read, the address would sit in an outbox payload that can reach dead-letter headers, and nothing moves funds that would call for the broker's retries.
- Two concurrent posts with one new key: the unique key makes the second insert fail; it answers as a concurrent change (409 `CSW-EXC-0022`). Two concurrent retries of an unsettled order may both send: two emails with two working links, which ADR-0028 accepts for a notice. ADR-0022's claim is for sends that change the world irreversibly; an email moves no funds.

**The order is its own record, not a column on the Exchange.** `ActionLinkReissue(exchangeId, idempotencyKey, email, reason, requestedAt, outcome, messageId, settledAt)` in table `exchange_action_link_reissue`, whose primary key is `(exchange_id, idempotency_key)`, the key compared case and all (`ascii_bin`), with a foreign key to `exchange`. A MapStruct `ActionLinkReissueEntityMapper` converts it, the outcome stored by name. A reissue changes nothing on the Exchange, so writing it there would bump its version and race the Workflow's Activities. The record has two steps: ordered, then settled once. `settle(receipt, clock)` refuses a second settle of the same copy, and the adapter writes the outcome only where none is on file, so two retries that both sent keep the first outcome and both answer it.

**The address stays on the order.** It is stored in plain text, as `exchange.email` is, so a disputed refund can be traced to where the link went. It is never logged, put in an event, an exception, an error body or the operator action. It does not become the Exchange's email: the operator's entry is not the Guest's consent under ADR-0007, and every later notice would make a new token for it.

**When.** Only while the Exchange waits for the Guest, by the guards the Notifier and the guest routes use. A token made earlier would be a live credential nobody can use yet, and the email's text is defined only for those two states. An Exchange that has an email may get a reissue (a Guest whose emailed link stopped working).

**Token and text.** New `ActionTokenPurpose.OPERATOR_REISSUE` (the column is `VARCHAR(32)` with no check, so no migration). `NoticeComposer.composeReissue(exchange, recipient, token)` takes the recipient explicitly (the notice path reads `exchange.email()`), chooses the text by what the Exchange waits for, opens with "Support sent you this link at your request", keeps the approval figures or the Refund Address sentence and `KEEP_PRIVATE`, and closes with "We used this email address only to send you this link." It is not recorded as a `Notice`: those are once per kind, and a reissue must not suppress the Notifier's own notice.

**Route and errors.** `POST /ops/v1/exchanges/{exchangeId}/action-link`, body `ReissueActionLinkRequest(email, reason)`: the email by `CreateExchangeRequest.EMAIL_PATTERN`, at most 254; the reason as `SetRefundAddressRequest`'s. The `Idempotency-Key` from `@OperatorIdempotencyKeyHeader`. The answer `ActionLinkReissueResponse(exchangeId, outcome)`. New `ActionLinkNotWantedException` → 409 `CSW-EXC-0034` "Exchange {id} waits for no answer from the Guest"; `EmailUnavailableException` → 503 `CSW-EXC-0035` with the status's reason phrase, naming no vendor and no address, as the other 503s do. The request's `toString` names no address.

## Risks / Trade-offs

- [The operator action can show a reissue whose email never left] → the order's outcome tells them apart; recording the action only after the send could lose the record of an email that went out.
- [A reason that holds the address is read back by every operator] → the request field says not to put contact details in the reason; it cannot be enforced.
- [PR #136 makes emailed tokens expire after 7 days] → when it is brought up to date after this change, the reissue email gets its limited-time sentence and `OPERATOR_REISSUE` tokens expire as the notice tokens do.

## Migration Plan

`V15__43_create_exchange_action_link_reissue.sql` creates the table. Nothing to backfill; rolling back leaves an unused table.
