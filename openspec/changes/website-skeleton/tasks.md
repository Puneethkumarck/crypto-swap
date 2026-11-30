# Tasks

## 1. Website build in the composite

- [ ] 1.1 Add `nodeVersion` and `nodeGradlePluginVersion` to the root `gradle.properties`; create `website/settings.gradle`, `website/build.gradle` and the `website/gradle.properties` symlink; add `includeBuild 'website'`; verify `make fast` passes and a second run prints `Reusing configuration cache`
- [ ] 1.2 Create the Next.js app skeleton (`package.json` with exact versions, `package-lock.json`, `tsconfig.json`, `next.config.ts`, ESLint flat config, Prettier config, Vitest config, `.gitignore` entries for `node_modules`, `.next` and `website/.gradle`); verify `npm ci` through the build succeeds with the downloaded Node
- [ ] 1.3 Wire `spotlessApply` (Prettier write), `fast` (Prettier check, ESLint, `tsc --noEmit`, Vitest) and `check` (`fast` + `next build`) with declared inputs and outputs; verify each fails on a deliberate violation (unformatted file, lint error, type error, failing test) and that a warm `make fast` reports the website tasks up to date
- [ ] 1.4 Add the Vitest test that fails on a version range in `package.json`; verify it fails on a `^` range and passes on the committed file

## 2. Home page

- [ ] 2.1 Write tests first for the home page (heading names crypto-swap) and the root layout (`lang="en"`, exported viewport at device width, initial scale 1); then add `src/app/layout.tsx`, `src/app/page.tsx` and fluid CSS; verify the tests pass
- [ ] 2.2 Take screenshots at 375 and 1280 pixels wide from the production build with a one-off Playwright run, outside the repo; verify the heading is visible and `scrollWidth` ≤ `innerWidth` at both widths, and keep the result for the pull request

## 3. Action-secret rule

- [ ] 3.1 Write `RuleTester` cases first (server module with an `actionSecret` identifier, with an `action-secret` import, client module with both, unrelated names); then implement `crypto-swap/action-secret-in-client-only` and enable it in the ESLint config; verify the cases pass
- [ ] 3.2 Commit the violating sample under `website/eslint-rules/samples/`, excluded from lint, `tsc` and the Next build, with a test that lints it and asserts the rule's error; verify `make fast` passes, and that it fails when the same code is put in `src/app/`

## 4. Harness and docs

- [ ] 4.1 Extend `.claude/hooks/format-after-edit.sh` to website source files; verify that editing a badly formatted `website/src/app/page.tsx` leaves it formatted
- [ ] 4.2 Add npm and Node caching to `.github/workflows/check.yml`, keyed on the lockfile and `gradle.properties`
- [ ] 4.3 Update `docs/agents/harness.md` (layout, prerequisites, commands-today table, versions note, hooks, the action-secret row); verify every command it states runs as written
- [ ] 4.4 Run `make check` from a fresh clone with no `node_modules` or `.next`, using `GRADLE_ARGS="--no-build-cache --no-configuration-cache --rerun-tasks"`; verify it exits 0
