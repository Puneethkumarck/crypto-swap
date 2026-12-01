# Proposal

## Why

A Guest has no account and no one to ask, so the website has to explain how an Exchange works, say plainly that no sign-up does not mean no checks, and give a way to reach support (#16, parent #3). The Terms of Service, Privacy Policy and AML/KYC policy must exist as pages so the exchange form can link to them later, even though their text depends on a jurisdiction not yet chosen.

## What Changes

- A site footer on every page, linking to How it works, FAQ, Terms of Service, Privacy Policy, AML/KYC policy and Support.
- A How it works page and an FAQ page, both saying that no sign-up does not mean no checks and that a deposit must be sent on the network shown.
- Terms of Service, Privacy Policy and AML/KYC policy pages carrying one clearly marked placeholder notice and placeholder text.
- A Support page that gives the support email address and a form taking a message and an optional Exchange ID; sending it opens the Guest's mail client with a message addressed to support. It calls no backend route.
- The support email address is a build input, `NEXT_PUBLIC_SUPPORT_EMAIL`, like `NEXT_PUBLIC_EXCHANGE_API_URL`; unset, the build uses the reserved placeholder `support@crypto-swap.example`, because no address has been decided.

## Capabilities

### New Capabilities

- `information-pages`: the website's pages that explain crypto-swap and reach support: the footer that links them, How it works, FAQ, the three legal pages and the Support page with its mail form.

### Modified Capabilities

None. The existing `website` requirements (English, device-width viewport, no horizontal scrolling, production build) apply to the new pages unchanged.

## Impact

- `website/src/app/`: five new routes (`how-it-works`, `faq`, `terms`, `privacy`, `aml-kyc`) and `support`; the root layout gains the footer.
- `website/src/site/` (footer, legal placeholder notice) and `website/src/support/` (support address, mail link, form).
- `website/build.gradle`: `NEXT_PUBLIC_SUPPORT_EMAIL` declared as an input of `nextBuild`.
- `docs/agents/harness.md`: the website row names the new build input.
- No backend, API or OpenAPI change.
