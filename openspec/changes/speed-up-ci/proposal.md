# Proposal

## Why

A pull request's `check` run takes about 3m50s with one service and almost no code, against about 40s for `make check` on a warm laptop (issue #50). Every run downloads Gradle and all dependencies, executes every task from cold, and pulls the container images, and the time will grow with each of the four services still to come.

## What Changes

- The `check` workflow also runs on pushes to `main`. `gradle/actions/setup-gradle` writes its cache only on the default branch, so that run fills the cache that pull requests restore. Pull requests keep reading it without writing.
- Gradle's build cache, parallel execution and configuration cache are switched on for the whole composite build, in the shared root `gradle.properties`.
- Build logic that the configuration cache rejects, or that would let a reused configuration hide a change on disk, is corrected.
- `docs/agents/harness.md` says how the caches are filled, what a cached result means, and how to clear each cache locally and in CI.

Not in this change: sharing or reusing Testcontainers between the integration and business suites, and caching container images in CI (a warm run starts no container; see design.md).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-harness`: the CI requirement gains runs on pushes to `main`; new requirements cover reuse of earlier build results, that a reused result never hides a failure, and the speed of a warm pull request run.

## Impact

- `.github/workflows/check.yml`: trigger, concurrency group.
- `gradle.properties` (root, read by every included build through its symlink): `org.gradle.*` settings.
- Build files of the included builds, where build logic is not compatible with the configuration cache, would discard it on every edit (Spotless line endings), or reads a file Gradle does not know as an input (`lombok.config`); `publish-lib.gradle`, where POM generation is exempted.
- `Makefile`: the targets pass `GRADLE_ARGS` through, for running without the caches.
- `docs/agents/harness.md`.
- No production code, no dependency and no version changes. CI uses more of the repository's Actions cache quota (one Gradle User Home entry per `main` commit, evicted by GitHub after seven unused days).
