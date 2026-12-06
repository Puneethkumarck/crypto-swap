# Tasks

## 1. Baseline

- [x] 1.1 Record the baseline of `main`: total and ten slowest tasks from `make check GRADLE_ARGS="--rerun-tasks --profile"`, and save each service's PIT `mutations.xml` and per-class test times (verify: numbers in the change's `measurements.md`)

## 2. Candidates

- [x] 2.1 Judge PIT threads, PIT incremental analysis, unit-test forks and the daemon heap against the profile, the plugin source and the daemon log (verify: decision and evidence for each in `measurements.md`)
- [x] 2.2 `make check` and `make check-changed` run with `--max-workers` of the processors, at most 4, overridable as `CHECK_WORKERS`; `make fast` unchanged (verify: `make -n check`, `make -n check CHECK_WORKERS=8`, `make -n check-changed`, `make -n fast` print the expected commands)
- [x] 2.3 PIT reports the same mutations and statuses with and without the cap (verify: row-by-row diff of each service's `mutations.xml` in `measurements.md`)

## 3. Confirm and document

- [x] 3.1 A second from-scratch run through `make check` with the cap passes (verify: two passing runs in `measurements.md`)
- [x] 3.2 `docs/agents/harness.md` gives the cap, its reason and effect, in Commands and Caches (verify: `make fast` passes)
- [x] 3.3 Follow-up issues for the business tests' fixed waits, the time outside test classes, and the tests that fail under load, each with the measured time (verify: issue numbers in `measurements.md`)
