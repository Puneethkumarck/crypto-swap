# Email notices go through Postmark's HTTP API

ADR-0007 has us email a Guest who gave an address when their Exchange needs an answer or is finished, and ADR-0008 makes email an outbound adapter inside exchange-service; neither names how a message leaves. ADR-0015 rules out Amazon SES with the rest of AWS. The Notifier (#41) needs a sender that tests can stub like every other vendor, whose failures can be told apart, and that never rewrites the link it carries: an approval or Refund Address notice holds an action token in that link (ADR-0009). We chose Postmark's transactional HTTP API (the user's decision on #41, 2026-12-05).

## What this means

- **One call per notice**: `POST /email` with the server token in `X-Postmark-Server-Token`, the sender from configuration, the Guest's email, a subject and a plain text body. Open tracking is off and link tracking is `None`, so the link is never sent through Postmark's click tracker, which would carry the token to a third party.
- **Its failures under ADR-0019**: no answer, a 5xx, a 429 or an answer we cannot read means Postmark is unavailable, and the notice is tried again a bounded number of times, then dead-lettered for an alert. A 401, or a 422 about anything but the recipient, is our configuration: logged at ERROR and dead-lettered at once. A 422 for an inactive recipient (`ErrorCode` 406) is about the Guest's address: the notice is recorded as undeliverable and not tried again. A 422 with `ErrorCode` 300 stays our configuration even though Postmark also gives it for an invalid address: it does not say whose fault it is, and recording it as undeliverable would silently drop every later notice if the fault were ours. Instead, creation refuses an email that is not one plain address with a dotted domain, so the Guest fixes a typo before it reaches Postmark.
- **Sent once by the HTTP client**: the client is the JDK's, pinned to HTTP/1.1, which never resends a POST by itself (as for Binance and BitGo).
- **No idempotency key**: Postmark accepts none. A send whose outcome is unknown, such as a timeout after Postmark took the message, is tried again with a newly made action token, so the Guest may get the same notice twice with two working links. A notice moves no funds, so we accept that rather than risk sending none.
- **Stubbed in tests**: WireMock plays Postmark in exchange-service's integration and business tests; no test holds a real token.

## Considered Options

- **SMTP through Spring Mail**: works with any provider's relay, but SMTP gives no status a retry can be decided on as clearly, has no idempotency either, and needs a mail server in tests instead of the WireMock stubs every other vendor uses.
- **Another HTTP API vendor (SendGrid, Mailgun)**: equivalent for our needs; Postmark is built for transactional email only, which is all we send.

## Consequences

- Postmark is a new vendor: a server token (`POSTMARK_SERVER_TOKEN`) and a confirmed sender signature for `NOTIFIER_FROM_EMAIL` are new deployment configuration.
- The Guest's email address leaves our systems for Postmark, which ADR-0007's notice to the Guest already covers.
- Email stays inside exchange-service until something else needs it (ADR-0008).
- An operator's reissued action link (#43) is a second path to Postmark: sent in the operator's request with no transaction held across the call, its failures answered as the operator can act on them (503 when Postmark is unavailable, sent again with the same Idempotency-Key and a new token; a sanitised 500 for a refusal of ours; undeliverable recorded and answered). Its address is one the operator entered at the Guest's request, used only for that link, not one the Guest gave under ADR-0007's notice.
