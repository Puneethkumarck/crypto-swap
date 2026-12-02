# Design

## Context

The home page renders `ExchangeForm` (`'use client'`), which holds the pair, the entered amount and the Estimate. It calls exchange-service only through `src/api/guest-api.ts`, the one module allowed to import the generated client (`src/api/generated/`, which already has `createExchange` and `CreateExchangeRequest` with `actionSecret`). The ESLint rule `crypto-swap/action-secret-in-client-only` reports any non-`'use client'` module that names the action secret. Unit tests run in jsdom against `src/test/fake-exchange-service.ts`. The website and the Guest API share one origin (ADR-0023). The status page that the private link opens is #14, worked in parallel.

## Goals / Non-Goals

**Goals:**
- One client-side flow (form → review → created) on the home page. Every call goes through `guest-api.ts`, and the action secret appears only in `'use client'` modules, made and read only in event handlers and effects.
- A deposit-instructions component that takes the created Exchange and the Assets, so #14 can show the same thing for Waiting.

**Non-Goals:**
- The status page at `/exchanges/{id}`, reading the Exchange back, and polling (#14).
- Resuming a creation after a page reload. The pending attempt is kept in memory only (see Risks).
- A list of the Guest's stored Exchanges. Storage is written here; the pages that read it come later.

## Decisions

### Flow and state

`ExchangeForm` keeps its pair, amount and Estimate state and gains the three detail fields. It stays mounted, hidden with the `hidden` attribute, while the review or the created screen is shown, so going back keeps every entry without lifting state. Review hands a `Draft` (pair, side, amount text, Estimate shown, addresses, email, and the Assets for labels) up to a new `ExchangeFlow` component. The flow renders the review screen and then the created screen. It passes creation refusals back to the form as `errors` (per field, or for the whole form). The review's policy links open in a new tab, so that reading one does not unmount the flow. The home page renders `ExchangeFlow` instead of `ExchangeForm`.

Alternative: lift all form state into the flow. That would rewrite #9's tested form for no behaviour gain.

### Creation attempt: one key and one secret per unchanged draft

`ExchangeFlow` holds `attempt = { draftKey, idempotencyKey, actionSecret }`. On Create it reuses the attempt when the draft is unchanged; otherwise it makes a new one:
- the key with `crypto.randomUUID()`, a version 4 UUID;
- the secret from 32 bytes of `crypto.getRandomValues`, base64url-encoded without padding, which gives 43 characters.

A `sending` flag disables the button and ignores further presses until the answer is in.

The answer decides what happens next:
- No answer, 503, or 500: stay on review with a retry, keeping the attempt.
- Created (200 or 201): show the created screen.
- 4xx refusal: go back to the form with the refusal. A refusal also drops the attempt, because a corrected draft is a different payload. A 422 `CSW-EXC-0018` must never reuse its key.

Both random values are made in the click handler, never during render. The server-rendered markup therefore cannot hold them, and the `next build` prerender never calls `crypto`.

### Lint boundary

`guest-api.ts` gets `createExchange(draft, attempt)`, which names `actionSecret`, so the module starts with `'use client'`. Only client components import it; it already reads `window`. The flow, the created screen and the storage module that name the secret are `'use client'` too.

### Answers narrowed in `guest-api.ts`

`createExchange` returns `Result<Exchange>`:
- `Exchange` is `{ exchangeId, status, pair, side, sendAmount, receiveAmount, depositAddress, depositDeadline }`, with every field required. A missing field makes the answer `failed`, which is treated as no answer: retry with the same attempt.
- A refusal now also carries `fields`, the field names from `details.errors`, for `CSW-EXC-0001`.

`read()` gains this without changing what the Estimate calls receive.

### Private link in the fragment

The link is `${window.location.origin}/exchanges/${id}#secret=${secret}`. The path mirrors the API route `/v1/guest/exchanges/{id}`. The fragment is never sent in an HTTP request, so neither the website's server nor the ingress logs ever see the secret (ADR-0012: the secret exists only in browser code). A query parameter would reach Next's server render through `searchParams`. #14 must read `location.hash` in an effect; this is noted on #14.

### Browser storage

The localStorage key `crypto-swap.exchanges` holds a JSON object keyed by Exchange ID: `{ exchange, actionSecret, createdAt }`. Each write merges into what is already stored. A read that fails to parse starts from an empty object rather than throwing. Any storage exception is caught, and the created screen then still shows the link. The prompt to save the link appears whether or not storage worked.

### QR codes

- **Drawing**: `qrcode-generator` 2.0.4 builds the matrix of the Deposit Address alone, not a payment URI, because wallets differ on ERC-20 URIs. The component renders the matrix as one SVG `<path>`, with no `dangerouslySetInnerHTML`. Error correction is level M, type 0 (automatic).
- **Scanning**: `jsqr` 1.4.0 decodes frames from `getUserMedia({ video: { facingMode: "environment" } })`, drawn to a canvas once per animation frame. The camera sits behind a `QrScanner` component prop (`scan: (video, signal) => Promise<string>`), so tests inject a fake. Denied permission, no `mediaDevices`, or an error each show the inline paste message.
- **Parsing**: the pure function `addressFromQr(text)` follows the spec's rules. Its samples are written first:
  - `bc1…`
  - `bitcoin:…?amount=`
  - `BITCOIN:…`
  - `ethereum:0x…@1?value=`
  - `ethereum:0xToken@1/transfer?address=0x…&uint256=`
  - surrounding whitespace

Both libraries ship their own types, have no dependencies or peers, and are older than two weeks. They are installed with `npm install --save-exact`.

### Deposit instructions and countdown

`DepositInstructions({ exchange, assets, now })` shows:
- the amount from the answer;
- `assetLabel` for coin and network, falling back to the code when the Asset is unknown;
- the copy buttons, using `navigator.clipboard.writeText`. When the clipboard is missing or fails, the button says to select and copy the text.

The time left is computed from `depositDeadline` and a `now()` clock prop (default `Date.now`), re-rendered by a 1 s interval, and formatted `h:mm:ss`. No copy states a fixed window (#16 learning). The official-site reminder names no host, because a copy of the site would show its own; it tells the Guest to check the address bar and to bookmark the site.

### Error copy

- The common causes of an invalid address are a fixed list under exchange-service's message.
- `CSW-EXC-0017` gets the website's own text, since compliance must not explain why.
- Amount refusals `0008` to `0011` show exchange-service's message beside the amount, through the form's existing estimate message slot.
- `0006`, `0007`, `0012`, `0018` and other 4xx answers get a generic line beside the Review button.

## Risks / Trade-offs

- [A reload while a creation is in flight loses the attempt: the Exchange may exist with a secret the browser no longer holds.] → The Guest never saw the Exchange ID or Deposit Address, so they cannot deposit into it, and it expires. Persisting the pending attempt is left for later.
- [The private link 404s until #14 ships the status page.] → Both issues belong to the same v1 release; the path is agreed on #14.
- [jsdom has no camera, canvas or clipboard.] → The camera is behind an injected `scan` prop, and the clipboard is stubbed in tests. The decode step is proved without a camera: a unit test rasterises a `qrcode-generator` matrix to RGBA pixels and decodes it with the same `decodeQr(pixels, width, height)` the scanner calls per frame. Only the `getUserMedia` and canvas glue stays untested.
- [Prerendering by `next build` runs only in `make check`.] → Run `make check` early, after the first component lands.
