# Spec Delta

## Purpose

Gives engineers and agents three commands that format, quickly check and fully check every backend service in the repo, and runs the full check on every pull request, so a broken rule is found by a build and not by a reviewer.

## ADDED Requirements

### Requirement: One build covers every included service
The repository SHALL have a root build that includes each backend service as its own build, so that one command at the repository root builds and checks all of them. exchange-service SHALL be included, with an application module, an `-api` contracts module and a `-client` module under group `com.cryptoswap.exchange`.

#### Scenario: Fresh clone
- **WHEN** an engineer clones the repository on a machine with Docker and runs `make check`
- **THEN** exchange-service's three modules are built and checked and the command exits 0

#### Scenario: No JDK 25 installed
- **WHEN** `make fast` is run on a machine whose installed JDK is not Java 25
- **THEN** the build obtains a Java 25 toolchain itself and compiles with it

### Requirement: Versions are pinned in one file
Every library, plugin, toolchain and test container image version SHALL be a named property in the root `gradle.properties`. No build file SHALL state a version inline, and no Gradle version catalog SHALL exist.

#### Scenario: Inline version added
- **WHEN** a build file declares a dependency or plugin with a literal version
- **THEN** `make fast` fails and names the file

#### Scenario: Version catalog added
- **WHEN** a `libs.versions.toml` file is added anywhere in the repository
- **THEN** `make fast` fails

#### Scenario: Included build reads the shared versions
- **WHEN** a version property is changed in the root `gradle.properties`
- **THEN** exchange-service builds with the changed version without any other file being edited

### Requirement: Format command
`make fmt` SHALL rewrite every backend source file to the project's format and import order, and SHALL leave already formatted files unchanged.

#### Scenario: Unformatted file
- **WHEN** a Java file has wrong indentation or import order and `make fmt` is run
- **THEN** the file is rewritten to the project's format and a following `make fast` passes its format check

### Requirement: Fast check
`make fast` SHALL verify formatting, compile all code with bug-pattern and null-safety checks treated as errors, run the style checks, the unit tests and the architecture tests, and SHALL need no containers. It SHALL exit non-zero when any of them fails.

#### Scenario: Clean tree
- **WHEN** `make fast` is run on an unchanged checkout
- **THEN** it exits 0 without starting a container

#### Scenario: Unformatted file
- **WHEN** a Java file is not in the project's format
- **THEN** `make fast` fails and names the file

#### Scenario: Possible null return
- **WHEN** production code returns `null` from a method not marked as nullable
- **THEN** `make fast` fails at compilation

#### Scenario: TODO without a ticket
- **WHEN** a comment contains `TODO` without an issue reference in the form `TODO(#123)`
- **THEN** `make fast` fails

#### Scenario: Commented-out code
- **WHEN** a source file contains commented-out code
- **THEN** `make fast` fails

#### Scenario: Failing unit test
- **WHEN** a unit test fails
- **THEN** `make fast` fails

### Requirement: Full check
`make check` SHALL run everything `make fast` runs, plus integration tests and business tests against MySQL and Kafka containers whose images match the production engine versions, and the coverage, mutation and compatibility gates below.

#### Scenario: Service starts against real engines
- **WHEN** `make check` runs the integration tests
- **THEN** exchange-service starts against a MySQL 8.4 container and a Kafka container and its database migrations have run

#### Scenario: Business test uses the running service
- **WHEN** `make check` runs the business tests
- **THEN** exchange-service is started as a full server and a test reaches it over HTTP

#### Scenario: Failing integration test
- **WHEN** an integration or business test fails
- **THEN** `make check` fails

### Requirement: Coverage gate
`make check` SHALL fail when line coverage across all test tiers is below 80% or branch coverage is below 70% for a service's application module, generated code excluded.

#### Scenario: Untested code added
- **WHEN** code is added that takes line coverage below 80%
- **THEN** `make check` fails and reports the coverage reached

### Requirement: Mutation gate
`make check` SHALL run mutation testing on each service's domain code and fail when fewer than 70% of mutations are caught by the unit tests.

#### Scenario: Test without assertions
- **WHEN** a domain unit test is changed so that it executes code but asserts nothing, taking the mutation score below 70%
- **THEN** `make check` fails

### Requirement: Contract compatibility gate
`make check` SHALL compare each `-api` module with its baseline, the last published version named in the root `gradle.properties`, and fail on a binary-incompatible change. While no baseline is named the comparison SHALL be skipped with a visible notice.

#### Scenario: Incompatible change against a baseline
- **WHEN** a baseline is named and a public member of the `-api` module is removed
- **THEN** `make check` fails and names the member

#### Scenario: Nothing published yet
- **WHEN** no baseline version is named
- **THEN** `make check` passes and its output says the compatibility check was skipped for lack of a baseline

### Requirement: Gates hold from a service's first domain class
A service with no domain code SHALL pass `make fast` and `make check`. The checks that need domain code, namely the domain layering rules and the mutation gate, SHALL apply without any configuration change as soon as the service's domain contains a class.

#### Scenario: Service with no domain code
- **WHEN** `make check` is run on a service whose domain has no classes
- **THEN** it exits 0

#### Scenario: First domain class breaks a layering rule
- **WHEN** the first class added to a service's domain references a web type
- **THEN** `make fast` fails, with no build or test configuration edited

#### Scenario: First domain class is poorly tested
- **WHEN** the first class added to a service's domain has unit tests that catch fewer than 70% of its mutations
- **THEN** `make check` fails, with no build or test configuration edited

### Requirement: Pull requests are checked
Every pull request SHALL run `make check` in CI, and a failure SHALL be reported on the pull request.

#### Scenario: Pull request opened or updated
- **WHEN** a pull request is opened or a commit is pushed to it
- **THEN** a CI job runs `make check` and reports its result on the pull request

#### Scenario: Check fails in CI
- **WHEN** `make check` exits non-zero in CI
- **THEN** the pull request's check is shown as failed

### Requirement: No AWS or OAuth2 dependencies in v1
No service module SHALL depend on an AWS library, an AWS emulator or an OAuth2 library, directly or transitively. Secrets SHALL reach a service through environment variables.

#### Scenario: AWS or OAuth2 library added
- **WHEN** a module gains a dependency on an AWS SDK, Spring Cloud AWS, LocalStack or an OAuth2 library
- **THEN** `make fast` fails and names the artifact

#### Scenario: Service starts without cloud credentials
- **WHEN** exchange-service is started with only its database and Kafka settings in the environment
- **THEN** it starts without contacting any AWS service or identity provider
