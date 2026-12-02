# Design

## Context

The website is a Next.js App Router site. Every call to exchange-service goes through `src/api/guest-api.ts`, the only module that imports the generated client, which narrows each optional field of the OpenAPI document and returns a `Result`. The exchange form (`src/exchange/ExchangeForm.tsx`) shows the pattern this page follows: a server page component that only passes URL values down, and a `'use client'` component that calls exchange-service in effects with an `AbortController`, tested in Vitest with `fakeExchangeService()` stubbing `fetch`.

The generated client already has `exchange` (`GET /v1/guest/exchanges/{exchangeId}`), answering `ExchangeResponse` (Exchange ID, Status, pair, side, amount to send, Estimate, Deposit Address, deadline). It carries the coin of each side but not its network; the network comes from `GET /v1/guest/assets`.

Nothing on the website creates an Exchange or a saved link yet: #13 adds creation and the private link carrying the action secret, #15 the tracker and opening a stored or saved link. This change does not define the link's shape.

## Goals / Non-Goals

**Goals:**
- The read-only status page of the five acceptance criteria of #14.
- A route and a data shape later tickets extend with actions and per-Status detail.

**Non-Goals:**
- Reading or detecting the action secret, in the URL or in browser storage (#13, #15). The page always shows the read-only notice; the ticket that makes the private link makes the page tell the two apart.
- The detail of each further Status (transaction hashes, Awaiting Approval choice, Refund Pending form, Verifying reason): later tickets.
- Copy buttons, QR code and time left on the deposit instructions: #13's deposit screen.

## Decisions

**Route `/exchanges/[exchangeId]`.** The plural path mirrors the API's resource (`/v1/guest/exchanges/{id}`) without colliding with it, since `/v1/guest/**` goes to exchange-service (ADR-0023). The page component awaits `params` (a Promise in this Next version, as `searchParams` is in the home page) and renders `<ExchangeStatus exchangeId=... />`. A query parameter (`/status?id=`) was the alternative; a path reads better when quoted to support and is what parent spec #3 calls "a URL that carries the Exchange ID".

**`getExchange` in `guest-api.ts`, and a `not found` failure kind.** The wrapper narrows every field the page shows; an answer missing one is `failed`, as for the other reads. `read()` maps a 404 carrying exchange-service's `CSW-EXC-0019` (no Exchange has the Exchange ID) to `{ kind: "not found" }`, so the page knows no other error code. Any other 404 says nothing about the Exchange: one without that body comes from something in between (a proxy, a page), and one with another code, such as `CSW-EXC-0003` for a route exchange-service does not have, comes from a path the request should not have reached. Both are `failed` and the page keeps trying; telling a Guest who may have deposited that their Exchange does not exist would be worse than waiting. The form never meets a 404 on its routes; its message switch treats it like `failed`. Status is narrowed to any non-empty string, not the document's enum, so a Status added to exchange-service first is shown by its own name (the same tolerance as `assetLabel`).

**Validate the UUID shape before calling.** An Exchange ID that is not a UUID (any version, any letter case) shows not-found with no call. It saves a round trip and keeps arbitrary path text out of the request path; exchange-service would answer 400 `CSW-EXC-0001`, which the page would otherwise have to treat as not-found.

**Polling: a `setTimeout` chain, not `setInterval`.** The next read is scheduled only after the previous answer arrives, so slow answers never pile up. One effect owns the loop and an `AbortController`; unmounting aborts the read in flight and clears the timer. The interval is a `pollMs` prop (default 10 seconds), as the form takes `debounceMs`, so tests run with 0 and need no fake timers. Polling stops at Finished and Refunded, which nothing follows, and at not-found. Failed and Expired keep polling: a failure can still be refunded and an expired Exchange can still take a late deposit (parent #3).

**Assets for the network label, read until they name the coin.** The page reads the Assets with the first Exchange read, and again with each later read until an answer lists the Exchange's coin to send; then it labels the coin with `assetLabel` and reads the Assets no more. The Assets read is not awaited with the Exchange read: the Status is shown and the next read is scheduled as soon as the Exchange answers, and no new Assets read starts while one is on its way. Deposit instructions are not shown without the network, because the site tells Guests to send only on the network shown with the Deposit Address (`NetworkWarning`); showing an address without it invites a deposit on the wrong network.

**Deadline in UTC.** `depositDeadline` is written as "3 December 2026, 14:05 UTC" from the parts of an `Intl.DateTimeFormat("en-GB", { timeZone: "UTC", hourCycle: "h23", ... })`, inside a `<time dateTime>`; assembling the parts keeps the text the same whatever separator a runtime's `dateStyle` puts between date and time. A value that is not a date is shown as it came. The Guest's own time zone would be friendlier but renders differently on the server and in the browser and in tests; UTC is unambiguous. No figure of the deposit window is written in copy (learning from #16).

**The read-only notice is always shown** while an Exchange is shown. The page has no code path that touches the action secret, so the `action-secret-in-client-only` rule has nothing to check here.

**State shape.** One `View` state: `loading`, `not found`, `unavailable` (no Exchange shown yet, retrying), or `shown` with the Exchange and a `stale` flag set when the last refresh failed. An `aborted` result is ignored. The view is kept with the Exchange ID it was read for, and a view for another ID reads as `loading`, so a client-side navigation between two status pages never shows the first Exchange's Deposit Address under the second ID.

**One Estimate notice.** The form's "not a guarantee" paragraph moves to `EstimateNotice` in `src/site/guest-warnings.tsx` (beside the other notices several pages share), and both the form and the status page render it, so the two never word it differently.

**Width.** A `.exchange-status` block sets `overflow-wrap: anywhere` so the Exchange ID and a long Deposit Address wrap at 360 px. jsdom computes no layout, so a unit test asserts the stylesheet carries the rule for the page's class.

## Risks / Trade-offs

- [A fixed 10-second poll on many open pages adds load on exchange-service] → reads are a single indexed lookup calling no other service (exchange-creation spec); stopping at final Statuses bounds it.
- [Until #13 lands, a Guest who holds the private link still sees the read-only notice] → no link exists before #13, which owns detecting it.
- [UTC is less familiar than local time] → the time is labelled "UTC"; #13's deposit screen adds the time left.
