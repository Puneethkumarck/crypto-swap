## ADDED Requirements

### Requirement: The full check bounds its concurrency
`make check` and `make check-changed` SHALL run at most as many Gradle workers as the machine has processors, and no more than a cap of 4 unless the caller sets another count. `make fast` SHALL keep Gradle's default. `docs/agents/harness.md` SHALL give the cap, its reason and the measured effect.

#### Scenario: Default cap
- **WHEN** `make check` runs on a machine with 10 processors and no count is given
- **THEN** Gradle runs with at most 4 workers

#### Scenario: Smaller machine
- **WHEN** `make check` runs on a machine with 2 processors
- **THEN** Gradle runs with at most 2 workers

#### Scenario: Caller sets the count
- **WHEN** `make check CHECK_WORKERS=8` runs
- **THEN** Gradle runs with at most 8 workers

#### Scenario: Fast check unchanged
- **WHEN** `make fast` runs
- **THEN** Gradle runs with its default worker count

#### Scenario: Two runs in a row from scratch
- **WHEN** `make check GRADLE_ARGS="--rerun-tasks"` runs twice on the same tree
- **THEN** both runs pass

### Requirement: Speed settings do not change what the gates decide
No build speed setting SHALL change the mutations PIT reports, their statuses or the score on the same tree, and each service's integration and business tests SHALL each run in one test JVM.

#### Scenario: Same mutation result
- **WHEN** `make check` runs on the same tree with and without the concurrency cap
- **THEN** each service's PIT report lists the same mutations with the same statuses and the same score
