# Tasks

## 1. Dependencies and font

- [x] 1.1 Add `@fontsource-variable/inter` and `axe-core` as exact versions with the Gradle-downloaded Node (`npm install --save-exact`, the font as a dependency, axe as a devDependency); verify `package-versions.test.ts` still passes
- [x] 1.2 Add `src/app/fonts.ts` (`next/font/local`, variable `--font-inter`) and mock `next/font/local` in `vitest.setup.ts`; verify `layout.test.tsx` passes unchanged with the font class on `<body>`

## 2. Tokens and themes

- [x] 2.1 Write `src/app/design-tokens.test.ts` first: it parses `globals.css`, fails on a raw hex/`rgb()`/`hsl()` colour or `px`/`rem`/`em` length outside the token blocks (`@media` preludes skipped), on `outline: none`/`0`, on a non-hex colour token, on a colour token missing from the light or the dark set, on a declared `contrast:` pair under 4.5:1 (`text`) or 3:1 (`ui`) in either theme, and on a colour token in no pair; verify it fails against today's stylesheet
- [x] 2.2 Rewrite `globals.css`: primitive and role tokens in `:root`, the dark colour set under `prefers-color-scheme: dark`, `color-scheme: light dark`, the declared contrast pairs, and every existing rule moved onto tokens with its selectors kept (the `.exchange-status` block keeps `overflow-wrap: anywhere;`); verify `design-tokens.test.ts`, `exchange-status-width.test.tsx` and `ExchangeTracker.test.tsx` pass
- [x] 2.3 Add to `design-tokens.test.ts` that `:root` declares `color-scheme: light dark`, that inputs, selects, textareas and buttons set background, colour and border from tokens, that `:focus-visible` draws an outline from `--color-focus`, that a `prefers-reduced-motion` block exists, and that `.qr-code` takes its background from QR tokens whose light and dark values are white and black; make them pass

## 3. Base look, header, footer and the money path

- [x] 3.1 Write `src/site/SiteHeader.test.tsx` first (a link to `/` named "crypto-swap", no heading), then add `SiteHeader` and render it in `layout.tsx` before `children`; verify the new test and `layout.test.tsx` pass, and confirm after `make check`'s `next build` that `website/build` holds the Inter woff2 and no external font URL
- [x] 3.2 Restyle the base elements (body on the canvas, Inter, headings, links, buttons with the accent fill and 8px radius, inputs and selects, focus ring) and the footer, by CSS only; verify the website unit tests pass unchanged
- [x] 3.3 Restyle the exchange form, review and created blocks, deposit instructions, status page and tracker (surface cards with a 12px radius and no border, warnings and errors from tokens, amounts with tabular figures and a larger semibold `dd` over a muted `dt`), by CSS only; verify the website unit tests pass unchanged

## 4. Accessibility checks

- [x] 4.1 Write `src/site/money-path-a11y.test.tsx`: axe (WCAG 2.0 to 2.2 A and AA tags) on the rendered exchange form, the status page in Waiting and the tracker reports no violation; one case runs axe on a low-contrast fixture and asserts `color-contrast` comes back incomplete, not violated or passed, to record that jsdom cannot check contrast; fix any violation by CSS or markup that leaves copy, labels and existing tests untouched, and verify the test passes

## 5. Documentation

- [x] 5.1 Write `DESIGN.md` at the repo root in the nine Stitch sections, listing every token with its light and dark value, the allowed contrast pairs, the wordmark, amounts (and the split amount/Asset target), the QR rule, motion, and what is never borrowed; verify every token in `globals.css` appears in it with a short script
- [x] 5.2 Write ADR-0032 (own identity, references for structure only, WCAG 2.2 AA for the website and what this slice checks) and add a `DESIGN.md` pointer to `docs/agents/harness.md` (Standards and Layout); verify the links resolve

## 6. Verification

- [x] 6.1 Run `make fast` and verify it exits 0 with no existing website test edited (`git diff origin/main --stat -- 'website/**/*.test.*'` lists only new test files)
- [x] 6.2 Commit
- [x] 6.3 Take before (from `origin/main`) and after screenshots of `/`, a status page and `/track` at 360px and 1280px in light and dark with headless Chrome against `next dev` and a stub of the Guest API; check that no page scrolls sideways at 360px; push them to a `pr-assets/216` branch for the PR body
