# Tasks

## 1. Reading an Exchange through the generated client

- [ ] 1.1 Add an Exchange read to `fakeExchangeService` (`/v1/guest/exchanges/{id}` by path prefix, with an `exchangeBody` fixture) and verify the existing guest-api tests still pass
- [ ] 1.2 Test first, then add `getExchange(exchangeId, signal)` to `src/api/guest-api.ts`, narrowing every field the page shows, and map a 404 to the failure kind `not found`; verify `guest-api.test.ts` covers the read, a missing field, a 404 and the requested path
- [ ] 1.3 Handle `not found` in `ExchangeForm`'s failure message like `failed` and verify `make fast` type-checks the exhaustive switch

## 2. The status page

- [ ] 2.1 Test first, then add the Status names and the UTC deadline format (`src/exchange-status/status-label.ts`, `deadline.ts`), verifying unit tests for every listed Status, an unknown Status and a deadline
- [ ] 2.2 Test first, then build the `'use client'` `ExchangeStatus` component: loading, shown (Exchange ID, Status, amounts with the Estimate notice, read-only notice), Waiting deposit instructions with the network, detection note and deadline, no instructions outside Waiting or without the Assets, not-found (404 and non-UUID with no call), first-read failure; verify `ExchangeStatus.test.tsx` covers each scenario of the spec's shown, Waiting, read-only and not-found requirements
- [ ] 2.3 Test first, then add polling with a `pollMs` prop: Status change without reload, stop at Finished, Refunded and not-found, keep the last Exchange with a stale notice on a failed refresh and clear it on recovery, Assets read again until known, no read after unmount; verify the polling tests pass
- [ ] 2.4 Add the route `src/app/exchanges/[exchangeId]/page.tsx` with its metadata, and verify `page.test.tsx` shows the server render calls nothing and the client asks for the URL's Exchange ID
- [ ] 2.5 Add the `.exchange-status` styles with `overflow-wrap: anywhere` and verify a unit test asserts the stylesheet rule for the page's class

## 3. Documentation and checks

- [ ] 3.1 Name the status page and its route in `docs/agents/harness.md`'s website row and verify the row reads correctly
- [ ] 3.2 Run `make check` and verify it exits 0, including the website's production build of the new dynamic route

## Workflow follow-up

- Review, learnings, archive, pull request and merge run as later stages of `/work-issue`.
