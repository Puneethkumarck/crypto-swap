# Proposal

## Why

A Guest who gave an email is told nothing when their Exchange needs an answer (Awaiting Approval, Refund Pending) or is finished, and can act only from the saved private link (ADR-0007, ADR-0009). A Guest who closed the tab can miss the approval deadline, or never learn that a Refund Address is wanted. Issue #41 adds the Notifier, and the emailed action tokens ADR-0009 calls for.

## What Changes

- A Kafka consumer inside exchange-service reads its own Status topic (`exchange-exchange-status-notifications`) on a consumer group of its own, and sends up to three email notices to an Exchange that has an email: approval needed, Refund Address needed, finished.
- Whether a notice is due is decided from the Exchange record, not from the Status alone. For example, Refund Pending also covers a refund in flight after a decline, which asks the Guest nothing.
- A notice that asks for an answer carries a newly made action token (32 random bytes, base64url) in a link to the status page, `/exchanges/{exchangeId}#secret=<token>`. Only the token's SHA-256 is stored.
- Approving or declining a new Estimate and giving a Refund Address accept any action token on file for the Exchange in place of the action secret. The request field, the route and the 403 are unchanged, so the guest API contract, its OpenAPI document and the website stay as they are.
- Each Exchange gets each notice at most once. A redelivered or replayed Status event sends no second email. The consumer has bounded retries and a dead-letter topic, which the existing dead-letter consumer counts on `messaging.dlq.messages` for the alert.
- Email is sent through Postmark's HTTP API (the user's decision on #41), as an outbound adapter behind a domain port. It is stubbed with WireMock in tests. A new ADR records the vendor and how its failures are treated.
- An Exchange with no email gets no notice and no action token.

## Capabilities

### New Capabilities

- `exchange-notices`: the Notifier. Which Status changes send which email notice to an Exchange's email, what each says and links to, at-most-once delivery per Exchange and notice, retries, dead letters, and the email vendor's failures.
- `action-tokens`: action tokens. How they are made and stored, and how one stands in for the action secret.

### Modified Capabilities

- `exchange-approval`: an answer is refused only when its credential is neither the Exchange's action secret nor one of its action tokens.
- `exchange-refund`: a Refund Address is refused only when its credential is neither the Exchange's action secret nor one of its action tokens.

## Impact

- **exchange-service only.**
  - A new consumer binding and its dead-letter topic.
  - A Postmark Feign client and adapter.
  - Two tables: `exchange_notice` and `exchange_action_token`.
  - New configuration: the website's public URL, the sender address, and Postmark's URL and server token.
  - The approval and Refund Address services check the credential through one domain component.
- **No change** to `exchange-service-api`, the OpenAPI document, `exchange-service-client`, the website, or any other service.
- **New vendor**: Postmark, recorded in a new ADR.
- **Docs**: `harness.md` (the exchange-service row of the Layout table) and `CONTEXT.md` if a term changes.
- **No funds are sent** by this change, and no path under `ledger-service/` or `custody-service/` changes, so the pull request can merge after `make check` (step 8.3).
