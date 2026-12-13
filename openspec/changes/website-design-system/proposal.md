# Proposal

## Why

The Guest website takes deposits, yet its look is one hand-written stylesheet of hard-coded hex colours on `system-ui`, with no tokens, no dark theme and nothing written down for agents to follow (#216). A site that takes deposits needs an identity of its own that no other company's site shares, and it needs contrast and focus states that hold in both light and dark.

## What Changes

- Add `DESIGN.md` at the repo root in the nine-section Stitch format (theme, colours and roles, typography, components, layout, depth, do's and don'ts, responsive behaviour, agent prompt guide), with light and dark values and what is never borrowed. `docs/agents/harness.md` points agents to it.
- Add an ADR: the website has its own identity, other design systems are used for structure only, and the website targets WCAG 2.2 AA.
- Move every colour, font size, spacing and radius in `website/src/app/globals.css` into CSS custom properties, with a light set and a dark set chosen by `prefers-color-scheme`. The stylesheet stays one file.
- Set the site in Inter, self-hosted through `next/font` from a pinned npm package, so the browser makes no third-party request.
- Restyle the base elements, the footer, the exchange form (`/`), the status page (`/exchanges/[exchangeId]`) and the tracker (`/track`): a deep teal accent for the primary action and focus, 8px radius on buttons and inputs, 12px cards with no border on a tinted canvas, a 4px spacing base, tabular figures on amounts, and no decorative motion.
- Add a site header above every page holding only the "crypto-swap" wordmark as a link to `/`, with the accent on "swap" (decided with the user on 2026-12-13; the layout has no header today).
- Amounts are styled by CSS only: the existing markup keeps the amount and its Asset in one text node, so the amount line gets tabular figures and a larger size than its term. No page shows a fee, so there is no fee line (decided with the user on 2026-12-13).
- Add unit tests: the WCAG contrast of every declared token pair in both themes, no raw colour or length outside the token blocks, and axe checks of labels, roles and names on the form, status page and tracker.
- Restyle only: no copy, label, Asset label or class name changes on existing pages, and every existing website test passes unchanged.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `website`: gains requirements for the design tokens, the light and dark themes, text and UI contrast, visible focus states, the deposit QR code staying dark-on-white, and the site header's wordmark. Its existing requirements do not change.

## Impact

- `website/src/app/globals.css`, `website/src/app/layout.tsx`, a new `website/src/site/SiteHeader.tsx`, a font module, `website/vitest.setup.ts` (a stub for `next/font` under Vitest).
- `website/package.json` and `package-lock.json`: two exact devDependencies / dependencies, the Inter font package and `axe-core`.
- New `DESIGN.md`, a new ADR in `docs/adr/`, a pointer in `docs/agents/harness.md`.
- No service, API or copy changes. The information pages pick up the new base look; their own layouts follow in the next issue.
