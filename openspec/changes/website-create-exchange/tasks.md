# Tasks

## 1. Dependencies

- [x] 1.1 Install `qrcode-generator@2.0.4` and `jsqr@1.4.0` with `npm install --save-exact` from `website/`, using the downloaded Node. Verify that `package.json` pins them exactly, `package-lock.json` is updated, and `package-versions.test.ts` passes.

## 2. Guest API: create an Exchange

- [x] 2.1 Extend `src/test/fake-exchange-service.ts` so that a responder sees the method, headers and JSON body, and the fake records them. Verify that the existing tests still pass.
- [x] 2.2 Write the tests first in `guest-api.test.ts`, then add `createExchange` to `src/api/guest-api.ts` and make the module `'use client'`. Verify the tests cover:
  - the request body and the `Idempotency-Key` header;
  - a 201 and a 200 narrowed to `Exchange`;
  - an answer missing a field becoming `failed`;
  - 503 becoming `unavailable`;
  - a 400 refusal carrying `details.errors` field names;
  - no answer becoming `failed`;
  - optional fields left out when empty.

## 3. Pure helpers

- [x] 3.1 Write `src/exchange/qr-address.ts` (`addressFromQr`) test-first, with the spec's samples: plain address, `bitcoin:` with `?amount=`, an upper-case scheme, `ethereum:` with `@1`, the ERC-20 transfer URI and surrounding whitespace. Verify with Vitest.
- [x] 3.2 Write `src/exchange/qr-code.ts` test-first. It holds `qrMatrix(text)` over `qrcode-generator` and `decodeQr(pixels, width, height)` over `jsqr`. Verify that a test rasterises the matrix of `bc1qdeposit` and decodes it back.
- [x] 3.3 Write `src/exchange/creation-secrets.ts` (`'use client'`) test-first. `newAttempt()` gives a version 4 UUID key and a 43-character base64url secret, and is different each call. Verify with Vitest.
- [x] 3.4 Write `src/exchange/exchange-store.ts` (`'use client'`) test-first. `keepExchange(exchange, secret)` merges into `crypto-swap.exchanges`, survives unparsable stored text, and returns false without throwing when storage throws. Verify with Vitest.
- [x] 3.5 Write `src/exchange/details.ts` test-first. It checks the entries: Recipient Address required, at most 128 characters per address, the email shape, whitespace trimmed. Verify with Vitest.

## 4. Form fields and scanning

- [x] 4.1 Add a `QrScanner` component with an injectable `scan` prop. The default uses `getUserMedia`, a canvas and `decodeQr`, and stops the camera when done or cancelled. Test it with a fake `scan`: a scanned value, a camera refusal showing the paste message, a code holding no address showing its own paste message, and cancel. Verify with Vitest.
- [x] 4.2 Extend `ExchangeForm` test-first:
  - the Recipient Address with paste trimming and scanning, the optional Refund Address, the optional email with its notice, and the Review button;
  - the review checks, shown inline;
  - `onReview(draft)` called only with an Estimate shown;
  - `fieldErrors` and a form-level error from creation, shown beside their fields;
  - every entry kept.
  
  Verify that `ExchangeForm.test.tsx` passes, including the existing #9 tests.

## 5. Review, creation and the created screen

- [x] 5.1 Write the `DepositInstructions` component test-first:
  - the amount, coin and network, and the Deposit Address;
  - copy buttons with a stubbed clipboard, and the fallback text;
  - the QR code matrix holding the address;
  - the time left from an injected clock, counting down, and the deadline passed;
  - the this-Exchange-only warning, the official-site reminder and the network warning.
  
  Verify with Vitest.
- [x] 5.2 Write the `ExchangeFlow` component (`'use client'`) test-first. It renders the form, the review screen (pair labels, amounts, notice, addresses, email or none, legal links, Back, Create) and the created screen (Exchange ID, private link in the fragment with copy, save prompt, `DepositInstructions`). Verify that tests cover:
  - the request's key and secret;
  - a double submit sending one request;
  - a retry after no answer and after a 503 reusing the key and secret;
  - a changed draft getting a new key;
  - 200 treated like 201;
  - 0015, 0016, 0017, 0010 and 0001 shown beside their fields with entries kept;
  - another 4xx shown beside Review;
  - local storage holding the Exchange and secret;
  - storage failure still showing the link;
  - the secret sent only in the creation request.
- [x] 5.3 Render `ExchangeFlow` from `src/app/page.tsx`, and add styles in `globals.css` for the new screens at 360 px and up, with long addresses wrapping. Verify that `page.test.tsx` passes and that a test shows the server-rendered markup holds no secret.

## 6. Documentation and checks

- [x] 6.1 Update the `website/` row of `docs/agents/harness.md`: the creation flow, the two QR libraries, the private link format and browser storage. Verify by reading the row.
- [x] 6.2 Run `make fast`, then `make check` (website lint with the action-secret rule, `tsc`, Vitest and `next build`), and verify both exit 0.
