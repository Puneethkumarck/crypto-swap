# Design

## Context

- exchange-service already publishes every Status change through its outbox to `exchange-exchange-status-notifications`, keyed by the Exchange ID (exchange-status-notifications). ADR-0014 names the email notices as a consumer of that topic, and ADR-0008 puts email inside exchange-service as an outbound adapter.
- The Exchange stores the Guest's optional email and the SHA-256 of the action secret (`ActionSecretHash`).
- `ApprovalService` and `RefundAddressService` each compare the presented secret with that hash first.
- The website's private link is `/exchanges/{id}#secret=<43 base64url chars>`. `private-link.ts` and `useActionSecret` take any value of that shape from the fragment and send it as `actionSecret`.
- The user chose Postmark's HTTP API on #41 (comment of 2026-12-05). Postmark's `POST /email` takes `X-Postmark-Server-Token` and answers 200 with `MessageID` and `ErrorCode` 0. It answers 401 for a bad token, and 422 with an `ErrorCode` for a refused message (406: inactive recipient). It has no idempotency key.

## Goals / Non-Goals

**Goals:**

- Three notices, at most one of each per Exchange, sent from a consumer of the Status topic, with bounded retries and a dead-letter topic.
- Action tokens accepted wherever the action secret is, with no change to the guest API or the website.

**Non-Goals:**

- Reissuing an action link from the Ops Console (#43). It will reuse the token store and credential check built here.
- HTML email, localisation, and delivery or bounce webhooks from Postmark.
- Delivering exactly once. Postmark has no idempotency key, so a send that times out after Postmark took it is sent again. The spec's "at most once" means at most one recorded notice of a kind, and no resend once one is recorded. A duplicate email after an unknown outcome is accepted (see Risks).

## Decisions

### 1. Consume the Status topic on a group of its own, inside exchange-service

- A new binding, `exchangeStatusNotice-in-0`, reads the Status topic. Its group is `${spring.application.name}-notifier`, its retries and back-off match the other consumers (5 attempts; 1, 3, 9 and 27 s), and its dead-letter topic is `<topic>-dlq`.
- `application.event-routing.inbound.status-notification` names the topic, so `DeadLetterConsumer` makes its counter at start-up, and its DLT joins the dead-letter binding's destinations.
- `ExchangeStatusNoticeConsumer extends PayloadValidatingConsumer<ExchangeStatusChangedEvent>`, so the dead-lettering rules are the existing ones.
- Alternative considered: a Workflow Activity that sends the email. Rejected because ADR-0014 makes the notices a Status-topic consumer, and Delegate webhooks will follow the same path.

### 2. Decide the notice from the record

A domain `ExchangeStatusChangedHandler` (an `EventHandler<ExchangeStatusChanged>`) reads the Exchange by its public ID and picks the notice from the event's Status and the record:

| Event Status | Notice sent when |
| --- | --- |
| `AWAITING_APPROVAL` | `exchange.awaitsApproval(clock)` |
| `REFUND_PENDING` | `exchange.awaitsRefundAddress()` |
| `FINISHED` | the record's Status is Finished (a stale event for an Exchange not yet Finished sends nothing) |
| any other | never |

- An Exchange with no email gets nothing, and the decision is logged at INFO with the Exchange ID only.
- No Exchange for the ID is a bug, since the topic is our own outbox's. It throws a non-retryable exception, which goes to the dead-letter topic.
- Each Stage behind a notified Status is entered once per Exchange: `AWAITING_APPROVAL` only from `DEPOSIT_SCREENING_COMPLETED`, `REFUND_ADDRESS_MISSING` from screening or Awaiting Approval, and Finished once. So (Exchange, notice kind) identifies a notice.

### 3. Token, then send, then record, with no plaintext stored

1. Look up the notice for (Exchange, kind). If one is recorded, do nothing.
2. If the notice asks for an answer, make a token through the `ActionTokenGenerator` port (`SecureRandomActionTokenGenerator`: 32 bytes, unpadded base64url). Save its hash in `exchange_action_token` and commit, so the link works before the email can arrive.
3. Send through the `EmailSender` port, outside any transaction (Architecture standard: no transaction across a vendor call).
4. Save the notice (`exchange_notice`) with its outcome (`SENT` with Postmark's `MessageID`, or `UNDELIVERABLE`) and time.

Consequences:

- A failure after step 2 retries with a new token, and earlier tokens stay valid, since one of those emails may have gone out.
- The outbox is not used for the email: its row would hold the token in plaintext, and the email address with it.

`exchange_notice` has primary key `(exchange_id, kind)`, so a concurrent second insert fails rather than recording twice. It references `exchange.id`, as the child tables do.

### 4. One credential check for every Guest action

- A domain component `ActionCredentials.admits(Exchange, presented)` hashes the presented value once. It compares the hash with the action secret hash and with every token hash on file for the Exchange (`ActionTokenRepository.hashesFor(exchangeId)`), using `MessageDigest.isEqual` and visiting all hashes without stopping at the first match.
- `ApprovalService` and `RefundAddressService` call it in place of `actionSecretHash().matches`. Their order of checks, their 403 and their log lines are unchanged.
- Token hashes reuse `ActionSecretHash`, renamed in comments as "the hash of an action secret or action token". Both are 256-bit random values hashed with plain SHA-256 (CONTEXT.md: "stored the same way").

### 5. Postmark through Feign, sent once by the HTTP client

- `PostmarkClient` (`@FeignClient`, `url = ${application.clients.postmark.url}`, default `https://api.postmarkapp.com`) is configured by `PostmarkFeignConfiguration`.
- That configuration sets an interceptor adding `X-Postmark-Server-Token` and `Accept: application/json`. Its client is a JDK `Http2Client` pinned to HTTP/1.1, so a POST is never resent by the HTTP client itself (learnings, #25 and #91). Timeouts are 2 s to connect and 5 s to read.
- The body sends `From`, `To`, `Subject`, `TextBody`, `MessageStream` (`POSTMARK_MESSAGE_STREAM`, default `outbound`), `TrackOpens: false` and `TrackLinks: "None"`. Link tracking would rewrite the link through Postmark's click tracker, and the token is in it.
- `PostmarkEmailAdapter` classifies each outcome under ADR-0019, as `BrokenOffAnswers` and the custody adapters do:

| Outcome | Classified as | What the consumer does |
| --- | --- | --- |
| 200 with `ErrorCode` 0 and a `MessageID` | `Sent` | Records the notice |
| 422 with `ErrorCode` 406 (inactive recipient) | `Undeliverable` | Records the notice, logs at WARN |
| No answer, a 5xx, a 429, an unreadable 2xx, or a body broken off | `EmailUnavailableException` (a `RetryableException`) | Retries, then dead-letters |
| Any other 4xx, or a 200 with a non-zero `ErrorCode` | `EmailRefusedException` | Logs at ERROR, dead-letters at once |

- The adapter logs neither the recipient nor the body.

### 6. Composition in the domain

- `NoticeComposer` builds the `Email` (recipient, subject, text) from the Exchange, the kind, the token and `NoticeLinks` (the website URL). It is copy the spec pins: plain text, no configured figure.
- The deadline comes from the record (`approval.deadline()`), formatted in UTC to the minute (`2026-12-03 11:26 UTC`), easier to read in an email than ISO-8601.
- Amounts are written as `CryptoAmount` plain strings with the Asset code.

### 7. Configuration

- `NotifierProperties` (`application.notifier`): `website-url` (`WEBSITE_URL`, an absolute http(s) URI with no path), and `from` (`NOTIFIER_FROM_EMAIL`).
- `PostmarkProperties` (`application.clients.postmark`): `url`, `server-token` (`POSTMARK_SERVER_TOKEN`), and `message-stream`.
- The token, the sender and the website URL have no default and fail start-up with the property's name. The test profiles set placeholder values and point the URL at WireMock.

### 8. A new ADR

ADR-0028, "Email notices go through Postmark's HTTP API", records the vendor and its failure classes. It also records that a send whose outcome is unknown may deliver a second email with a different token, accepted because a notice is not a funds movement.

## Risks / Trade-offs

- **Duplicate email after an unknown outcome**: a timeout after Postmark accepted the message makes a second email with a new token. → Both tokens are valid; the Guest sees two identical notices. The HTTP client never resends by itself (decision 5).
- **Replaying the topic from the earliest offset on first deploy**: the new group starts at the earliest offset, so all history would be read. → Approval and Refund Address notices are re-checked against the record and skipped when no longer due. A `FINISHED` from history would send a finished email. v1 is not live, so there is no history; the binding comment says so, and a deployment with history sets `start-offset` before enabling the group.
- **The consumer group in every test context**: the notice consumer runs in every Spring test context, and an integration test that publishes a Status event for an Exchange not in the database dead-letters it. → The DLT counter is tagged per topic, so no other test's counter assertion changes. Business tests stub Postmark to accept any email in `BusinessTest.resetStubs`.
- **Tokens accumulate**: one per notice attempt, never deleted. → At most a handful per Exchange; `hashesFor` reads them by an index on `exchange_id`.
- **A credential that can direct a refund now arrives by email**: anyone who reads the Guest's inbox can act. → This is what ADR-0009 accepts for emailed links. Tokens are made only for the Exchange's own email and never shown to operators.

## Migration Plan

- Flyway migration `V13__41_notice_and_action_token.sql` adds both tables. Renumber it past `main`'s highest after any merge (learnings).
- Deployments set `WEBSITE_URL`, `NOTIFIER_FROM_EMAIL` and `POSTMARK_SERVER_TOKEN`.
- Rollback: drop the binding from `spring.cloud.function.definition`. The tables are additive.
