# Spec Delta

## ADDED Requirements

### Requirement: Earlier build results are reused
Every build in the composite SHALL reuse the outputs of tasks whose inputs have not changed since an earlier run, SHALL run independent work in parallel, and SHALL reuse the build's configuration when no build file or build setting has changed. These settings SHALL be stated once, in the root `gradle.properties` that every included build shares.

#### Scenario: Unchanged tree, outputs deleted
- **WHEN** `make check` has passed, every `build/` directory is deleted, and `make check` is run again with no source change
- **THEN** it exits 0 and tasks of the root build's included builds, exchange-service and architecture-rules alike, report that their outputs came from the build cache instead of being executed

#### Scenario: Configuration reused
- **WHEN** `make fast` is run twice with no change to a build file or build setting
- **THEN** the second run reports that it reused the configuration cache

#### Scenario: Settings live in the shared file
- **WHEN** the build cache, parallel execution and configuration cache settings are looked for
- **THEN** they are found in the root `gradle.properties` and in no other file

### Requirement: A reused result never hides a failure
With every cache warm from a passing run, `make fast` and `make check` SHALL still fail on each deliberate violation that `docs/agents/harness.md` lists, with the same message as on a cold build. A change on disk that alters what the build must check SHALL take effect without clearing any cache.

#### Scenario: Violation after a warm passing run
- **WHEN** `make check` has passed, and then a listed violation is introduced (an unformatted file, a possible null return, a `TODO` without an issue, commented-out code, Javadoc, a failing unit, integration or business test, an inline version, a version catalog, a copied `gradle.properties`, a missing `CryptoSwapArchitectureTest`, a broken architecture rule) and `make check` is run again
- **THEN** it exits non-zero and reports that violation

#### Scenario: First domain class with a warm configuration cache
- **WHEN** `make check` has passed on a service with no domain code, and the first class added to its domain breaks a layering rule or has no unit test
- **THEN** `make check` fails on the layering rule, or on the mutation gate, with no cache cleared and no build file edited

#### Scenario: Violation reverted
- **WHEN** a violation that made `make check` fail is reverted
- **THEN** the next `make check` exits 0

### Requirement: Warm pull request runs are fast
A pull request's CI run SHALL restore the Gradle User Home that an earlier run saved. When that cache is warm and the pull request changes no build input, the `make check` step SHALL finish in under 90 seconds.

#### Scenario: Pull request restores the cache
- **WHEN** a pull request's CI run starts after a run on `main` has saved the Gradle User Home
- **THEN** the run's log shows the Gradle User Home restored from cache

#### Scenario: Warm run with no source change
- **WHEN** a pull request's CI run has a warm cache and no build input differs from the run that filled it
- **THEN** its `make check` step finishes in under 90 seconds

### Requirement: The caches are documented
`docs/agents/harness.md` SHALL say how each cache is filled, locally and in CI, and how to clear each one.

#### Scenario: Suspected stale result
- **WHEN** an engineer or agent suspects a cached result and reads `docs/agents/harness.md`
- **THEN** they find the command that runs the build without the caches, and the commands that delete the local and the CI caches

## MODIFIED Requirements

### Requirement: Pull requests are checked
Every pull request SHALL run `make check` in CI, and a failure SHALL be reported on the pull request. Every push to `main` SHALL run `make check` in CI as well, and that run SHALL save the Gradle state that later pull request runs restore. Pull request runs SHALL NOT write to that cache.

#### Scenario: Pull request opened or updated
- **WHEN** a pull request is opened or a commit is pushed to it
- **THEN** a CI job runs `make check` and reports its result on the pull request

#### Scenario: Check fails in CI
- **WHEN** `make check` exits non-zero in CI
- **THEN** the pull request's check is shown as failed

#### Scenario: Push to main
- **WHEN** a commit is pushed to `main`, by a merge or directly
- **THEN** a CI job runs `make check` and saves the Gradle User Home to the cache

#### Scenario: Two merges in quick succession
- **WHEN** a second commit reaches `main` while the run for the first is in progress
- **THEN** the first run is not cancelled, so its cache is still saved
