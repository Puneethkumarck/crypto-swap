# Spec Delta

## MODIFIED Requirements

### Requirement: Versions are pinned in one file
Every library, plugin, toolchain and test container image version of a Gradle build SHALL be a named property in the root `gradle.properties`. No build file SHALL state a version inline, and no Gradle version catalog SHALL exist. The website's Node version SHALL also be a property in the root `gradle.properties`; the website's own libraries SHALL be pinned to exact versions in its `package.json`, with a committed lockfile.

#### Scenario: Inline version added
- **WHEN** a build file declares a dependency or plugin with a literal version
- **THEN** `make fast` fails and names the file

#### Scenario: Version catalog added
- **WHEN** a `libs.versions.toml` file is added anywhere in the repository
- **THEN** `make fast` fails

#### Scenario: Included build reads the shared versions
- **WHEN** a version property is changed in the root `gradle.properties`
- **THEN** exchange-service builds with the changed version without any other file being edited

#### Scenario: No Node installed
- **WHEN** `make fast` is run on a machine with no Node, or a different Node version, on its path
- **THEN** the build obtains the Node version named in the root `gradle.properties` and runs the website's checks with it

#### Scenario: Website library with a version range
- **WHEN** a dependency in the website's `package.json` is declared with a version range instead of an exact version
- **THEN** `make fast` fails and names the dependency

### Requirement: Format command
`make fmt` SHALL rewrite every backend source file and every website source file to the project's format and import order, and SHALL leave already formatted files unchanged.

#### Scenario: Unformatted file
- **WHEN** a Java file has wrong indentation or import order and `make fmt` is run
- **THEN** the file is rewritten to the project's format and a following `make fast` passes its format check

#### Scenario: Unformatted website file
- **WHEN** a website source file is not in Prettier's format and `make fmt` is run
- **THEN** the file is rewritten by Prettier and a following `make fast` passes its format check

### Requirement: Fast check
`make fast` SHALL verify formatting, compile all code with bug-pattern and null-safety checks treated as errors, run the style checks, the unit tests and the architecture tests, and run the website's lint, type check and unit tests, and SHALL need no containers. It SHALL exit non-zero when any of them fails.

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

#### Scenario: Unformatted website file
- **WHEN** a website source file is not in Prettier's format
- **THEN** `make fast` fails and names the file

#### Scenario: Website lint error
- **WHEN** a website source file breaks an ESLint rule
- **THEN** `make fast` fails and names the file and rule

#### Scenario: Website type error
- **WHEN** a website source file does not type-check
- **THEN** `make fast` fails and names the file

#### Scenario: Failing website unit test
- **WHEN** a website unit test fails
- **THEN** `make fast` fails

### Requirement: Full check
`make check` SHALL run everything `make fast` runs, plus integration tests and business tests against MySQL and Kafka containers whose images match the production engine versions, the coverage, mutation and compatibility gates below, and the website's production build.

#### Scenario: Service starts against real engines
- **WHEN** `make check` runs the integration tests
- **THEN** exchange-service starts against a MySQL 8.4 container and a Kafka container and its database migrations have run

#### Scenario: Business test uses the running service
- **WHEN** `make check` runs the business tests
- **THEN** exchange-service is started as a full server and a test reaches it over HTTP

#### Scenario: Failing integration test
- **WHEN** an integration or business test fails
- **THEN** `make check` fails

#### Scenario: Website does not build
- **WHEN** the website's production build fails
- **THEN** `make check` fails
