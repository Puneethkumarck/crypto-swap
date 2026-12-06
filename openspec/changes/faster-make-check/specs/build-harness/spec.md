## ADDED Requirements

### Requirement: The full check bounds its concurrency
Unless the caller sets a count, `make check` and `make check-changed` SHALL run at most as many Gradle workers as the processors the build may use (in a container, no more than its CPU quota), and no more than 4. A count the caller sets SHALL be used as given. `make fast` SHALL keep Gradle's default. `docs/agents/harness.md` SHALL give the cap, its reason and the measured effect.

#### Scenario: Default cap
- **WHEN** `make check` runs on a machine with 10 processors and no count is given
- **THEN** Gradle runs with at most 4 workers

#### Scenario: Smaller machine
- **WHEN** `make check` runs on a machine with 2 processors
- **THEN** Gradle runs with at most 2 workers

#### Scenario: Container with a CPU quota
- **WHEN** `make check` runs in a container limited to 2 processors on a host with 8
- **THEN** Gradle runs with at most 2 workers

#### Scenario: Caller sets the count
- **WHEN** `make check CHECK_WORKERS=8` runs
- **THEN** Gradle runs with at most 8 workers

#### Scenario: Empty count
- **WHEN** `make check CHECK_WORKERS=` runs
- **THEN** the default count is used

#### Scenario: Fast check unchanged
- **WHEN** `make fast` runs
- **THEN** Gradle runs with its default worker count

#### Scenario: Two runs in a row from scratch
- **WHEN** `make check GRADLE_ARGS="--rerun-tasks"` runs twice on the same tree
- **THEN** both runs pass

### Requirement: Mutation testing runs on two threads
Each service's mutation testing SHALL run on two threads, or on one when the build may use fewer than four processors.

#### Scenario: Machine with four or more processors
- **WHEN** `make check` runs PIT on a machine with 10 processors
- **THEN** each service's PIT runs on 2 threads

#### Scenario: Machine with fewer than four processors
- **WHEN** `make check` runs PIT on a machine with 2 processors
- **THEN** each service's PIT runs on 1 thread

### Requirement: Speed settings do not change what the gates decide
No build speed setting SHALL change the mutations PIT reports or the score on the same tree. A mutation's status MAY change between `KILLED` and `TIMED_OUT` from load alone, as both count as detected.

#### Scenario: Same mutation result
- **WHEN** `make check` runs on the same tree with and without the worker cap and PIT's threads
- **THEN** each service's PIT report lists the same mutations, each detected or not detected in both, and the same score
