# Tasks

## 1. Baseline

- [ ] 1.1 Record the baseline of `main`: total and ten slowest tasks from `make check GRADLE_ARGS="--rerun-tasks --profile"`, and save each service's PIT `mutations.xml` and the test results' per-class times (verify: numbers in the change's `measurements.md`)

## 2. Candidates, one at a time

- [ ] 2.1 PIT threads derived from the processors in each service's `pitest { }`; measure; compare each service's mutations row by row with the baseline (verify: same mutations, statuses and score; total and slowest tasks in `measurements.md`; reverted if no gain)
- [ ] 2.2 PIT incremental analysis: check whether a warm unchanged build still takes `pitest` from the cache and whether a stale history can keep a wrong status; keep only if both hold (verify: decision and evidence in `measurements.md`)
- [ ] 2.3 `maxParallelForks` on the `test` task only, derived from the processors; measure (verify: integration and business tasks still one fork; numbers in `measurements.md`; reverted if no gain)
- [ ] 2.4 `org.gradle.jvmargs` with a set daemon heap; measure (verify: numbers in `measurements.md`; reverted if no gain)

## 3. Confirm and document

- [ ] 3.1 Run the final tree's measurement a second time from scratch; both runs pass (verify: two passing runs in `measurements.md`)
- [ ] 3.2 `docs/agents/harness.md` lists each kept setting with its reason and the time saved, in Caches and "Where the service build differs from the standard" (verify: `make fast` passes)
- [ ] 3.3 Follow-up issues for business-test timer waits and distinct Spring contexts, each with the measured time it would save (verify: issue numbers in `measurements.md`)
