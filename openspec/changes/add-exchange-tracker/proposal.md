# Proposal

## Why

A Guest who closed the page has no way back to an Exchange other than retyping its URL (#15, parent #3 stories 37 and 38). The website already keeps each created Exchange and its action secret in the browser (#13) and carries the secret in the private link's fragment, but nothing reads either: the status page is read-only even when opened with the private link, so the Guest could not act on the Exchange once acting exists (#31, #32).

## What Changes

- A tracker page at `/track`: a field that takes an Exchange ID (or a pasted private link) and opens its status page, and a list of the Exchanges created in this browser, read from browser storage only and never from exchange-service.
- Every page's footer links the tracker.
- The status page holds the action secret when it has one: from the private link's `#secret=` fragment first, otherwise from the Exchange kept in this browser. With a secret it no longer calls itself read-only and says the Guest can act on the Exchange here. Without one it stays read-only, as today.
- A private link opened in a browser that did not create the Exchange is not written to that browser's storage, so the tracker there lists only the Exchanges created there (ADR-0009).
- Non-goal: no action is added. The guest API has no route that takes the action secret yet; approving or declining a new Estimate (#32) and giving a Refund Address (#31) come with their issues and use the secret the status page now holds.

## Capabilities

### New Capabilities

- `exchange-tracker`: the tracker page: opening an Exchange by its Exchange ID or private link, listing the Exchanges created in this browser from browser storage, and the footer link to it.

### Modified Capabilities

- `exchange-status-page`: the read-only requirement now applies only when the page has no action secret; a new requirement covers the page opened with the private link, or for an Exchange this browser created, which holds the secret and can act.

## Impact

- `website/`: a new `/track` route and a client tracker component; `exchange-store.ts` gains a validated read of the kept Exchanges; a private-link module shared by the creation flow, the tracker and the status page; `ExchangeStatus.tsx` resolves the secret; `SiteFooter.tsx` links the tracker.
- No change to exchange-service, its OpenAPI document or the generated client. No new npm library.
- `docs/agents/harness.md`: the website row of the layout table.
