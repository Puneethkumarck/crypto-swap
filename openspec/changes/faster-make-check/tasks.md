# Tasks

## 1. Baseline

- [x] 1.1 Record the baseline of `main`: total and ten slowest tasks from `make check GRADLE_ARGS="--rerun-tasks --profile"`, and save each service's PIT `mutations.xml` and per-class test times (verify: numbers in the change's `measurements.md`)

## 2. Candidates

- [x] 2.1 Judge PIT incremental analysis, unit-test forks and the daemon heap against the profile, the plugin source and the daemon log (verify: decision and evidence for each in `measurements.md`)
- [x] 2.2 `make check` and `make check-changed` run with `--max-workers` from `bin/check-workers.sh` (the processors the build may use, CPU quota included, at most 4), overridable as `CHECK_WORKERS`, an empty value meaning the default; `make fast` unchanged (verify: `make -n check`, `make -n check CHECK_WORKERS=8`, `make -n check CHECK_WORKERS=`, `make -n check-changed`, `make -n fast`, and the script with a quota file of `200000 100000`, `150000 100000` and `max 100000`)
- [x] 2.3 PIT on `max(1, min(2, processors / 2))` threads in each service, measured on top of the cap (verify: run 5 in `measurements.md`)
- [x] 2.4 PIT reports the same mutations and score with and without the cap and the threads (verify: row-by-row diff of each service's `mutations.xml` in `measurements.md`)

## 3. Confirm and document

- [x] 3.1 Two from-scratch runs with the cap pass, and one with the cap and PIT threads (verify: runs 3, 4 and 5 in `measurements.md`)
- [x] 3.2 `docs/agents/harness.md` gives the cap and PIT's threads, their reason and effect, in Commands, Caches and "Where the service build differs" (verify: `make fast` passes)
- [x] 3.3 Follow-up issues for the business tests' separate Spring contexts, their fixed waits, and the tests that fail under load, each with the measured time (verify: issue numbers in `measurements.md`)
