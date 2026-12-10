# build-harness Specification

## Purpose

Gives engineers and agents three commands that format, quickly check and fully check every backend service in the repo, and runs the full check on every pull request, so a broken rule is found by a build and not by a reviewer.

## Requirements

### Requirement: One build covers every included service
The repository SHALL have a root build that includes each backend service as its own build, so that one command at the repository root builds and checks all of them. exchange-service SHALL be included, with an application module, an `-api` contracts module and a `-client` module under group `com.cryptoswap.exchange`. venue-service SHALL be included the same way, under group `com.cryptoswap.venue`.

#### Scenario: Fresh clone
- **WHEN** an engineer clones the repository on a machine with Docker and runs `make check`
- **THEN** exchange-service's three modules and venue-service's three modules are built and checked and the command exits 0

#### Scenario: No JDK 25 installed
- **WHEN** `make fast` is run on a machine whose installed JDK is not Java 25
- **THEN** the build obtains a Java 25 toolchain itself and compiles with it

#### Scenario: venue-service breaks a gate
- **WHEN** venue-service breaks an architecture rule, the coverage gate, the mutation gate or the fixed-test-port check
- **THEN** `make fast` or `make check` fails exactly as it would for exchange-service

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
- **THEN** exchange-service is started as a full server on a port chosen when it starts, and a test reaches it over HTTP on that port

#### Scenario: Failing integration test
- **WHEN** an integration or business test fails
- **THEN** `make check` fails

#### Scenario: Website does not build
- **WHEN** the website's production build fails
- **THEN** `make check` fails

#### Scenario: Container suites of one service overlap
- **WHEN** `make check` runs with parallel execution
- **THEN** nothing orders a service's business tests after its integration tests, and both pass when they run at the same time

#### Scenario: Two copies of the container suites at once
- **WHEN** the integration and business tests of exchange-service run in two checkouts at the same time, with the build cache off so that both execute
- **THEN** both pass, and neither reports a port already in use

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
With every cache warm from a passing run, `make fast` and `make check` SHALL still fail on a breach of each rule that `docs/agents/harness.md` states, with the same message as on a cold build. A change on disk that alters what the build must check SHALL take effect without clearing any cache.

#### Scenario: Violation after a warm passing run
- **WHEN** `make check` has passed, and then a listed violation is introduced (an unformatted file, a possible null return, a `TODO` without an issue, commented-out code, Javadoc, a failing unit, integration or business test, an inline version, a version catalog, a copied `gradle.properties`, a missing `CryptoSwapArchitectureTest`, a broken architecture rule) and `make check` is run again
- **THEN** it exits non-zero and reports that violation

#### Scenario: First domain class with a warm configuration cache
- **WHEN** `make check` has passed on a service with no domain code, and the first class added to its domain breaks a layering rule or has no unit test
- **THEN** `make check` fails on the layering rule, or on the mutation gate, with no cache cleared and no build file edited

#### Scenario: Violation reverted
- **WHEN** a violation that made `make check` fail is reverted
- **THEN** the next `make check` exits 0

### Requirement: The caches are documented
`docs/agents/harness.md` SHALL say how each cache is filled, locally and in CI, and how to clear each one.

#### Scenario: Suspected stale result
- **WHEN** an engineer or agent suspects a cached result and reads `docs/agents/harness.md`
- **THEN** they find the command that runs the build without the caches, and the commands that delete the local and the CI caches

### Requirement: Merged changes are checked
Every push to `main` SHALL run `make check` in CI, and a failure SHALL be reported on that commit. No CI run SHALL start for a pull request: before a pull request is merged, `make check` SHALL have passed on its head commit on the author's machine. Each run SHALL restore the Gradle state the run before it saved, and save its own.

#### Scenario: Pull request merged
- **WHEN** a pull request is merged, or a commit is pushed to `main` directly
- **THEN** one CI job runs `make check` and reports its result on that commit

#### Scenario: Pull request opened or updated
- **WHEN** a pull request is opened or a commit is pushed to it
- **THEN** no CI run starts

#### Scenario: Check fails on main
- **WHEN** `make check` exits non-zero in CI
- **THEN** the commit on `main` is shown as failed

#### Scenario: Two merges in quick succession
- **WHEN** a second commit reaches `main` while the run for the first is in progress
- **THEN** both runs complete, and neither is cancelled

### Requirement: Warm runs on main are fast
A CI run on `main` SHALL restore the Gradle User Home that an earlier run saved. When the push changes no build input, the `make check` step SHALL finish in under 90 seconds.

#### Scenario: Run restores the cache
- **WHEN** a CI run starts after an earlier run on `main` has saved the Gradle User Home
- **THEN** the run's log shows the Gradle User Home restored from cache

#### Scenario: Push that changes no build input
- **WHEN** a push to `main` changes only files that no task reads, such as documentation or the workflow
- **THEN** the `make check` step finishes in under 90 seconds

### Requirement: Tests bind no fixed port
No test source, test fixture or test resource of a backend build SHALL fix the port of the service under test or of a stubbed HTTP server: the service under test and each WireMock server SHALL listen on a port chosen when they start, and a test SHALL learn that port at run time. `make fast` SHALL fail on a fixed port and name the file and line. The production port in a service's base configuration is out of scope.

#### Scenario: Service started on a defined port
- **WHEN** a test starts the service on the port of its configuration (`DEFINED_PORT`)
- **THEN** `make fast` fails and names the file and line

#### Scenario: WireMock on a fixed port
- **WHEN** a test or fixture starts WireMock on a port number
- **THEN** `make fast` fails and names the file and line

#### Scenario: Fixed local URL in a test
- **WHEN** a test source or test resource names a local HTTP URL (`localhost`, `127.0.0.1`, `0.0.0.0`, `[::1]`) with a port number
- **THEN** `make fast` fails and names the file and line

#### Scenario: A local port nothing binds
- **WHEN** a test line names a local port that no test server binds, such as a CORS origin, and carries the comment `fixed-port-ok` with a reason
- **THEN** the check passes over that line

#### Scenario: The check stops detecting
- **WHEN** a change to the check means a line of its kept violating sample is no longer reported, or a line of its kept allowed sample is reported
- **THEN** `make fast` fails and names the sample line

#### Scenario: Test profile sets a port
- **WHEN** a test resource sets a port to a non-zero number
- **THEN** `make fast` fails and names the file and line

#### Scenario: Today's tests
- **WHEN** `make fast` runs on exchange-service's tests
- **THEN** the check passes, and no test source, base class or test profile names port 8080 or 4444

### Requirement: Random test ports are recorded and documented
An ADR SHALL record that business and WireMock tests use random ports, as a departure from the Testing and Project Structure standards, and why. `docs/agents/harness.md` SHALL describe the container suites as free to run in parallel, without a fixed-port precondition for adding a service.

#### Scenario: Reading the decision
- **WHEN** an agent looks in `docs/adr/` for how tests choose their ports
- **THEN** an ADR states random ports for the service under test and for WireMock, how a test learns each port, and the reason: parallel included builds, departing from the standards under ADR-0010

#### Scenario: Adding a second service
- **WHEN** an agent reads "A new service" and "Caches" in `docs/agents/harness.md`
- **THEN** neither says #51 must be settled first, and neither says the suites bind fixed ports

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

### Requirement: Java sources carry no explanatory comments
`make fast` SHALL fail on any comment in a Java source file of any build and any source set, outside an allow-list:
- Alone on its line: `// given`, `// when`, `// then`, `// when / then` (or `// when/then`), `// @formatter:off`, `// @formatter:on`, `// TODO(#<issue>): <text>`.
- Also after code: a `@SuppressWarnings` reason on the annotation's line (or alone on the line above it), and `// fixed-port-ok: <reason>`.

The rule SHALL check itself against kept allowed and violating samples on every run.

#### Scenario: An explanatory comment
- **WHEN** a Java file in any source set has a line comment such as `// The fixtures' Exchange in Refund Pending`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A comment after code
- **WHEN** a Java line holds code followed by a comment that is neither a suppression's reason nor a `fixed-port-ok`, including an allowed marker such as `int a = 0; // given`
- **THEN** `make fast` fails and names the file and line

#### Scenario: A block comment or Javadoc
- **WHEN** a Java file has a `/* ... */` or `/** ... */` comment, empty or not
- **THEN** `make fast` fails and names the file and line

#### Scenario: Slashes inside a string
- **WHEN** a Java string or text block contains `//` or `/*`, such as `"http://localhost"` or `"/internal/v1/**"`
- **THEN** the check passes over it

#### Scenario: Test markers
- **WHEN** a test has `// given`, `// when`, `// then`, `// when / then` or `// when/then` alone on a line
- **THEN** the check passes over it

#### Scenario: A marker with text after it
- **WHEN** a test has `// then: the client keeps the 409` or `// given a network fee`
- **THEN** `make fast` fails and names the file and line

#### Scenario: Formatter switches and tracked to-dos
- **WHEN** a file has `// @formatter:off`, `// @formatter:on` or `// TODO(#149): remove the copy`
- **THEN** the check passes over it, but not over `// TODO(#149): ` with no text after it

#### Scenario: Reason for a suppression
- **WHEN** a comment stands after a `@SuppressWarnings` on its line, or alone on the line directly above it, including `@java.lang.SuppressWarnings`
- **THEN** the check passes over it

#### Scenario: Not a suppression
- **WHEN** a comment stands two lines above a `@SuppressWarnings`, follows code on the line above it, merely mentions `@SuppressWarnings(` in its text, or follows a string holding that text
- **THEN** `make fast` fails and names the file and line

#### Scenario: A fixed port that nothing binds
- **WHEN** a test line carries `// fixed-port-ok: <reason>`
- **THEN** the check passes over it, but not over `// fixed-port-ok` without a colon and a reason

#### Scenario: The rule stops detecting
- **WHEN** a change to the rule means a line of its violating sample is no longer reported, or a line of its allowed sample is reported, or Checkstyle cannot audit the samples
- **THEN** `make fast` fails and names the sample line or the failed audit

#### Scenario: Today's sources
- **WHEN** `make fast` runs on the tree this change leaves
- **THEN** the check passes, and every test keeps the markers it had, a marker with text after it cut back to the bare marker

### Requirement: A business rule reads from names
Where a comment would have explained a business rule, the code SHALL say it with the name of a method, variable or constant, as `Exchange.refundAddressSettable()` does, because Java sources carry no explanatory comments. Such a refactor SHALL change no behaviour and no public method.

#### Scenario: Rules of exchange-service's core classes
- **WHEN** exchange-service's `Exchange`, `ExchangeCommandHandler`, `ExchangeWorkflowImpl`, `ExchangeWorkflowSignals` and `UnassignedDeposit` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of venue-service's core classes
- **WHEN** venue-service's `VenueOrder`, `Withdrawal`, `WithdrawalService` and `WithdrawalCommandHandler` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of custody-service's core classes
- **WHEN** custody-service's `Transfer`, `TransferCommandHandler`, `TransferService`, `Wallet` and `Deposit` are read beside the comments #149 deleted from them
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Rules of ledger-service's core classes
- **WHEN** ledger-service's `Account` is read beside the comments #149 deleted from it
- **THEN** every business rule one of those comments stated reads from a method, variable or constant name

#### Scenario: Behaviour unchanged
- **WHEN** those classes are refactored for their names
- **THEN** the unit, integration, Workflow and business tests pass with no change to any test source, and no public method is added, removed or renamed

### Requirement: Tests survive a loaded machine
A test SHALL fail only for a reason in the code, not because the machine is busy. A test profile's vendor read timeout SHALL be one that only a stub slowed on purpose exceeds, and every relation a profile states between its timeouts, claims and binding back-off SHALL hold. A container SHALL be given a start-up timeout that covers a loaded machine, stated where the container is made.

#### Scenario: A normal vendor answer on a loaded machine
- **WHEN** a WireMock vendor stub with no delay answers more slowly than usual because other suites run at once
- **THEN** the call completes within the test profile's 3 s vendor read timeout (venue-service, custody-service, compliance-service)

#### Scenario: A timeout is still proved
- **WHEN** a test proves a vendor or client timeout with a stub slowed on purpose
- **THEN** the stub's delay exceeds the read timeout the test runs with, and the test sees the timeout

#### Scenario: A profile's stated relations hold
- **WHEN** venue-service's test profiles raise the Binance read timeout to 3 s
- **THEN** the `venue-order` and `withdrawal` claims (11 s) outlast two Binance calls of 2 s connect and 3 s read, and the binding's waits (16 s) outlast the claims

#### Scenario: The venue-service client test on a loaded machine
- **WHEN** `VenueServiceClientTest` runs with Gradle's default worker count on a loaded machine
- **THEN** a stub that answers without a delay is read within the test's 4 s read timeout, and the 5 s stub still times out

#### Scenario: Containers start on a loaded machine
- **WHEN** a service's Kafka or MySQL container, or exchange-service's Temporal dev server, starts while other suites start theirs
- **THEN** Testcontainers waits up to 3 minutes for it, as `STARTUP_TIMEOUT_ON_A_LOADED_MACHINE` in the service's `TestcontainersConfiguration` states

### Requirement: A business test proves silence from a settled Exchange
An exchange-service business test that asserts no further record reaches a topic, or no further email is sent, SHALL wait for the Exchange to be settled and then read the topic to its end, not wait a fixed period. An Exchange is settled when, in two passes in a row with nothing moved between them, every record sent to the service has been consumed, its Workflow has no work pending and no timer due within 5 s, and its outbox holds no record still to relay.

#### Scenario: A late record from an Activity is caught
- **WHEN** the service publishes an extra record from an Activity 2 to 3 s after the end state the test awaited
- **THEN** the test that asserts no such record fails

#### Scenario: A record from a timer due within 5 s is caught
- **WHEN** the Exchange's Workflow holds a timer due within 5 s whose firing publishes a record
- **THEN** the test does not read the topic before that record is published, and a test that asserts no such record fails

#### Scenario: A redelivered inbound record is consumed before the read
- **WHEN** a test sends an inbound record again and asserts the service acted on it once
- **THEN** the topic is read only after the service has consumed the redelivered record and relayed what it caused

#### Scenario: A slow outbox relay is caught
- **WHEN** a record waits in the outbox longer than usual before it is relayed
- **THEN** the test does not read the topic before the record is relayed, and a test that asserts no such record fails

#### Scenario: An Exchange that does not settle fails the test
- **WHEN** an Exchange is not settled within the test's patience
- **THEN** the test fails and says which condition did not hold, rather than reading the topic

#### Scenario: One wait for several topics
- **WHEN** a test asserts on two or more topics after the same action
- **THEN** it waits for the Exchange to settle once and reads each topic to its end
