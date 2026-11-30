# Proposal

## Why

The Guest pages (#9, #13 to #16) need a website to live in. ADR-0010 makes it TypeScript on Next.js and ADR-0012 keeps the action secret out of code the server renders. Building that skeleton first means each later website ticket gets formatting, lint, type and test checks from `make fmt` and `make fast` from day one, as the backend has since #4.

## What Changes

- A `website/` Next.js app in TypeScript, English-only and responsive, with a placeholder home page and no Guest features.
- `website/` joins the root composite build as an included build, so `make fmt` runs Prettier on it, `make fast` runs its Prettier check, ESLint, `tsc --noEmit` and unit tests, and `make check` also builds it for production.
- The build downloads the Node version pinned in the root `gradle.properties`, so no machine or CI runner needs Node installed. Website libraries are pinned exactly in `website/package.json` with a committed lockfile.
- A crypto-swap ESLint rule rejects any reference to the action secret from a module that is not client code (ADR-0012). A committed violating sample, and a test asserting the rule rejects it, prove it.
- The format-after-edit agent hook also runs `make fmt` after a website file is edited.
- CI keeps npm's download cache between runs on `main`, so a run that changes nothing in the website stays fast.
- `docs/agents/harness.md` describes the website build, its checks and where its versions live.

## Capabilities

### New Capabilities
- `website`: the Guest-facing website: its pages, responsiveness, language, and the rule that the action secret stays in browser code.

### Modified Capabilities
- `build-harness`: `make fmt`, `make fast` and `make check` cover the website; versions now also come from the website's lockfile for its libraries.
- `agent-guardrails`: automatic formatting after an edit covers website files.

## Impact

- New: `website/` (Next.js app, Gradle build, ESLint rule and its sample), `website/gradle.properties` symlink.
- Changed: root `settings.gradle` (one `includeBuild`), root `gradle.properties` (Node and the node-gradle plugin versions), `.github/workflows/check.yml` (npm cache), `.claude/hooks/format-after-edit.sh`, `.gitignore`, `docs/agents/harness.md`.
- `make fast` gets slower on a cold run (npm install); warm runs should stay near today's, as every website task declares its inputs and outputs.
