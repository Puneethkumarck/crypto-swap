# Design

## Context

The website keeps each created Exchange as `{ exchange, actionSecret, createdAt }` under its Exchange ID in localStorage key `crypto-swap.exchanges` (`website/src/exchange/exchange-store.ts`, write only today). The private link `/exchanges/{id}#secret=<secret>` is built inline in `ExchangeFlow.tsx`. The status page (`ExchangeStatus.tsx`, a client component under a server `page.tsx`) never reads a secret. ESLint's `action-secret-in-client-only` rule rejects any reference to the action secret outside a `'use client'` module (ADR-0012). The guest API has no route that takes the secret yet.

## Goals / Non-Goals

**Goals:**
- Read the kept Exchanges safely: storage that throws, unparsable text or malformed entries never break the tracker.
- One place that builds and parses private links, used by the creation flow, the tracker and the status page.
- The status page holds the secret (in client state only) so #31 and #32 can send it with their actions.

**Non-Goals:**
- Any action form or button on the status page (#31, #32).
- Refreshing the listed Exchanges' Status from exchange-service: the list is browser storage only.
- Removing an Exchange from the list, or keeping on another device a private link opened there.
- Stripping the fragment from the address bar after reading it: a reload or bookmark of the private link must keep working.

## Decisions

**The list links to `/exchanges/{id}` without the secret; the status page finds the secret in storage.** The alternative, linking to the private link with `#secret=`, puts the secret in every list href, where it is copied by "copy link address" and shown in the status bar. Looking the secret up by Exchange ID on the status page also gives the creating browser the ability to act when the Guest enters the ID by hand, which ADR-0009 allows ("the website keeps it in the browser that created the Exchange").

**Order: the fragment, then storage.** A well-formed fragment is what the Guest opened explicitly, so it wins over a kept secret. A malformed fragment is ignored, as if absent, so it falls through to storage and then to read-only.

**Well-formed secret: `^[A-Za-z0-9_-]{43}$`**, the base64url of 32 bytes that `creation-secrets.ts` makes. Anything else cannot be a secret the website made, so the page does not claim it can act with it.

**A private link opened elsewhere is not stored.** The tracker lists "the Exchanges created in this browser" (#15), and storing the link would also need the Exchange's answer and a creation time the page does not have.

**The tracker opens a page with `window.location.assign`**, as the support form opens the mail app: a whole-page load of a path whose fragment no browser sends, so no server sees the secret, just as when the Guest opens the saved link. The opener is a prop, so tests record the path instead of navigating. Next's router was the alternative; it needs an app-router context the unit tests would have to mock, and gains nothing for a single navigation.

**Pasted links are parsed with `URL`**, any origin, path `/exchanges/{uuid}` (optionally with a trailing slash), fragment `secret=<well-formed>`; only the path and fragment are reused, so a link from another host still opens on this origin. A link whose fragment secret is malformed opens without it.

**Reads happen only in the browser.** The status page reads `window.location.hash` and localStorage through `useSyncExternalStore` (hook `useActionSecret`), whose server snapshot is null, so the server render and hydration hold no secret; it subscribes to `hashchange`, so a fragment changed while the page is open is picked up. The tracker reads storage the same way, with an undefined server snapshot, so its server render lists nothing; it subscribes to the `storage` event, so an Exchange another tab creates appears. `keptExchanges()` answers the same array while the stored text is unchanged, as `useSyncExternalStore` needs a stable snapshot.

**Modules.** `src/exchange/private-link.ts` (`'use client'`): `isExchangeId`, `isActionSecret`, `privateLinkPath`, `secretFromFragment`, `parseTrackerEntry`. `src/exchange-status/use-action-secret.ts` (`'use client'`). `exchange-store.ts` gains `keptExchanges()` (sorted newest first, validated, `null` when storage refuses) and `keptActionSecret(exchangeId)`. `src/tracker/ExchangeTracker.tsx` (`'use client'`) under the server route `src/app/track/page.tsx`, which never names the secret.

## Risks / Trade-offs

- [A stored entry from an older shape lacks a field] → `keptExchanges()` drops any entry without a string Exchange ID, a well-formed secret, a send amount and a receive asset; tested with a malformed entry beside a good one.
- [localStorage access throws (blocked site data)] → the read returns `null`, the tracker says it cannot list Exchanges and the ID field still works; the status page falls back to read-only; both tested.
- [The page claims it can act with a secret that exchange-service would refuse] → only exchange-service can check the secret, and no route takes it until #31 and #32. The copy says only that the Guest can act on the Exchange here when it asks for their answer and not to share the link; it does not say the link was checked, and the page shows no button or form (tested in `ExchangeStatus.test.tsx`).
- [A Guest types the Exchange ID in capitals in the browser that created it] → the kept secret is looked up ignoring letter case, as a UUID names the same Exchange either way; tested in `exchange-store.test.ts`.
- [A stored entry carries an Exchange ID that is not a UUID, which would go into a link] → `keptExchanges()` leaves it out; tested.
