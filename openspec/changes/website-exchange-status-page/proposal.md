# Proposal

## Why

A Guest who has created an Exchange, or anyone they share its Exchange ID with, needs somewhere to watch its Status (#14, parent #3 stories 4, 30, 32 and 92). exchange-service already answers `GET /v1/guest/exchanges/{exchangeId}` (#12) and the website's generated client has the call, but no page uses it.

## What Changes

- A status page at `/exchanges/{exchangeId}` that reads the Exchange through the generated client from the browser, never while the server renders, and polls it so the Status updates without a reload.
- In Waiting it shows the deposit instructions (the amount and coin to send, the network, the Deposit Address and the deadline from the answer) and says detection can take a few minutes after sending.
- Opened with the Exchange ID alone, it is read-only and says that the private link saved at creation, or the link in our email, is needed to act (ADR-0009). Detecting a saved link and the actions themselves come with #13 and #15 and later Status tickets.
- An Exchange ID exchange-service does not know, or a path that is not an Exchange ID, shows a clear not-found message.
- `src/api/guest-api.ts` gains a read of one Exchange, and its failures gain a "not found" kind for a 404.

## Capabilities

### New Capabilities

- `exchange-status-page`: the Guest's status page for one Exchange, reached by its Exchange ID: what it shows for each Status, how it stays current, and what it says when the Exchange cannot be shown.

### Modified Capabilities

None. The website capability's rules (generated client only, no fetch outside it, page widths, action secret in client code) apply to the new page unchanged.

## Impact

- `website/src/app/exchanges/[exchangeId]/` (new route), `website/src/exchange-status/` (new client component and helpers), `website/src/api/guest-api.ts`, `website/src/exchange/ExchangeForm.tsx` (handles the new failure kind and renders the shared Estimate notice), `website/src/site/guest-warnings.tsx` (the Estimate notice, now shared by the form and the status page), `website/src/test/fake-exchange-service.ts`, `website/src/app/globals.css`.
- No change to exchange-service, its OpenAPI document or the generated client.
- `docs/agents/harness.md`'s website row names the status page.
