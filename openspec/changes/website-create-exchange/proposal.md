# Proposal

## Why

The exchange form (#9) shows an Estimate, and exchange-service can now create an Exchange (#12), but a Guest still cannot get from one to the other. Issue #13 closes that gap on the website: the Guest gives their addresses, reviews the Exchange, creates it, and learns where to send their coins and how to keep the ability to act on it later (ADR-0009, ADR-0012).

## What Changes

- The exchange form gains a Recipient Address field (paste or scan a QR code), an optional Refund Address, and an optional email that says it is used only for notices about this Exchange. A "Review" button leads to a review screen once an Estimate is shown.
- A review screen shows the pair, the amounts, the Recipient Address and the Refund Address. It links to the Terms of Service, Privacy Policy and AML/KYC policy. It creates the Exchange only when the Guest confirms.
- Creation runs in the browser through the generated client. The browser makes the action secret and the `Idempotency-Key`, and reuses both when the same creation is retried. A double submit or a dropped connection therefore yields one Exchange.
- Refusals are shown inline with the Guest's entries kept. An invalid Recipient Address is shown beside its field with the common causes explained.
- After creation the Guest sees:
  - the Exchange ID;
  - a private link that carries the action secret in the URL fragment, never in the path or query, with a prompt to save it;
  - a deposit screen with the amount, coin, network and Deposit Address, copy buttons and a QR code, the time left to send, a warning that the address is for this Exchange only, and a reminder to check they are on the official site.
- The created Exchange and its action secret are kept in the browser's local storage and are never sent to the website's server.
- New npm libraries: one to draw the Deposit Address as a QR code and one to read a QR code from the camera.

## Capabilities

### New Capabilities

- `exchange-creation-website`: the Guest's path on the website from the exchange form to a created Exchange. It covers the address and email fields, the review screen, creation with a browser-made secret and key, inline errors, the private link, the deposit instructions and browser storage.

### Modified Capabilities

None. The requirements of `exchange-form` on the pair, limits and Estimate do not change. Its Purpose says the form comes "before giving any details", so that sentence is edited in `openspec/specs/exchange-form/spec.md` to point to `exchange-creation-website`.

## Impact

- Website files:
  - `website/src/exchange/`: the form, plus new review, deposit, QR and storage modules;
  - `website/src/api/guest-api.ts`: create Exchange, which becomes a `'use client'` module because it names the action secret;
  - `website/src/test/fake-exchange-service.ts`: answers POSTs;
  - `website/src/app/globals.css`.
- Dependencies: `qrcode-generator` and `jsqr`, pinned exactly in `website/package.json`. Both ship their own types and have no peer dependencies.
- The private link points to `/exchanges/{exchangeId}#secret=<action secret>`, the status page that #14 builds. Until #14 lands, that path has no page.
- No change to exchange-service or its OpenAPI document.
