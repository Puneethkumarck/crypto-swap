# Design

## Context

The website (`website/`) is Next.js with the App Router: a root layout, a home page and the client-side exchange form. Server-rendered modules never call exchange-service; the exchange form calls it only from the browser through `src/api/guest-api.ts`. The only build-time setting so far is `NEXT_PUBLIC_EXCHANGE_API_URL`, declared as an input of `nextBuild` in `website/build.gradle`. Tests are Vitest with Testing Library in jsdom.

## Goals / Non-Goals

**Goals:**
- Six information pages, server-rendered with no data fetching, reachable from a footer in the root layout.
- A support form that builds a `mailto:` link in the browser and touches no backend.

**Non-Goals:**
- The legal text, and any jurisdiction, licence, eligibility, fee or time-limit claim (#3 Out of Scope).
- A link to the legal pages from the exchange form (story 19 belongs to the review step of the creation flow).
- A KYC upload form or a response-time promise (#3 Out of Scope).
- Checking an Exchange ID's format or existence.

## Decisions

- **Routes.** `/how-it-works`, `/faq`, `/terms`, `/privacy`, `/aml-kyc`, `/support`, each a `page.tsx` under `src/app/` exporting `metadata` with its title. Short, lower-case paths a Guest can type.
- **Footer in the root layout.** `src/site/SiteFooter.tsx` is a server component rendered after `{children}` in `layout.tsx`, so every page, the home page included, gets it. A navigation list in each page was the alternative and would drift.
- **One placeholder notice.** `src/site/LegalPlaceholder.tsx` renders the notice as `role="note"` with one fixed sentence; the three legal pages use it, so the marking cannot differ between them and tests assert the same text on each.
- **Support address as a build input.** `src/support/support-email.ts` holds `supportEmail(configured)` (trims; blank or unset gives `support@crypto-swap.example`) and `SUPPORT_EMAIL = supportEmail(process.env.NEXT_PUBLIC_SUPPORT_EMAIL)`. The direct `process.env.NEXT_PUBLIC_…` reference is what Next inlines at build time. No ADR or issue names an address; the `.example` top-level domain is reserved (RFC 2606), so an unconfigured build can never deliver a Guest's KYC documents to a stranger. `website/build.gradle` declares it as an input of `nextBuild`, as for the API URL. Hard-coding an invented domain was rejected for that reason; handing off was rejected because the value is configuration, not architecture, and #38 will reuse the same module.
- **Mail link as a pure function.** `supportMailto(address, { message, exchangeId })` in `src/support/support-mailto.ts` returns `mailto:<address>?subject=…&body=…`, encoding each value with `encodeURIComponent` (`URLSearchParams` would turn spaces into `+`, which mail clients show literally) and writing line breaks as CRLF (RFC 6068). The Exchange ID is trimmed; when present it is the subject `Exchange <id>` and closes the body as `Exchange ID: <id>`; otherwise the subject is `Support request`.
- **Only the form is client code.** `src/support/SupportForm.tsx` starts with `'use client'`; it validates the message and calls an `openMailto` prop that defaults to `window.location.assign`. Tests pass a spy, since jsdom does not navigate. The page itself stays a server component. No server action or route handler is added, so nothing but the Guest's mail client sees the message.
- **Copy.** Uses `CONTEXT.md` terms (Exchange, Estimate, Deposit Address, Recipient Address, Refund Address, Status) and states only what the ADRs and #3 decide: the four Assets, floating rates with a pause when a fresh Estimate drifts too far (ADR-0003), expiry of an unfunded Exchange, screening and verification by email (stories 61 to 63), refunds less network fees (ADR-0004), the Exchange ID safe to share and the private link not (ADR-0009).

## Risks / Trade-offs

- [A deployment forgets `NEXT_PUBLIC_SUPPORT_EMAIL`] → the placeholder address is visibly not real and undeliverable; `harness.md` names the variable beside the API URL.
- [Copy on How it works and the FAQ drifts from later decisions] → it states only what the ADRs and #3 decide, so a change to them is the place to revisit it.
- [The expiry and the drift threshold are configuration (#3, story 77)] → the copy names neither figure; it points to what the Exchange's own pages show.
- [A Guest without a mail client sees nothing happen] → the address is also shown as text and a link on the same page.
