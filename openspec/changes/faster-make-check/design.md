# Design

## Context

The root `gradle.properties` turns on the build cache, parallel execution and the configuration cache. Five service builds and the website are included builds of one composite build session; with `org.gradle.parallel` every service's PIT, `integrationTest` and `businessTest` can run at once, each container suite with its own MySQL and Kafka containers (and the Temporal dev server for exchange-service) and its own test JVM. The machine the agents use has 10 processors and 16 GB; Docker (OrbStack) may take 12.6 GB, swap was 16 to 19 GB of 17 to 20 GB in use, and iCloud Drive syncs `~/Documents`, where the checkout lives (its daemons held about 3 processors with nothing building). The CI runner (`ubuntu-latest`, public repository) has 4 processors.

## Goals / Non-Goals

**Goals:**
- A from-scratch `make check` that passes on the agents' machine, and no slower on a passing run.
- The gates decide the same: PIT reports the same mutations, statuses and score.

**Non-Goals:**
- Test changes (fixed waits, Spring contexts, read timeouts): follow-up issues.
- Cache settings, CI workflow changes, the machine's iCloud, swap or Docker settings (the user's).

## Decisions

- **Cap the workers of the full check, from the Makefile.** `org.gradle.workers.max` in `gradle.properties` is an absolute count: a fixed 4 would raise concurrency on a machine with fewer processors, and would also cap `make fast`. The Makefile computes `CHECK_WORKERS` as the smaller of `getconf _NPROCESSORS_ONLN` and 4 and passes `--max-workers` to `check` and `check-changed` only. Gradle refuses a repeated `--max-workers`, so the override is the Make variable, not `GRADLE_ARGS`. On CI (4 processors) the count equals Gradle's default, so CI does not change.
- **Judge on passing from scratch, then on total time.** Default settings: 23.2 min stopped early by one failed unit test (run 1); 35.7 min with 8 failed container suites (run 2, `--continue`). Cap 4: 24.6 min, passing (run 3). The default's time varies by 12 min on the same tree, so the cap is kept because it passes, not as faster.
- **Drop PIT threads.** PIT's minion JVMs are not Gradle workers, so threads add processes outside the cap that made the run pass, and exchange-service's `pitest` (7 to 12.6 min) ends before `businessTest` (18.7 min), the critical path. Not measured as a full run; a follow-up can measure it on a quiet machine.
- **Drop PIT incremental analysis.** In gradle-pitest-plugin 1.19.0 `enableDefaultIncrementalAnalysis` reads and writes `build/pitHistory.txt`, while `historyInputLocation` is `@Internal` and no `historyOutputLocation` is set, so the history is neither an input nor an output: a result can be stored in the build cache under a key that does not include the history it depended on. CI starts with no history and gains nothing.
- **Drop unit-test forks.** Gradle limits test forks by the worker count, so under a cap of 4 they take slots from the container suites; the slowest unit-test task (exchange-service `test`, 2.6 to 5.2 min) is not on the critical path.
- **Drop the daemon heap.** The daemon log shows no heap exhaustion, and memory is what runs short.

## Risks / Trade-offs

- [A machine with many processors and ample memory is held to 4 workers] → `make check CHECK_WORKERS=<n>`; harness.md says so.
- [Measured on one loaded machine] → the PR states the machine's condition; the run on `main` confirms on CI, where the count does not change.
- [The cap hides tests that fail under load (venue-service-client's 2 s read timeout, Kafka start-up)] → follow-up issue.
