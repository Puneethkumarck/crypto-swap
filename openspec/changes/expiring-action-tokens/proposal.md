## Why

#41 left emailed action tokens without expiry, so an old notice email could still give the Refund Address months later while the Exchange waits for one (the risk ADR-0009 accepted). The user decided that tokens expire: an emailed link stops working seven days after it is issued. The browser's action secret keeps no expiry, as ADR-0004 promises, so a Guest with the saved link can still act, and an operator can reissue a link (#43) or set the Refund Address (#42).

## What Changes

- An action token admits a request only within the token lifetime after it was issued, `application.notifier.action-token-lifetime`, `ACTION_TOKEN_LIFETIME`, seven days (`P7D`) by default. Start-up fails on a lifetime that is not positive.
- The action secret is unchanged and does not expire.
- An emailed notice that carries a token says the link works for a limited time, with no figure, and that the saved link works after that.
- ADR-0009's paragraph on token lifetime is rewritten.

## Capabilities

### New Capabilities

### Modified Capabilities

- `action-tokens`: a token stands in for the action secret only within its lifetime.

## Impact

`ActionCredentials`, `ActionTokenRepository` (tokens issued after an instant), `NotifierProperties` and `application.yml`, `NoticeComposer`'s copy, ADR-0009, and the exchange-service row of `harness.md`. No migration: `issued_at` is already stored. No funds move.
