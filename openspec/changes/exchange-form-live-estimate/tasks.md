# Tasks

## 1. Generated client

- [x] 1.1 Add `@hey-api/openapi-ts` exactly pinned, `openapi-ts.config.ts`, the `generate:api` script, and commit the generated `src/api/generated/`; verify `npm ci` and `tsc` pass
- [x] 1.2 Leave `src/api/generated/` out of Prettier and ESLint; refuse direct `fetch` with ESLint outside it; verify a sample direct `fetch` fails lint (unit test linting a snippet)
- [x] 1.3 Write the drift test that regenerates into a temp directory and compares with the committed client, naming `npm run generate:api`; verify it passes, and fails after editing a committed generated file
- [x] 1.4 Declare the OpenAPI document as an input of the website's npm check tasks and `nextBuild`, and `NEXT_PUBLIC_EXCHANGE_API_URL` as an input property of `nextBuild`; verify with `./gradlew :website:nextBuild --dry-run` style run and a configuration that still passes `make fast`

## 2. API wrapper and amount rules

- [x] 2.1 Write `src/api/guest-api.ts` test-first: base URL, narrowed Assets, pairs, limits and Estimate, failures carrying the `ApiError` code and message, no answer, abort; verify its unit tests
- [x] 2.2 Write `src/exchange/amount.ts` and the network labels test-first (positive plain decimal, decimals without trailing zeros, labels for native coins and ERC-20 tokens); verify its unit tests

## 3. Exchange form

- [x] 3.1 Write `ExchangeForm` (`'use client'`) test-first against a stubbed `fetch`: loading, pickers with network labels and listed pairs, limits per pair, Estimate on either side, pair change with an amount, stale answers, inline refusals local and from the server, Venue unavailable, cleared field, notice and no fee text, load failure; verify its unit tests
- [x] 3.2 Wire `app/page.tsx` to read `send` and `receive` from the link and pass them to the form, with fallback to BTC to ETH; update the page test; verify unit tests
- [x] 3.3 Style the form so it fits 360 px to desktop widths without horizontal scroll; verify by `make check` (production build) and a look at the CSS rules

## 4. Docs and gate

- [x] 4.1 Update `docs/agents/harness.md` (website layout row, action-secret scope, generated-client drift check, base URL input); verify the text matches the config
- [x] 4.2 Run `make check`; verify it exits 0

## Workflow follow-up

- Review with fresh agents, record learnings, archive the change, open and merge the pull request (work-issue steps 4 to 8).
