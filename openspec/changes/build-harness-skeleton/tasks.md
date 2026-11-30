# Tasks

Before starting: work on a feature branch, not `main`. Read the Project Structure, Architecture, Coding and Testing standards through the Claude Docs connector (links in `docs/agents/harness.md`); design.md lists every place this change differs from them. Docker must be running for groups 6 to 8.

## 1. Root build, wrapper and versions

- [x] 1.1 Resolve the latest stable release of Gradle, Spring Boot 4, the Spring dependency-management plugin, Lombok, MapStruct and its Lombok binding, JSpecify, ArchUnit, WireMock, JaCoCo, Spotless, Error Prone and its Gradle plugin, NullAway, Checkstyle, PIT (Gradle plugin, engine and JUnit 5 plugin), japicmp, the foojay resolver, and the `mysql:8.4` and Kafka images; confirm each supports Java 25 and write them to the root `gradle.properties` using the standard's naming, with an empty `exchangeServiceApiBaselineVersion`. Verify: every property has a value and a one-line note exists beside any that is not the latest release
- [x] 1.2 Add the Gradle wrapper at the root at the pinned version, plus `.gitignore` (`build/`, `.gradle/`, `.env*`, `.claude/settings.local.json`). Verify: `./gradlew --version` prints the pinned version and `git status` shows no build output
- [x] 1.3 Add root `settings.gradle` (includes `platform/architecture-rules` and `exchange-service`) and root `build.gradle` with `spotlessApply`, `fast` and `check` delegating to every included build. Verify: `./gradlew tasks` lists the three tasks (complete once groups 2 and 3 have created the included builds)
- [x] 1.4 Add `verifyVersionPins` to the root build and make root `fast` depend on it: fails on a literal version in any `*.gradle` file, on any `libs.versions.toml`, and on an included build whose `gradle.properties` is not a symlink to the root file. Verify: add an inline version, then a `libs.versions.toml`, then replace a symlink with a copy; each fails the task with the file named; revert all three

## 2. Shared crypto-swap rules (`platform/architecture-rules`)

- [x] 2.1 Scaffold the included build (settings with the foojay resolver, `java-library`, Java 25 toolchain, ArchUnit as `api`, `gradle.properties` symlink, `fast` and `check` tasks running its tests). Verify: `./gradlew :architecture-rules:build` succeeds through the composite
- [x] 2.2 Implement the injected-`Clock` rule as in design D6, with a violating and a compliant sample class and a test asserting the rule rejects the first and accepts the second, covering one `now()` call, `System.currentTimeMillis()` and `Clock.systemUTC()`. Verify: the test passes, and fails when the rule's predicate is emptied
- [x] 2.3 Implement the no-floating-point rule with samples and a test covering a field, a parameter and a return type, primitive and boxed. Verify: as 2.2
- [x] 2.4 Implement the amount-placement rule, matching types by fully qualified name, with sample `CryptoAmount`, `Asset` and `Money` types under the sample base package's `domain.common.model`, and a test covering `CryptoAmount` beside `CurrencyCode`, `Asset` beside `Money`, and a fiat-only class that passes. Verify: as 2.2

## 3. exchange-service build files and modules

- [x] 3.1 Create `exchange-service/` root files from the standard (`settings.gradle`, `build.gradle`, `lombok.config`, `gradle/scripts/publish-lib.gradle`) with placeholders replaced, the foojay resolver added, the `gradle.properties` symlink, and the removals and deferrals in design D4. Verify: `./gradlew :exchange-service:projects` (or the composite equivalent) lists the three modules under group `com.cryptoswap.exchange`
- [x] 3.2 Create `exchange-service-api` and `exchange-service-client` build files from the standard minus the removed and deferred dependencies in D4 (so no OAuth2 client starter in `-client`), each with a `package-info.java` at its base package. Verify: both modules compile and produce a jar
- [x] 3.3 Create the application module build file from the standard: the `integrationTest` and `businessTest` suites, configuration inheritance, the kept dependencies in D4, the `architecture-rules` fixture on `integrationTestImplementation`, the JaCoCo verification wired into `check`. Verify: `./gradlew :exchange-service:exchange-service:dependencies --configuration runtimeClasspath` shows no deferred library, and a `verifyNoAwsOrOauth` task wired into `fast` fails when any module's runtime or test classpath contains an `io.awspring`, `software.amazon.awssdk`, `com.amazonaws`, LocalStack or `spring-security-oauth2` artifact; adding the OAuth2 resource-server starter temporarily fails `fast`, then remove it
- [x] 3.4 Add `ExchangeServiceApplication` with `@ConfigurationPropertiesScan`, `application.yml` and `application-local.yml` (no Secrets Manager import, no `spring.cloud.aws` or `spring.security.oauth2` keys, secrets from environment variables), the empty `db/migration` folder and the `application`, `domain` and `infrastructure` packages, each holding only an unannotated `package-info.java`. Verify: the module compiles, the packages exist under `com.cryptoswap.exchange` and no other production class exists

## 4. Formatting, compile checks and style

- [x] 4.1 Add `config/spotless/eclipse-formatter.xml` and configure Spotless in the service's `subprojects {}` (two-space indent and continuation, the import order in D5, unused imports removed, `@formatter:off/on`, `ArchitectureTest.java` excluded). Verify: mis-indent a file and scramble its imports; `spotlessCheck` fails naming it and `spotlessApply` restores it
- [x] 4.2 Configure Error Prone with NullAway as in D5 (error severity, `com.cryptoswap` annotated, JSpecify, off for generated code, NullAway only on `main` and `testFixtures`). Verify: a temporary method returning `null` without `@Nullable` fails compilation; remove it
- [x] 4.3 Add `config/checkstyle/checkstyle.xml` with the `TODO(#issue)` rule and the commented-out-code rule; apply Checkstyle to all source sets except `ArchitectureTest.java`. Verify: a bare `TODO` comment and a commented-out statement each fail Checkstyle; `// TODO(#4): …` passes; remove them
- [x] 4.4 Apply Spotless, Error Prone and Checkstyle to `platform/architecture-rules` with the same `config/` files, its deliberate-violation sample classes excluded only where a check would reject the violation itself. Verify: `./gradlew fast` covers that build and passes
- [x] 4.5 Add the service-level `fast` task (Spotless check, compilation of every source set, Checkstyle, `test`, `architectureTest`). Verify: `./gradlew fast` runs those tasks for all three modules and starts no container

## 5. Architecture tests

- [x] 5.1 Add `ArchitectureTest` at `src/integration-test/java/com/cryptoswap/exchange/ArchitectureTest.java`, copied from the Architecture Standard with only the placeholders replaced. Verify: a diff against the standard's source shows only the package and `BASE` lines differ
- [x] 5.2 Add `TestPackageArchitectureTest` (Testing Standard) and `CryptoSwapArchitectureTest` applying every shared rule, both at the base package of the integration-test source set. Verify: both compile and pass
- [x] 5.3 Add the `architectureTest` task (D7) with the empty-domain allowance computed as in D8, and exclude `*ArchitectureTest` from `integrationTest`. Verify: with the domain empty, `./gradlew fast` runs the three architecture test classes green without Docker running; with a temporary domain class added, the task's `archRule.failOnEmptyShould` override is no longer set
- [x] 5.4 Make root `fast` fail when an included service lacks `CryptoSwapArchitectureTest.java` at its base package. Verify: temporarily renaming the file fails `fast` naming the service; restore it
- [x] 5.5 Prove the rules end to end in exchange-service, one temporary domain class at a time: one calling `Instant.now()`; one with a `double` field; one importing a Spring web type; one importing an infrastructure class; and, with temporary `CryptoAmount` and `Asset` stand-ins in `domain.common.model` and `nv-i18n` added temporarily, one using `CryptoAmount` beside `CurrencyCode`. Verify: `./gradlew fast` fails for each with the class named; remove every temporary class and dependency, confirm `git status` shows none left, and keep the five failure outputs for the pull request

## 6. Integration and business tests

- [x] 6.1 Add test fixtures: `TestcontainersConfiguration` (MySQL and Kafka from `mysqlImage` and `kafkaImage`, both `@ServiceConnection`), `FullContextIntegrationTest` trimmed as in D9, and `TestUtils` from the Testing Standard. Verify: the fixtures compile and reference no LocalStack, AWS, Spring Security or Spring Cloud Stream type
- [x] 6.2 Add the integration `application-test.yml` and a context integration test that starts the application through its `main` method (`useMainMethod = ALWAYS`) and asserts the context is up against both containers and Flyway ran. Verify: `./gradlew integrationTest` passes with Docker running and the log shows MySQL 8.4 and the pinned Kafka image
- [x] 6.3 Add the business `application-test.yml`, the `BusinessTest` base class and one business test that reads actuator health from the running server over HTTP. Verify: `./gradlew businessTest` passes and the test fails if the server is not listening

## 7. Full-check gates, Makefile and docs

- [x] 7.1 Add the `Makefile` with `fmt`, `fast` and `check` calling the root wrapper. Verify: each target runs from a clean clone; `make fast` passes with Docker stopped
- [x] 7.2 Confirm the JaCoCo gate on the empty service. Verify: `make check` passes the coverage verification with only the application class present; a temporary untested class with a branch fails the gate with the ratio shown; remove it and keep the output for the pull request
- [x] 7.3 Add PIT on `com.cryptoswap.exchange.domain.*` at a 70% mutation threshold, wired into `check` only, with `failWhenNoMutations` computed from whether the domain has code (D8). Verify: with the domain empty `make check` passes; a temporary domain class with an assertion-free unit test fails the gate with no configuration edited; remove both and keep the output for the pull request
- [x] 7.4 Add japicmp to `exchange-service-api` against `exchangeServiceApiBaselineVersion`, skipped with a logged notice while the property is empty, wired into `check`. Verify: with the property empty `make check` logs the skip; then publish the module to the local `build/repo`, add a public type, publish, set the baseline, remove the type, and see `check` fail naming it; revert, leaving the property empty, and keep the output for the pull request
- [x] 7.5 Measure `make fast` warm. Verify: the time is recorded in the pull request; if over a minute, the slowest step is identified and the finding raised before moving anything
- [x] 7.6 Update `docs/agents/harness.md`: prerequisites (Docker for `check`, JDK provisioned by the build), versions shared by symlink, the `TODO(#issue)` form, the no-AWS-or-OAuth2 dependency check (ADR-0015), which listed checks exist after this change and which arrive with later tickets. Verify: every command and path the doc mentions exists and runs as written

## 8. CI and agent settings

- [x] 8.1 Add `.github/workflows/check.yml`: on `pull_request`, read-only permissions, Temurin 25, Gradle setup with caching, `make check`, reports uploaded on failure. Verify: the pull request for this change shows the job passing
- [x] 8.2 Add `.claude/settings.json` with the deny rules in D11, using the `update-config` skill for syntax. Verify: in a session, reading a scratch `.env` file, `git push origin main` and `git push --force` are each denied (use a dry run or a throwaway remote for the pushes), and pushing a feature branch is not
- [x] 8.3 Add the hooks: `make fmt` after `Edit` and `Write`, `make fast` on `Stop` with the failure output returned and a re-entry guard. Verify: an agent edit that mis-formats a Java file is reformatted without being asked; with a temporary failing unit test the stop is blocked once with the output shown; remove the test

## 9. Integration check

- [x] 9.1 From a fresh clone of the branch on a machine without JDK 25, run `make fast` then `make check`. Verify: both exit 0 and the Java 25 toolchain was provisioned by the build
- [x] 9.2 Open the pull request for #4 with the kept failure outputs (5.5, 7.2, 7.3, 7.4), the `make fast` timing, the lists of removed and deferred dependencies and any version not at its latest release. Verify: every acceptance criterion in issue #4 is ticked or its difference explained, and CI is green

## Workflow follow-up

- The first ticket that adds domain code to exchange-service confirms in its own `make check` that the domain layering rules, the coverage gate and the mutation gate ran against it, and that the amount rule fires on the real `CryptoAmount`.
- After merge, #5 publishes the first `exchange-service-api` version and sets `exchangeServiceApiBaselineVersion`.
- Add a note to the Project Structure standard that crypto-swap adopts the per-service dependency list as features need it, and that SQS, SNS and LocalStack are removed (ADR-0014).
- Before #35 or the first internal API, record an ADR for what admits operators and other services to non-public routes.
- Archive this change once the pull request is merged.
