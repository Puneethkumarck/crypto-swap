# Tasks

## 1. Private links and the kept Exchanges

- [x] 1.1 Add `website/src/exchange/private-link.ts` (`'use client'`) with `privateLinkPath`, `secretFromFragment` (well-formed 43-character base64url only) and `parseTrackerEntry` (Exchange ID, private link, status page address, anything else refused), test-first in `private-link.test.ts`; verify with `./gradlew :website:unitTest`
- [x] 1.2 Build the private link in `ExchangeFlow.tsx` with `privateLinkPath`; verify `ExchangeFlow.test.tsx` still passes unchanged
- [x] 1.3 Add `keptExchanges()` (newest first, malformed entries and unparsable text dropped, `null` when storage throws) and `keptActionSecret(exchangeId)` to `exchange-store.ts`, test-first in `exchange-store.test.ts`; verify with `./gradlew :website:unitTest`

## 2. The status page holds the action secret

- [x] 2.1 Test-first in `ExchangeStatus.test.tsx`: a well-formed `#secret=` makes the page say the Guest can act and drop the read-only notice; a malformed or empty fragment stays read-only; a kept secret is used without a fragment; the fragment wins over a kept one; storage that throws stays read-only; opening the private link writes nothing to storage; no read request carries the secret. Implement in `ExchangeStatus.tsx` through a `useActionSecret` hook (tested in `use-action-secret.test.ts`) that reads the hash and storage only in the browser and follows `hashchange`; verify with `./gradlew :website:unitTest`
- [x] 2.2 Extend `src/app/exchanges/[exchangeId]/page.test.tsx` so the server render carries no secret while a fragment and a kept secret exist; verify with `./gradlew :website:unitTest`

## 3. The tracker page

- [x] 3.1 Test-first in `src/tracker/ExchangeTracker.test.tsx` (with the page opener passed as a prop): an Exchange ID, trimmed, opens `/exchanges/{id}`; a pasted private link opens with its fragment; a status page address opens without one; `abc` and an empty entry are refused with nothing opened; the list shows kept Exchanges newest first with ID, amount sent, coin to get and UTC creation date, no Status and no secret anywhere in the DOM, linking to `/exchanges/{id}`; nothing kept, storage refused and a malformed entry each behave as the spec says; no `fetch` is made. Implement `ExchangeTracker.tsx`; verify with `./gradlew :website:unitTest`
- [x] 3.2 Add the server route `src/app/track/page.tsx` with a test that its server render reads no storage, calls no service and lists nothing; style the list so long IDs wrap in `globals.css`; verify with `./gradlew :website:unitTest` and `make fast` (ESLint action-secret rule)
- [x] 3.3 Link "Track an Exchange" to `/track` from `SiteFooter.tsx`, test-first in `SiteFooter.test.tsx`; verify with `./gradlew :website:unitTest`

## 4. Documentation and the gate

- [x] 4.1 Update the website row of `docs/agents/harness.md` for the tracker, the private-link module and the status page's secret; verify by reading the row against the code
- [x] 4.2 Run `make check` and verify it exits 0, then commit and push
- [x] 4.3 Review fixes: the tracker field has no `name`, so a submit before hydration carries no entry (test in `src/app/track/page.test.tsx`); widen the action-secret review matter in `harness.md` and `eslint-rules/index.js` to the `useSyncExternalStore` client snapshot and to server-rendered forms
