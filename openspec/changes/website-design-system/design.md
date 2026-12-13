# Design

## Context

See proposal.md for why. Today `website/src/app/globals.css` holds about 450 lines of BEM-named rules with hard-coded hex values and `system-ui`. The layout (`layout.tsx`) renders `{children}<SiteFooter />` and nothing else. Three constraints shape the work:

- `layout.test.tsx` expects the markup to start with `<html lang="en">` and expects `<p>content</p><footer class="site-footer">` to sit side by side. So the font class goes on `<body>`, and the header goes before `children` with no wrapper around the two.
- `exchange-status-width.test.tsx` and `ExchangeTracker.test.tsx` read `src/app/globals.css` by path and match a regex on flat blocks such as `.exchange-status { … overflow-wrap: anywhere; }`. The file stays one file, and those blocks keep their selectors and declarations.
- `next/font/local` is an empty module at runtime: the SWC transform in `next build` replaces the call. Under Vitest, importing it leaves `localFont` undefined.

The issue fixes the visual decisions (Inter, a deep teal accent, 8px and 12px radii, a 4px base, both themes from `prefers-color-scheme`, tabular figures, no decorative motion, restyle only). The user decided two more on 2026-12-13: amounts are styled by CSS only, and a wordmark header is added.

## Goals / Non-Goals

**Goals:**

- One token layer: the design system and the stylesheet name the same tokens.
- Checks that fail when a later change breaks the tokens, the contrast or the labels, so the design system holds without a reviewer.

**Non-Goals:**

- The information pages' own layouts (next issue). They pick up base elements and tokens only.
- A theme toggle, stored preferences, or a component library.
- Visual regression tests. Screenshots go in the PR by hand, because jsdom lays nothing out.
- Splitting an amount from its Asset label in the markup. `DESIGN.md` records the target style for a later issue.

## Decisions

### Tokens: two layers in one `:root`, with a dark override

The stylesheet opens with primitive scales (`--space-1` … `--space-16` on a 4px base, `--radius-control: 8px`, `--radius-card: 12px`, font sizes, layout widths, border widths) and role colours (`--color-canvas`, `--color-surface`, `--color-text`, `--color-text-muted`, `--color-border-control`, `--color-accent`, `--color-accent-text`, `--color-on-accent`, `--color-focus`, `--color-danger`, `--color-warning-surface`, `--color-warning-border`, `--color-qr-dark`, `--color-qr-light`, …). `@media (prefers-color-scheme: dark) { :root { … } }` redeclares every colour role, and nothing else. `:root` sets `color-scheme: light dark`, and every input, select, textarea and button sets its own background and colour from tokens, so form controls do not stay white in dark mode.

Rules use role tokens only. Lengths in an `@media` condition cannot be `var()`, so the raw-value test skips `@media` preludes. The page has none today, and the design adds none.

*Alternative:* Tailwind or CSS modules. Rejected: either changes class names and the DOM, which the issue forbids.

### Declared contrast pairs live in the stylesheet as a comment the test parses

Each pair is written as `/* contrast: text --color-text on --color-canvas */` beside the tokens: `text` needs 4.5:1, and `ui` (control borders, the focus ring) needs 3:1. The Vitest test (`design-tokens.test.ts`) reads `globals.css`, takes each colour token's light and dark values (hex only, which the test enforces), and computes the WCAG 2.x relative-luminance ratio for each pair in each theme. It fails on any pair under its threshold, and on any colour token that no pair names, so the test cannot pass with nothing in it. The QR tokens are paired with each other as `ui`.

*Alternative:* a TypeScript token file that generates the CSS. Rejected: a second source of truth, and a build step for one stylesheet.

### Accent: deep teal, tuned per theme

The light theme uses `#0f766e` as the button fill, with white text (about 5.5:1), and as the link colour on the canvas. The dark theme uses a lighter teal (around `#2dd4bf`) for links and focus on the dark canvas, and the button fill takes dark text. The test finds the exact values. Teal is clear of Wise lime, Stripe indigo, Binance yellow, Coinbase blue and Kraken purple.

### Inter through `next/font/local` from `@fontsource-variable/inter`

`src/app/fonts.ts` calls `localFont` with the variable woff2 from the pinned package (`node_modules/@fontsource-variable/inter/files/inter-latin-wght-normal.woff2`) and exposes `variable: "--font-inter"`. `layout.tsx` puts the class on `<body>`, so `--font-inter` exists from `<body>` down, not on `:root`. The `body` rule reads it there (`var(--font-inter, var(--font-family-fallback))`), because a `:root` token that referred to it would resolve to nothing. The build copies the file into `_next/static/media`, so `next build` and the browser make no network call for it. `vitest.setup.ts` mocks `next/font/local` to return a fixed `className` and `variable`.

*Alternative:* `next/font/google`. Rejected: `next build` fetches from Google, which the gate may not reach, and the issue rules out third-party requests. A committed woff2 also works, but the npm package carries its licence and version with it.

### Site header

`src/site/SiteHeader.tsx` renders `<header class="site-header"><a class="site-header__wordmark" href="/">crypto-<span>swap</span></a></header>`. The accessible name stays "crypto-swap". It uses Next `Link`, as the footer does, and holds no heading.

### Cards on a tinted canvas

The body takes `--color-canvas`, a lightly tinted neutral. The blocks a Guest acts on take `--color-surface` and `--radius-card`, and lose their grey border: `.exchange-form__side`, `.review`, `.created`, `.deposit`, `.exchange-status__deposit`, the status summary (`.exchange-status > .exchange-status__details`) and `.exchange-tracker__list li`. In dark mode the surface is lighter than the canvas, so depth comes from the tone and not from a shadow. Form controls keep a visible border (`--color-border-control`, 3:1 against the surface) because WCAG 1.4.11 needs one.

### Amounts

`font-variant-numeric: tabular-nums` applies to `.review__details dd`, `.deposit__details dd`, `.exchange-status__details dd`, `.exchange-form__limits dd` and the amount inputs. The `dd` of a details list is set one step larger and semibold, above its smaller muted `dt`. The markup is unchanged and gives an amount's `dd` no class of its own, so the other values in the same list (Status, Network, the deadline) take the same style. An address in a `dd` keeps the code size at regular weight, and a copy button keeps the body size.

### Focus and motion

`:focus-visible` on `a, button, input, select, textarea, summary` draws a 2px outline in `--color-focus` with a 2px offset, and no rule sets `outline: none`. The stylesheet has no transitions or animations. A `prefers-reduced-motion: reduce` block sets `scroll-behavior: auto`, so any motion added later starts from a respected default. The raw-value test also refuses `outline: none` and `outline: 0`.

### axe in Vitest

`axe-core` becomes an exact devDependency. `money-path-a11y.test.tsx` renders `ExchangeFlow` (with the fake exchange service), `ExchangeStatus` in Waiting and the tracker, and runs `axe.run(container, { runOnly: ["wcag2a", "wcag2aa", "wcag21aa", "wcag22aa"] })`. It expects no violations. Under jsdom axe cannot compute colour contrast, because it has no layout and no `elementsFromPoint`. It reports `color-contrast` as incomplete, not as passed. A test case proves this on a deliberately low-contrast fixture, so the gap is recorded, and the token test covers contrast.

### `DESIGN.md` and the ADR

`DESIGN.md` at the repo root follows the nine Stitch sections and lists every token with its light and dark value. It says what is never borrowed (Wise Sans, lime `#9fe870`, pill buttons, sage bands, Söhne, indigo `#533afd`, the gradient mesh, any crypto exchange's look) and records the split amount and Asset style as the target. ADR-0032 records our own identity, references for structure only, and WCAG 2.2 AA for the website. It scopes AA to what this slice checks, and notes target size (2.5.8) as met by the control padding tokens. `harness.md` gets a row in Layout and a line in Standards that point to `DESIGN.md`.

## Risks / Trade-offs

- [The restyle changes a test's markup expectation] → Only CSS, `layout.tsx` and the new header change. The full website suite runs in `make fast` with no test edited (task 6.1).
- [The dark theme leaves a native control white] → Every control sets its background, colour and border from tokens, and `color-scheme` is declared. A unit test asserts both from the stylesheet (task 2.3), and a dark screenshot shows it (task 6.3).
- [Long strings widen the page at 360px] → The `overflow-wrap` rules stay. The width tests stay unchanged, and a 360px screenshot shows each page (task 6.3).
- [The font mock hides a broken `next/font` call] → `next build` in `make check` runs the real transform, and task 3.1 checks that the build output holds the woff2.
- [Contrast passes in the test but the page uses an undeclared pair] → The raw-value test makes every colour a token, and the pair test makes every token appear in a pair. A pair that is used but not declared is still possible, so `DESIGN.md` lists the allowed pairs for review.
