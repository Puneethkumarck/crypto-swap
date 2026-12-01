# Design

## Context

The website (#6) is a Next.js 16 App Router site built by the Gradle `website` build: Prettier, ESLint (with the action-secret rule), `tsc --noEmit` and Vitest in `make fast`, `next build` in `make check`. exchange-service serves `GET /v1/guest/{assets,pairs,limits,estimates}` (#8) and commits their OpenAPI 3.1 document at `exchange-service/openapi/guest-api.json`, checked for drift by its own build. Every response field in that document is optional, and the Asset's network is `BITCOIN` or `ETHEREUM`. `make check` has no running backend, so the production build must not call exchange-service.

## Goals / Non-Goals

**Goals:** the form of the specs, a generated client that cannot drift from the committed document, no network call at build or server render.

**Non-Goals:** the details step, review screen and creation (#12 and later); CORS on exchange-service; a browser test against a running backend (deferred with the cross-service suite, per `CONTEXT.md`).

## Decisions

### Generator: `@hey-api/openapi-ts`, output committed
`openapi-typescript` declares `typescript ^5` as a peer and the website pins TypeScript 6.0 (harness), so `npm ci` would refuse it. `@hey-api/openapi-ts` 0.99.0 accepts TypeScript 6 and generates both the types and a small fetch-based SDK (`assets`, `pairs`, `limits`, `estimate`) with no runtime dependency. One config file, `website/openapi-ts.config.ts`, names the input `../exchange-service/openapi/guest-api.json` and the output `src/api/generated`; `npm run generate:api` runs it.

The output is committed rather than generated during the build, so lint, type check and tests see the same files as a reader and no npm task depends on a generation step. A Vitest test runs the generator with the same config into a temporary directory and compares every file byte for byte with the committed directory (same file list too); on a difference it fails naming `npm run generate:api` (from `website/`). This mirrors exchange-service's OpenAPI drift check.

Alternative: generate in a Gradle task before every npm task. Rejected: four tasks gain a dependency, the IDE sees nothing until a build ran, and a stale local copy hides drift.

### Generated directory outside Prettier and ESLint
The drift test needs byte equality with the generator's raw output, so `src/api/generated/` is in `.prettierignore` and in ESLint's global ignores. Being globally ignored also exempts it from the action-secret rule, which #12's request model will need; `harness.md`'s scope line says so. `tsc` still checks it.

### Gradle inputs
The OpenAPI document is outside `website/`, so the npm check tasks and `nextBuild` declare it as an input file; otherwise a changed document leaves the drift test up to date or from cache. `nextBuild` declares `NEXT_PUBLIC_EXCHANGE_API_URL` as an input property from `providers.environmentVariable(...)`, defaulting to empty (the #6 note).

### One wrapper over the generated client
`src/api/guest-api.ts` is the only module that imports the generated SDK. It creates the client with `baseUrl` from `process.env.NEXT_PUBLIC_EXCHANGE_API_URL` (empty means the page's origin), narrows the optional response fields into required website types (a missing field is a failed answer), and returns a result that is either the data or a failure carrying the `ApiError` code and message (or none when no answer arrived). Requests take an `AbortSignal`. ESLint's `no-restricted-globals` (and `no-restricted-properties` for `window.fetch`/`globalThis.fetch`) refuses `fetch` everywhere the generated directory is not; Vitest tests stub `fetch` globally, so they need no exemption beyond the test-file pattern.

### Same origin, no CORS
ADR-0017 has the ingress forward `/v1/guest/**` to exchange-service, and ADR-0012 has the browser call exchange-service's API directly. The default (empty base URL) calls `/v1/guest/**` on the page's own origin, which works when the ingress serves the website and that path under one host. The browser still talks to exchange-service, never to a Next route handler or rewrite. A deployment that puts the API on another origin sets `NEXT_PUBLIC_EXCHANGE_API_URL`, and would then need CORS on exchange-service; that is left to the deployment ticket, as ADR-0017 leaves how the ingress works.

### Server page reads the link, client component does the rest
`app/page.tsx` stays a server component: it awaits `searchParams` (a promise in Next 16), keeps `send` and `receive` only when each is a single string, upper-cases them and passes them to `ExchangeForm`, a `'use client'` component. Reading query parameters makes the page dynamic, which is fine, and avoids `useSearchParams`, which needs a Suspense boundary to build. The form loads Assets and pairs in an effect, so neither the build nor the server render calls exchange-service. The requested pair is used when it is a listed pair once the pairs load; otherwise BTC to ETH (or the first listed pair if that is not listed).

### Amounts stay strings
ADR-0013 forbids binary floating point for coin amounts. The website never turns an amount into a `Number`: `src/exchange/amount.ts` checks the text with `^[0-9]+(\.[0-9]+)?$`, refuses an all-zero value, and counts decimals after stripping trailing zeros, mirroring exchange-service's rules. Limits are not compared in the browser: on the receive side the limit is in the send Asset and only exchange-service can tell, so both sides take the below-minimum (`CSW-EXC-0010`) and above-maximum (`CSW-EXC-0011`) refusals from its answer and show its message, which names the limit with its Asset. Codes `CSW-EXC-0008` and `0009` (should the local check ever disagree) show the server message too; `CSW-EXC-0012` and a 503 show "not available right now, try again later"; anything else shows a generic failure.

### Live updates
The form keeps the side the Guest typed on and the raw text of that field. After a 300 ms pause (a prop, so tests pass 0) it asks for an Estimate; each request gets its own `AbortController`, and the previous one is aborted when a new one starts, so a late answer cannot overwrite a newer one. The other field shows the answered amount; typing there makes it the entered side. Changing the send Asset to the current receive Asset swaps the pair. Limits are asked on every pair change through the `limits` route, and replaced by the minimum and maximum in each Estimate answer.

### Notice wording
"The Estimate is not a guarantee. Rates float, so the amount you receive is set when your deposit is exchanged and can be higher or lower than shown." The word "fee" appears nowhere on the page, which a test asserts.

## Risks / Trade-offs

- [Generator output changes with its version] → the version is pinned exactly; upgrading it regenerates and commits the client in the same change, and the drift test catches a forgotten regeneration.
- [Same-origin default fails when the API is hosted elsewhere without CORS] → stated in `harness.md`; the deployment ticket decides.
- [Server messages shown verbatim] → exchange-service's messages for the amount codes are Guest-facing by design (`BelowMinimumException`, `AboveMaximumException`); other codes get website wording.
