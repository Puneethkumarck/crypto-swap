## ADDED Requirements

### Requirement: Speed settings do not change what the gates decide
The build MAY run PIT on several threads, unit tests in several forks and the Gradle daemon with a set heap. Each count SHALL be bounded by the processors available. No such setting SHALL change the mutations PIT reports, their statuses or the score on the same tree, and each service's integration and business tests SHALL run in one fork. `docs/agents/harness.md` SHALL list each setting with its reason and measured effect.

#### Scenario: Same mutation result with the speed settings
- **WHEN** `make check` runs on the same tree with the speed settings and without them
- **THEN** each service's PIT report lists the same mutations with the same statuses and the same score

#### Scenario: Container suites stay in one fork
- **WHEN** `make check` runs the integration and business tests of a service
- **THEN** each of those test tasks runs in one test JVM

#### Scenario: Smaller machine
- **WHEN** the build runs on a machine with fewer processors than the one the settings were measured on
- **THEN** the thread and fork counts are no larger than the processors available, and at least one

#### Scenario: Two runs in a row
- **WHEN** `make check` runs twice from scratch (`--rerun-tasks`) on the same tree
- **THEN** both runs pass

#### Scenario: Setting documented
- **WHEN** the build sets a speed option that differs from the default
- **THEN** `docs/agents/harness.md` names it, says why, and gives the time it saved
