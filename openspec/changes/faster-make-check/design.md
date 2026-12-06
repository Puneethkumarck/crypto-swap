# Design

## Context

The root `gradle.properties` turns on the build cache, parallel execution and the configuration cache. Five service builds and the website are included builds of one composite; with `org.gradle.parallel` their PIT, `integrationTest` and `businessTest` tasks run at the same time. Each service declares its own `pitest { }` block in `<service>/<service>/build.gradle` and configures every `Test` task in `<service>/build.gradle` (`tasks.withType(Test).configureEach`). No block sets PIT `threads`, a test fork count or the daemon heap. The measuring machine has 10 processors and 16 GB, of which Docker holds about 12.6 GB; the CI runner (`ubuntu-latest`) has 4 processors and 16 GB, and the job times out after 30 minutes.

## Goals / Non-Goals

**Goals:**
- A lower wall-clock total of `make check` from scratch, measured with `--rerun-tasks --profile`.
- The gates decide the same: PIT reports the same mutations, statuses and score.

**Non-Goals:**
- Test changes (shorter waits, fewer Spring contexts): follow-up issues.
- Cache settings, CI workflow changes.

## Decisions

- **Measure one candidate at a time, cumulatively.** Baseline, then each candidate added on top of the kept ones, one full `make check GRADLE_ARGS="--rerun-tasks --profile"` each. A candidate is kept when the total drops by more than run-to-run noise (taken as the difference between the final tree's two runs); otherwise it is reverted. The judgement is on the total wall clock, not per task: PIT threads, forks and a larger heap compete with the parallel container suites for the same processors and memory. This is more heavy runs than `/issue-to-pr`'s one per issue; the issue's acceptance criteria ask for them, and the pull request states the count.
- **Counts follow the processors.** Thread and fork counts are computed in the build from `Runtime.getRuntime().availableProcessors()`, divided by the number of builds that run them at once and bounded to at least 1, so CI's 4 processors get smaller counts than this machine's 10. A fixed number tuned here could push CI past its timeout.
- **Forks on `test` by name.** `tasks.named('test')` gets `maxParallelForks`; `tasks.withType(Test)` would also fork `integrationTest`, `businessTest` and `architectureTest`, whose suites share containers and a cached Spring context per JVM.
- **Incremental PIT is judged on safety before speed.** With history present, PIT reuses earlier statuses for classes and tests it judges unchanged; its own documentation warns the reuse can be wrong in edge cases, CI starts with no history, and the history file is both an input and an output of the task, which may defeat the build cache. It is kept only if a warm unchanged `make check` still takes `pitest` from the cache and the history cannot carry a stale `KILLED` into a changed tree; otherwise it is dropped and the reason recorded.
- **Mutation results compared row by row.** The baseline's `mutations.xml` of each service is saved and compared, sorted by class, method, line, mutator and status, with the run that adds PIT threads, so a status that flips to `TIMED_OUT` under load is seen.

## Risks / Trade-offs

- [More threads and forks slow the parallel container suites] → judged on the total; reverted when the total does not drop.
- [A 1 s test read timeout fails under load (learnings.md)] → the final tree runs `make check` twice; a timeout under the new load is a reason to lower the counts.
- [The unit-test two-minute timeout trips under contention] → same two runs.
- [ledger-service's jqwik database in `build/` with several forks] → jqwik writes per test run; a fork collision shows as a failure in the two runs; ledger-service gets forks only if they pay.
- [Measured on one machine only] → counts derive from processors; CI's run on `main` confirms after the merge.
