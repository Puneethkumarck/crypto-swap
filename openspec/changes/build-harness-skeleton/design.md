# Design

## Context

See proposal.md for motivation. The constraints that shape the approach:

- The repo has no code. ADR-0008 and ADR-0010 fix the shape: one repository, each service its own three-module Gradle build, a root composite build including them.
- The [Project Structure and Build Configuration](https://claude.ai/artifact/PHT21RnVf3UCc4NXuZQeR1) standard gives the per-service build files "copy as written" in Groovy DSL, with no `buildSrc`, convention plugins or version catalog. It gives no configuration for Spotless, Error Prone, NullAway, Checkstyle, PIT, japicmp, the Makefile, CI or the composite root. Those are designed here.
- The [Architecture Standards](https://claude.ai/artifact/5mwpdRjK5yjvdTnjgX74mE) give `ArchitectureTest` in full and require it at `src/integration-test/java/com/{org}/{service}/ArchitectureTest.java`. No standard gives source for the crypto-swap rules.
- ADR-0014 removes SQS, SNS and LocalStack, which the standard's build files still list. The ADR wins.
- Decided by the user: v1 uses no OAuth2, no Secrets Manager and no AWS service of any kind. Recorded in ADR-0015, which refines ADR-0010 (Spring Cloud AWS, "The platform is AWS") and ADR-0012 (the JWT on non-public routes).
- Verified on this machine: an included build does not inherit the including build's `gradle.properties`; a `gradle.properties` symlink inside the included build is read by its settings (`pluginManagement`) and its projects, under the composite and standalone.
- The development machine has JDK 23 and Gradle 9.4.1, not Java 25.
- Decided with the user: the skeleton declares only the dependencies an empty service and its gates need, and exchange-service stays literally empty, with no domain code.

Read the standards through the Claude Docs connector before implementing; the links are in `docs/agents/harness.md`.

## Goals / Non-Goals

**Goals:**

- Every gate in the specs is wired on day one and has been seen to fail once, using a temporary violation where the empty service gives it nothing to check.
- A second service can be scaffolded by copying exchange-service's build files and adding one `includeBuild` line.
- `make fast` stays under a minute warm and needs no Docker.

**Non-Goals:**

- Running a service build on its own outside the root composite. All commands run from the repository root.
- Publishing artifacts, branch protection and CODEOWNERS (#5).
- Access control. OAuth2 is not used in v1, so the standard's JWT resource server is not added now or later. The public route list (ADR-0012) and whatever protects the non-public routes arrive with the first ticket that adds a route; until then the service exposes only actuator health.
- Choosing between Spring Cloud Stream and plain Spring Kafka for consumers and publishers. The skeleton only connects to the broker.
- Any domain type: `Asset`, `CryptoAmount` and the Architecture Standard's shared building blocks (`StateMachine`, `EventRouting`, `ApiError` and so on).
- Windows checkouts.

## Decisions

### D1. Repository layout

```text
/
├── settings.gradle            # includeBuild 'platform/architecture-rules', 'exchange-service'
├── build.gradle               # lifecycle tasks that delegate to included builds; version-pin check
├── gradle.properties          # every version
├── gradlew, gradle/wrapper/   # the only wrapper
├── Makefile
├── config/                    # checkstyle/, spotless/ shared by all builds
├── platform/architecture-rules/   # shared test fixture (D6)
├── exchange-service/
│   ├── settings.gradle, build.gradle, lombok.config, gradle/scripts/publish-lib.gradle
│   ├── gradle.properties -> ../gradle.properties
│   ├── exchange-service/
│   ├── exchange-service-api/
│   └── exchange-service-client/
└── .github/workflows/, .claude/settings.json, .gitignore
```

Module names follow issue #4 and ADR-0010 (`{service}` reads as `exchange-service` for modules and artifacts, `exchange` for the package and group). The alternative reading of the standard, modules named `exchange`, `exchange-api` and `exchange-client`, contradicts the issue's acceptance criteria.

The root build has no source. Its `build.gradle` registers `spotlessApply`, `fast` and `check`, each depending on the same-named task of every included build through `gradle.includedBuild(name).task(...)`.

### D2. One `gradle.properties`, shared by symlink

Each included build has a committed symlink `gradle.properties -> ../gradle.properties` (or `../../` for `platform/architecture-rules`). Verified to work for `pluginManagement` and project properties.

Alternatives: a copy per build (the "one file" rule is then false and copies drift); loading the root file from each `settings.gradle` (does not make `${springBootVersion}` available to `pluginManagement` the way the standard's settings file reads it, so the "copy as written" file would have to change); a version catalog (forbidden by the issue).

Property names follow the standard: library in camelCase plus `Version`, images as `mysqlImage` and `kafkaImage`. New properties this change needs follow the same rule (for example `spotlessVersion`, `errorProneVersion`, `nullawayVersion`, `checkstyleVersion`, `pitestVersion`, `japicmpVersion`, `jspecifyVersion`, `gradleVersion`, `foojayResolverVersion`). Values are resolved at implementation time: the latest stable release of each, confirmed to run on Java 25. Where a tool's latest release does not yet support Java 25 bytecode, take the newest release that does and note it beside the property.

The root build's `verifyVersionPins` task, part of `fast`, fails when any `*.gradle` file contains a dependency or plugin coordinate with a literal version, or when a `libs.versions.toml` exists.

### D3. Java 25 and the wrapper

One Gradle wrapper at the root, pinned to the version in `gradle.properties` (the standard names Gradle 9.9; use the latest stable that supports Java 25 toolchains). Each build's `settings.gradle` applies the foojay toolchain resolver so the Java 25 toolchain is downloaded when absent; the build itself runs on whatever JDK launches Gradle. CI installs Temurin 25 with `actions/setup-java` so nothing is downloaded there.

Alternative: require engineers to install JDK 25. Rejected because "clone and run `make fast`" would then fail on a stock machine.

### D4. Build files: the standard's, trimmed and extended

The four per-service root files and three module build files are copied from the standard, placeholders replaced, with these recorded differences:

- **Removed for v1 (ADR-0014 and ADR-0015)**: everything from AWS and OAuth2. That is the Spring Cloud AWS BOM and its `springCloudAwsVersion` property, the SQS, SNS and Secrets Manager starters, `spring-cloud-aws-testcontainers`, LocalStack and `localstackImage`, the OAuth2 resource-server starter in the application module, the OAuth2 client starter in the `-client` module, and `spring-boot-starter-security-test`. Their configuration goes with them: no `spring.config.import` for Secrets Manager, no `spring.cloud.aws.*`, no `spring.security.oauth2.*`, no `AUTH_ISSUER_URI` or `AWS_REGION`, no `application.resource-name-prefix`, and no LocalStack or dummy AWS keys in the local profiles. No later ticket adds these back.
- **Deferred (user decision, minimal skeleton)**: the Spring Cloud BOM, Namastack outbox, OpenFeign, ShedLock, Sentry, Spring Cloud Stream, `nv-i18n`, `uuid-creator`, the `otherService` lines, PDF and CSV. Each is added back from the standard by the ticket that first uses it.
- **Kept**: webmvc, validation, actuator with the Prometheus registry, JPA, Flyway with `flyway-mysql`, the MySQL driver, Lombok, MapStruct, the test fixtures and Testcontainers (MySQL, Kafka), WireMock, Awaitility, ArchUnit, and Spring Boot's Kafka starter so the context connects to the broker container.
- **Added**: the quality plugins (D5), JSpecify, the `architecture-rules` fixture (D6), the `architectureTest` task (D7), PIT and japicmp (D8).

Quality configuration sits inline in the service root `build.gradle` `subprojects {}` block, as the standard does for JaCoCo. Alternative: a shared script plugin under the repo root. Rejected for now because a script plugin cannot cleanly apply third-party plugins, and the standard already has services copy their root build file.

`application.yml` carries only the standard's settings that apply: port, application name, datasource from environment variables, Flyway, Jackson `write-bigdecimal-as-plain`, Kafka bootstrap servers from the environment, logging levels and actuator exposure. Secrets such as the database password are read from environment variables only. `application-local.yml` and the two `application-test.yml` files follow the standard's table minus what is removed or deferred. The `db/migration` folder exists with no migration; the first ticket that needs a table adds `V1`.

`exchange-service-api` and `exchange-service-client` hold only a `package-info.java` at `com.cryptoswap.exchange.api.model` and `com.cryptoswap.exchange.client`.

### D5. Formatting, compile checks and style

- **Spotless** with the Eclipse JDT formatter and a committed profile at `config/spotless/eclipse-formatter.xml`: two-space indent and two-space continuation, matching the standard's code samples. Import order: static imports, `com.cryptoswap`, third-party, `java`, `jakarta`, `org`; unused imports removed; `// @formatter:off` and `// @formatter:on` honoured. Alternative: google-java-format, rejected because it fixes its own import order and a four-space continuation.
- **`ArchitectureTest.java` is excluded from Spotless and Checkstyle** by path. It is carried verbatim and its static imports are not in the project's order; reformatting it would make it differ from the standard.
- **Error Prone with NullAway** on `main` and `testFixtures` source sets of every module: NullAway at error severity, annotated packages `com.cryptoswap`, JSpecify annotations, warnings in generated code disabled. Test source sets run Error Prone without NullAway, because mocks and fixtures null freely.
- **Checkstyle** with a two-rule configuration at `config/checkstyle/checkstyle.xml`: a `TODO` must read `TODO(#<issue>)`, because this repo's tickets are GitHub issues; and a line comment that ends in `;`, `{` or `}` is treated as commented-out code. The second is a heuristic; a false positive is fixed by rewording the comment.

### D6. The shared crypto-swap rules

A small included build, `platform/architecture-rules` (group `com.cryptoswap.platform`, artifact `architecture-rules`), is a `java-library` exposing ArchUnit and one class of rules that take a service's base package and its imported classes. ADR-0008 allows shared test fixtures; domain code is still not shared. Each service adds it to `integrationTestImplementation` by coordinates, which the composite substitutes with the source build, and has a `CryptoSwapArchitectureTest` at its base package in `src/integration-test` that applies every rule.

Alternatives: copy the rules into each service (a service can then weaken its copy); put them in `exchange-service-api` test fixtures (other services would depend on exchange-service for build rules).

The rules, with `BASE` the service's base package:

| Rule | Predicate |
| --- | --- |
| Injected `Clock` | No class in `BASE.domain..` or `BASE.application.job..` calls: `now()` or `now(ZoneId)` on `Instant`, `LocalDate`, `LocalTime`, `LocalDateTime`, `OffsetDateTime`, `OffsetTime`, `ZonedDateTime`, `Year` or `YearMonth`; `System.currentTimeMillis()` or `System.nanoTime()`; `Clock.systemUTC()`, `Clock.systemDefaultZone()` or `Clock.system(ZoneId)`; the no-argument `java.util.Date` constructor; `Calendar.getInstance(..)`. `now(Clock)` is allowed. |
| No floating point | No class in `BASE.domain..`, `BASE.api.model..` or `BASE.infrastructure.db..` declares a field, method parameter or method return of type `double`, `float`, `Double` or `Float`. |
| Amount placement | No class under `BASE` depends on both of: (`BASE.domain.common.model.CryptoAmount` or `BASE.domain.common.model.Asset`) and (`com.neovisionaries.i18n.CurrencyCode` or `BASE.domain.common.model.Money`). The amount types themselves are exempt from nothing: `CryptoAmount` may not mention `CurrencyCode`. |

Types are matched by fully qualified name, so the rules compile and pass before `CryptoAmount`, `Asset`, `Money` or `CurrencyCode` exist in a service. `domain.common.model` is where the Architecture Standard puts `Money`, and ADR-0013 puts the crypto types beside it; a service that places them elsewhere would slip past the rule, so the first ticket that adds `CryptoAmount` confirms the rule fires on the real type. Each rule allows an empty selection, because a new service may have no jobs or persistence models yet. The amount rule has no exemption for a rate-conversion type; the first ticket that converts crypto to fiat adds a named one and its violation sample.

The rule cannot prove the positive half of ADR-0013, that every coin amount is a `CryptoAmount` and not a bare `BigDecimal`. That stays a review matter; the floating-point and separation rules are what the build holds.

**Durable violation proofs.** The fixture build's own tests hold, per rule, a violating sample class and a compliant sample class under a sample base package, and assert that the rule rejects the first and accepts the second. They run in `fast`, so a rule that stops detecting fails the build permanently, not only on the day it was written. In addition, the wiring is proved once end to end: a temporary violation in exchange-service is shown to fail `make fast`, then removed, and the output is quoted in the pull request.

The root build's `fast` also fails when an included service build lacks `CryptoSwapArchitectureTest.java` at its base package.

### D7. `ArchitectureTest` in `make fast`

`ArchitectureTest` stays where the standard puts it, in `src/integration-test`. A second `Test` task, `architectureTest`, uses the integration-test suite's compiled classes and runtime classpath and includes only `*ArchitectureTest` classes (the verbatim one, `TestPackageArchitectureTest` and `CryptoSwapArchitectureTest`). None of them starts Spring or a container. `fast` depends on `architectureTest`; `integrationTest` excludes the same classes so they do not run twice in `check`.

Alternative: move the class to `src/test`. Rejected because the standard fixes its location and a later standards audit would flag it.

### D8. Green on an empty service, gate by gate

exchange-service has an application class and no domain code. Two gates cannot pass as written on that, and switching them off by hand would leave an allowance someone has to remember to remove. So both allowances are computed by the build from one fact: whether `src/main/java/com/cryptoswap/exchange/domain` holds any Java source other than `package-info.java`. The moment a domain class exists, both gates apply with nothing edited.

- **ArchUnit**: the verbatim `domainIsFrameworkFree` and `domainUsesSpringOnlyForWiringAndTransactions` rules select classes in `domain..` and fail on an empty selection. While the domain is empty, the `architectureTest` task sets ArchUnit's `archRule.failOnEmptyShould` to `false` by system property (`archunit.` prefix); otherwise it is left at its default. The class is not edited. If the system-property override does not work in the pinned ArchUnit release, the build generates the equivalent `archunit.properties` into the test resources under the same condition.
- **PIT**: targets `com.cryptoswap.exchange.domain.*` with the unit tests at a 70% mutation threshold, run by `check` only. `failWhenNoMutations` is `false` while the domain is empty and `true` otherwise.
- **JaCoCo**: no allowance. The only production code is the application class; the context integration test starts it through its `main` method (`@SpringBootTest(useMainMethod = ALWAYS)`), so its lines are covered. With no branches in the module, the branch ratio has nothing to measure; confirm the verification task passes in that state and does not need an allowance.
- **japicmp**: each `-api` module compares its jar with `group:artifact:${exchangeServiceApiBaselineVersion}`. The property is empty until #5 publishes a first version; while empty, the task is skipped and logs one line saying so.

`package-info.java` files in the three layer packages carry no annotations, so they produce no class and do not count as domain code.

Each gate is still proved once during implementation with a temporary change that is then removed, with the failure output quoted in the pull request: an untested class for JaCoCo; a domain class with an assertion-free test for PIT (which also shows both allowances switching off by themselves); a framework import in that domain class for the two ArchUnit rules; and for japicmp, a locally published baseline (the publish script's `build/repo` fallback) followed by removing a public member.

Alternative: add `Asset` and `CryptoAmount` now so the gates run against real code. Offered to the user and declined, to keep the ticket to the issue's "empty exchange-service".

### D9. Tests the skeleton carries

- **Unit**: none in exchange-service; the shared rules' own tests live in `platform/architecture-rules`.
- **Integration**: the verbatim `ArchitectureTest`; `TestPackageArchitectureTest` as the Testing Standard describes; `CryptoSwapArchitectureTest`; a context test extending `FullContextIntegrationTest` that asserts the context starts through `main` against the MySQL and Kafka containers and that Flyway ran.
- **Business**: one test extending `BusinessTest` that starts the full server on its fixed port and reads actuator health over HTTP. It does not use `exchange-service-client`, which has no client yet; the first ticket with an endpoint switches it.
- **Test fixtures**: `TestcontainersConfiguration` with MySQL and Kafka containers from the image properties, and `TestUtils` from the Testing Standard. `FullContextIntegrationTest` is the standard's class trimmed to what the skeleton has: `@SpringBootTest`, `@ActiveProfiles("test")`, `@Import(TestcontainersConfiguration.class)` and the `ObjectMapper`. The standard's test-binder import, `InputDestination`, `OutputDestination` and `message(event)` helper belong to Spring Cloud Stream, which is deferred (D4), and are added with the messaging decision. `BusinessTest` is likewise the standard's class without the service client and `BusinessTestMapper`. `RestControllerAbstractTest` and `StubDefinition` wait for the first controller and the first called service.

### D10. Makefile and CI

`fmt`, `fast` and `check` call the root wrapper's `spotlessApply`, `fast` and `check`. `check` in each service already depends on the integration and business suites and the JaCoCo verification (standard); this change adds `pitest` and `japicmp` to it, and `check` depends on `fast`.

CI is one workflow, triggered by `pull_request`, with read-only repository permissions: check out, install Temurin 25, set up Gradle with caching, run `make check`, upload test and coverage reports when it fails. It uses no secrets, so it is safe for pull requests from forks.

### D11. Agent settings

`.claude/settings.json`, committed:

- **Deny**: reading `.env`, `.env.*`, `secrets/**`, `*.pem`, `*.key`, `*.p12`, `*.jks`, `credentials*.json`, anywhere in the tree; `git push` commands that target `main` or carry `--force`, `-f` or `--force-with-lease`.
- **Hooks**: after `Edit` and `Write` tool calls, run `make fmt`; on `Stop`, run `make fast` and block the stop with its output when it fails, guarding against re-entry so a persistently failing check cannot loop for ever.

Use the `update-config` skill for the exact settings syntax. `.gitignore` ignores `.claude/settings.local.json`, `.env*`, `build/` and `.gradle/`. The untracked `.claude/skills` and `.agents/` directories are outside this change.

## Risks / Trade-offs

- [A tool's latest release does not support Java 25 (PIT, Error Prone, JaCoCo, Lombok and MapStruct are the likely ones)] → Check each at implementation time; pin the newest release that works and note it. If one has no working release, stop and raise it; do not lower the Java version or drop the gate.
- [Symlinked `gradle.properties` breaks on a checkout without symlink support] → Windows is a non-goal; `verifyVersionPins` also fails when an included build's `gradle.properties` is not a link to the root file, so a copied file is caught.
- [`make fmt` after every edit and `make fast` at every stop slow an agent down] → Both rely on the Gradle daemon and up-to-date checks; measure `make fast` warm and record the figure. If it exceeds a minute, move the slowest step to `check` and say so in `harness.md`.
- [The Stop hook traps an agent when `make fast` fails for an environmental reason] → The re-entry guard lets the second stop through, with the failure reported.
- [The commented-out-code heuristic flags prose comments] → Narrow the pattern on the first false positive; it is two lines of configuration.
- [The coverage, mutation and domain layering gates run against no real code until the first feature ticket] → Each is proved once with a temporary violation (D8), and the allowances end by themselves when the domain gets a class. The first ticket that adds domain code confirms all three in its own `make check`.
- [`platform/architecture-rules` is a sixth build with a group outside ADR-0010's five service groups] → ADR-0008 allows shared test fixtures; it holds test rules only and is never deployed or published.
- [NullAway and Lombok disagree on generated code] → Generated-code warnings are disabled; if a Lombok pattern still trips NullAway, fix the code, not the check, or record the exception in an ADR.
- [Deferred dependencies mean the skeleton differs from "every service declares every dependency"] → The differences are listed in D4 and each has an owner ticket; the Project Structure standard should gain a note that crypto-swap adopts the list as features need it.
- [The service runs with no authentication] → Only actuator health is exposed, and the service is not deployed by this change.
- [The standards still list AWS and OAuth2 dependencies, and an agent copying them would add them back] → ADR-0015 records the decision, and the skeleton's dependency check (task 3.3) fails on any `io.awspring`, AWS SDK or OAuth2 artifact.

## Migration Plan

Nothing is deployed. The change lands as one pull request on a feature branch; its own CI run is the first use of the workflow. Rollback is reverting the pull request.

## Open Questions

- With no OAuth2, how operators reach the Ops Console API and how services authenticate calls to each other (the standard uses JWTs for both). ADR-0015 leaves this to the first ticket that adds such a route. It does not affect this change, which has no route beyond actuator health, but it needs its own ADR before #35 (operator access) or the first internal API.

- Spring Cloud Stream's Kafka binder (the standard) or plain Spring Kafka (which ADR-0014's error-handler wording suggests) for listeners and publishers. Decided by the first ticket that publishes or consumes an event; the skeleton works with either.
