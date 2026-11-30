# Design

## Context

The root build is a Gradle composite. Its `spotlessApply`, `fast` and `check` tasks depend on the task of the same name in every included build, and `make fmt`, `make fast` and `make check` call them. CI runs `make check` on pushes to `main` only, and sets up Java and Gradle but not Node. The agent hooks run `make fmt` after a `.java` edit and `make fast` before a turn ends, so the website's checks must be quick when nothing has changed. This machine has Node 23, which Vitest 5 does not support. That is one reason the build should not use whatever Node is on the path.

## Goals / Non-Goals

**Goals:**
- The website is checked by the same three commands as the backend, locally and in CI, with no extra setup.
- Warm `make fast` with no website change stays at about today's time, because every website task is up to date or comes from the cache.
- The action-secret rule exists before the first code that handles the secret (#13).

**Non-Goals:**
- Guest features, the generated OpenAPI client, and calls to exchange-service. These come with #9 and #13.
- Browser tests in the build. The spec defers them, with the cross-service suite. The two widths are checked once with real screenshots during this change.
- Styling beyond a fluid layout. There is no design system yet.

## Decisions

**The website is an included build driven by the node-gradle plugin.** `website/` gets `settings.gradle`, `build.gradle` and the `gradle.properties` symlink, and the root `settings.gradle` gets one `includeBuild 'website'` line. The plugin (`com.github.node-gradle.node`) downloads the Node version named by `nodeVersion` and runs `npm ci` against the committed lockfile. The build file registers:

- `spotlessApply`: Prettier write. The name is the one the root collects, kept so the root build stays as it is.
- `fast`: Prettier check, ESLint, `tsc --noEmit` and Vitest.
- `check`: `fast` plus `next build`.

Each npm task declares its inputs (sources, configs, lockfile) and a stamp file or output directory, and is cacheable. Unchanged sources therefore leave the tasks up to date, or bring their results from the build cache. The `verifySharedArchitectureRules` check only looks at builds with a `<name>/<name>/build.gradle` application module, so it skips the website.
- *Considered: Makefile targets calling npm directly.* That's simpler, but `./gradlew check` at the root would skip the website, CI would need its own Node setup, and nothing would be cached.
- *Considered: Spotless's Prettier step.* It covers formatting only, and still needs Node for everything else.

**Versions.** `nodeVersion` (the current LTS, 26.13.1) and `nodeGradlePluginVersion` go in the root `gradle.properties`, and npm comes bundled with Node. The website's libraries are pinned exactly in `package.json`, and `package-lock.json` is committed. Putting npm libraries in `gradle.properties` would leave npm unable to install them. A Vitest test fails on any version range in `package.json`, so the exact pin is enforced by `make fast`. TypeScript is pinned at 6.0.3 rather than 7.0.2: `typescript-eslint` 8.74 (also used by `eslint-config-next`) accepts TypeScript below 6.1 only.

**Stack.** Next.js 16 App Router, React 19, TypeScript in strict mode, ESLint 9 (the plugins in `eslint-config-next` 16.4 do not accept ESLint 10) with `eslint-config-next` (core-web-vitals and TypeScript) in flat config, Prettier 3, and Vitest 5 with jsdom and Testing Library. Next.js telemetry is disabled in every npm task.

**The action-secret rule.** This is a local ESLint plugin in `website/eslint-rules/`, with the rule `crypto-swap/action-secret-in-client-only`. In a module whose opening directives do not include `'use client'`, it reports:
- every identifier whose name contains "action secret" as a whole word in camelCase, PascalCase, snake or kebab case (`actionSecret`, `createActionSecret`, `ACTION_SECRET`; not `transactionSecret`);
- every static import, re-export or dynamic `import()` whose source matches the same pattern (`@/action-secret`).

String literals and template text count too, because the likeliest leak is a name looked up by string (`process.env["ACTION_SECRET"]`, a cookie or a header). It applies to every website file except `eslint-rules/**` and `eslint.config.mjs`, whose code and configuration must name the secret, and unit tests, which run in jsdom and are never rendered by the server.

Next also renders client modules on the server, so `'use client'` alone does not keep the secret out of server-rendered code. Code that creates or reads the secret at module level or during render would run there. No lint rule can tell, so making and reading the secret only in event handlers and effects is left to code review. So is sending it only from the browser straight to exchange-service's API, never through a server action. `harness.md` says both. `typecheck` uses `tsconfig.typecheck.json`, which leaves out Next's generated `.next/types`. Gradle does not track those files, so a stale `.next` could otherwise flip the result. `next build` checks the route types in `make check`.

The test is a source-level boundary, not a data-flow analysis. "Client code" means a module that opens with `'use client'`; any other module may run on the server. The module that later owns the secret (#13) will also import `client-only`, so Next refuses to build if a server module imports it. That is a second fence.
- *Considered: Next's `server-only`/`client-only` packages alone.* They only catch imports, not a variable named after the secret in a server component.

**Proving the rule.** `website/eslint-rules/samples/server-module-touches-action-secret.tsx` is the committed violation. A Vitest test runs ESLint on it and asserts the rule's error. ESLint's `RuleTester` covers the valid and invalid cases. The samples directory is left out of normal lint, `tsc` and the Next build.

**Responsiveness.** Next's default viewport (`width=device-width, initial-scale=1`) is used, and a unit test asserts the exported `viewport` keeps it. The layout uses fluid widths (`max-width` with side padding), never a fixed width. A one-off Playwright run, outside the build, takes screenshots at 360, 375 and 1280 pixels and measures `scrollWidth` against `innerWidth`. The pull request records the result.

**Hooks and CI.** `format-after-edit.sh` also runs `make fmt` for `website/**` files with the `.ts`, `.tsx`, `.js`, `.mjs`, `.css`, `.json` and `.md` extensions. `check.yml` caches `~/.npm` (the Node archive is already in the Gradle cache), keyed on `website/package-lock.json` and `gradle.properties`.

## Risks / Trade-offs

- [The node-gradle plugin breaks the configuration cache] → Confirm in the first task that a second `make fast` prints `Reusing configuration cache` before building on it. If it fails, the fallback is `Exec` tasks calling the downloaded Node.
- [`npm ci` runs on every cold checkout, including every CI run] → npm's cache is kept between CI runs, so `npm ci` installs from disk. The 90-second warm-run target in `build-harness` is checked on the first run on `main`.
- [A Next.js or ESLint upgrade changes defaults] → Exact pins and the lockfile. Upgrades are deliberate pull requests.
- [The name-based rule misses a secret stored under another name] → Code review covers that. The `client-only` import on the owning module, added in #13, catches the import case at build time.
