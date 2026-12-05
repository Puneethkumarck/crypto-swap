## Why

#41's review left two decisions open, settled on the issue after a review by a fresh agent:

- Postmark answers 422 with `ErrorCode` 300 both for an invalid recipient and for a malformed request of ours. Recording it as undeliverable would silently drop a Guest's notices whenever our own request was at fault, so it stays a refusal (dead-lettered, with an alert). The address a Guest types is therefore checked more strictly at creation, where a typo can still be fixed. Today `@Email` and the website's `name@domain` check both accept `guest@gmail`.
- Action tokens keep no expiry (ADR-0004: the Guest's claim does not expire). The reasoning is recorded in ADR-0009 and changes no code.

## What Changes

- exchange-service refuses at creation an email that is not one plain address: an unquoted local part of at most 64 characters, made of dot-separated atoms, and a domain of dot-separated labels ending in a letter-only top-level label of at least two characters. Its error stays 400 `CSW-EXC-0001` with "must be a well-formed email address".
- The website's form makes the same check before the review.
- The notices spec says that a vendor refusal which does not say whose fault it is (Postmark's 300) is a refusal of ours, not the recipient's.
- ADR-0028 and ADR-0009 record the two decisions.

## Capabilities

### New Capabilities

### Modified Capabilities

- `exchange-creation`: the malformed-request check covers an email without a dotted domain.
- `exchange-creation-website`: the form's email check matches exchange-service's.
- `exchange-notices`: a refusal that does not name the recipient is not recorded as undeliverable.

## Impact

`exchange-service-api` (`CreateExchangeRequest`), exchange-service's malformed-request fixtures and the Postmark adapter test, `website/src/exchange/details.ts`, ADR-0009 and ADR-0028. No migration, and no change to the API's shape. No funds move.
