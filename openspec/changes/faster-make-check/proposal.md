# Proposal

## Why

`make check` is the one heavy build of each `/issue-to-pr` run, and on #33 it ran more than 12 minutes, most of it in exchange-service's PIT, integration and business tests (#143). The caches are already on, so the gain is in how the slow tasks run. A faster gate shortens every issue.

## What Changes

- Measure a baseline first: `make check GRADLE_ARGS="--rerun-tasks --profile"` on `main`, with the ten slowest tasks and the total.
- Try each candidate in the build configuration, one at a time, measured the same way, and keep it only when the total drops beyond run-to-run noise:
  - PIT on more than one thread, derived from the processors available, so the same files suit this machine and the 4-processor CI runner.
  - PIT incremental analysis (`enableDefaultIncrementalAnalysis`), kept only if a stale history cannot make the gate pass wrongly and the build cache still works.
  - Unit tests (`test` task only) in parallel forks; the container suites stay at one fork.
  - A Gradle daemon heap set with `org.gradle.jvmargs`.
- No test changes. Test-side gains (business-test timer waits, distinct Spring contexts) become follow-up issues with measured savings.
- `docs/agents/harness.md` says what the build sets and why, where it differs from the defaults.

## Capabilities

### New Capabilities

### Modified Capabilities
- `build-harness`: adds a requirement that the build's speed settings never change what the gates decide (same mutations and score, container suites on one fork) and scale with the processors available.

## Impact

- `gradle.properties` (daemon settings), each service's root `build.gradle` (unit test forks) and application `build.gradle` (`pitest { }`), for every kept change. A change under `ledger-service/` or `custody-service/` leaves the pull request for a human (step 8.3 of `/issue-to-pr`).
- `docs/agents/harness.md`: Caches and "Where the service build differs from the standard".
- CI (`check.yml`) runs the same files on a smaller runner; no workflow change.
- No production code, test or contract changes.
