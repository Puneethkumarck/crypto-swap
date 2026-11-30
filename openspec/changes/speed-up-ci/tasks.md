# Tasks

## 1. Baseline

- [x] 1.1 Record the "before" timings: `make check` cold and warm on this machine, and the `make check` step of the last pull request run; verify the numbers are written down for the pull request body

## 2. Build cache and parallel execution

- [x] 2.1 Add `org.gradle.caching=true` and `org.gradle.parallel=true` to the root `gradle.properties`, with a comment that the file governs every included build; verify `make fast` passes (`verifyVersionPins` included)
- [x] 2.2 Verify reuse across the composite: after a passing `make check`, delete every `build/` directory, run `./gradlew check --console=plain`, and confirm `FROM-CACHE` tasks in both `architecture-rules` and `exchange-service`; list every task that still executes and make each one cacheable or note why it cannot be
- [x] 2.3 Verify cold stability with parallel execution: run `./gradlew check --no-build-cache --rerun-tasks` three times and confirm each exits 0

## 3. Configuration cache

- [x] 3.1 Add `org.gradle.configuration-cache=true` to the root `gradle.properties`, run `make check`, and fix each problem in the configuration cache report (the `japicmp` task's use of `project` at execution time among them); verify a second `make fast` prints that the configuration cache was reused. If a plugin cannot be made compatible, leave the setting out and record the plugin in harness.md and on issue #50
- [x] 3.2 Verify configuration-time file reads do not go stale: with a warm configuration cache, add a first domain class that references a web type and confirm `make fast` fails on the layering rule; add an untested domain class and confirm `make check` fails on the mutation gate; move a service's `CryptoSwapArchitectureTest` away and confirm `make fast` fails. Move any read Gradle does not track to execution time, and repeat
- [x] 3.3 Repeat 2.3 with the configuration cache on (tasks of one project now overlap) and confirm three cold runs exit 0

## 4. Cached results do not hide failures

- [x] 4.1 With every cache warm from a passing `make check`, apply each deliberate violation of the "A reused result never hides a failure" requirement in turn, run `make check` (or `make fast` where the rule lives there), and record exit code and message; verify each run exits non-zero with the violation's message, and that `make check` exits 0 after the last revert

## 5. CI workflow

- [x] 5.1 In `.github/workflows/check.yml`, add the push trigger for `main`, key the concurrency group on the pull request number or the ref, and cancel in-progress runs only for pull requests; verify the file parses with `actionlint` when installed, or by the workflow running on the pull request
- [x] 5.2 Document the caches in `docs/agents/harness.md`: how the local and CI caches are filled, what `FROM-CACHE` and a reused configuration mean, how to run without them, how to delete each, and the updated CI line in Guardrails; verify each documented command runs as written

## Workflow follow-up

- Archive the change after the review rounds pass.
- On the pull request (it must exist first, so this is not a tracked task), show the restore and the timing: push a temporary commit that lets the pull request write its cache, let a run fill it, rerun, and record from the log the Gradle User Home restore and the `make check` step time (under 90 seconds); then revert the temporary commit and confirm the final head's run is green and `check.yml` no longer writes from pull requests.
- After the merge, confirm with `gh cache list` that the run on `main` saved a Gradle entry, and note it on issue #50.
