# Proposal

## Why

The website's home page is still a placeholder, so a Guest cannot see what an exchange would give them. Issue #9 puts the exchange form on the home page: a Guest picks the pair, types an amount on either side and sees the Estimate, with the pair's minimum and maximum, before giving any details. exchange-service already answers Assets, pairs, limits and Estimates on its guest routes (#8), and the skeleton (#6) is in place.

## What Changes

- The home page carries the exchange form: a send and a receive Asset picker, each Asset labelled with its network (BTC on Bitcoin, ETH on Ethereum, USDT on ERC-20, USDC on ERC-20), an amount field on each side, the pair's minimum and maximum, and a notice that the Estimate is not a guarantee. No fee line.
- Typing an amount on either side asks exchange-service for an Estimate and fills the other side; changing the pair asks again and refreshes the limits. Answers that arrive out of order never overwrite a newer one.
- An amount that is not a positive plain decimal or has more decimal places than its Asset is refused inline before any call; an amount outside the limits is refused inline from exchange-service's answer. What the Guest typed stays in the field.
- A link such as `/?send=btc&receive=eth` opens the form with that pair chosen; a link with an unknown or same-Asset pair falls back to the default pair.
- The website calls exchange-service only through a TypeScript client generated from the committed OpenAPI document `exchange-service/openapi/guest-api.json`. The generated client is committed; a unit test regenerates it and fails when the committed copy differs, naming the command that updates it. A lint rule refuses direct `fetch` calls in website code.
- The generated client's directory is left out of Prettier and ESLint, which also exempts it from the action-secret rule, as the #6 notes asked; `harness.md` says so.
- The base URL of exchange-service is a build input (`NEXT_PUBLIC_EXCHANGE_API_URL`, empty by default, meaning the page's own origin) declared on the Gradle `nextBuild` task.

## Capabilities

### New Capabilities
- `exchange-form`: the Guest's exchange form on the website: pair pickers with networks, the live Estimate on either side, limits, inline amount refusals, the not-a-guarantee notice and pair links.

### Modified Capabilities
- `website`: the home page carries the exchange form instead of a placeholder; the website calls exchange-service only through the generated client, checked for drift; the action-secret rule leaves out the generated client's directory.

## Impact

- `website/`: new `src/api/` (generated client and a thin wrapper), `src/exchange/` (form component and amount rules), `openapi-ts.config.ts`, updated `page.tsx`, styles, ESLint, Prettier and Gradle inputs; new exact-pinned dev dependency `@hey-api/openapi-ts`.
- `docs/agents/harness.md`: layout, action-secret scope and the new drift check.
- No change to any backend service or to the OpenAPI document.
