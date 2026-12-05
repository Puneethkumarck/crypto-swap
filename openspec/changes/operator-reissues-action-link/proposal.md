## Why

A Guest who lost the private link their browser saved, and gave no email or can no longer use the link emailed to them, cannot approve, decline or give a Refund Address. Support can check that the deposit is theirs (#43), but has no way to hand them a new credential. ADR-0009 kept "an operator action" as the lever for this; #41 made action tokens that stand in for the action secret, so an operator can now send a Guest a new one without ever seeing it.

## What Changes

- `POST /ops/v1/exchanges/{exchangeId}/action-link` takes an operator's `Idempotency-Key`, an email address the operator enters and a required reason. exchange-service makes a new action token for the Exchange, stores only its hash, and emails the Guest a link to the status page carrying it, through Postmark (ADR-0028). The answer says whether the email was sent or undeliverable; it never carries the token, its hash or the link.
- It is allowed only while the Exchange waits for the Guest: its approval is open, or it is in Refund Pending with no Refund Address. Otherwise it is refused with 409 and a new code `CSW-EXC-0034`.
- The email is sent in the operator's request, with no transaction held across the call: the order and its operator action `REISSUE_ACTION_LINK` commit first (ADR-0026), then the token's hash, then the email goes, then its outcome is recorded. Postmark unavailable answers 503 with a new code `CSW-EXC-0035`; a retry with the same key sends again with a new token.
- The address stays on the order. It does not become the Exchange's email, so later notices do not go to it.
- A retry with the same key, address and reason after an outcome is recorded answers that outcome and sends nothing. The same key with another address or reason gets 422 `CSW-EXC-0018`. Every key is kept.

## Capabilities

### New Capabilities

- `action-link-reissue`: an operator emails a Guest a new action link.

### Modified Capabilities

- `operator-audit-trail`: the actions include `REISSUE_ACTION_LINK`.

## Impact

- exchange-service only:
  - a domain record for the reissue order, a service and a command handler;
  - a new token purpose `OPERATOR_REISSUE` and a new email text in `NoticeComposer`;
  - an ops controller route, `OpsRoutes`, request and response records in `exchange-service-api`, and two error codes.
- Migration `V15` adds a table `exchange_action_link_reissue`.
- No other service's contract changes, and the website is unchanged: the link has the shape of a notice's.
- No funds move.
