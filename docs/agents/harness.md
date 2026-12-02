# Coding harness

How an agent gets fast, mechanical feedback in this repo. The rule behind it: when a mistake repeats, add a check, not more prose. Decisions behind the stack are in ADR-0010 to ADR-0016.

## Standards

Code, build and tests follow the shared engineering standards (ADR-0010). They are Claude artifacts; read the one for your area through the Claude Docs connector before working there:

| Area | Standard |
| --- | --- |
| Index and precedence | [Engineering Standards](https://claude.ai/artifact/E71vc1FPGtD4c1MWkPy1Ef) |
| Layers, flows, building blocks, `ArchitectureTest` | [Architecture Standards](https://claude.ai/artifact/5mwpdRjK5yjvdTnjgX74mE) |
| Modules, build files, versions, packages, configuration | [Project Structure and Build Configuration](https://claude.ai/artifact/PHT21RnVf3UCc4NXuZQeR1) |
| Code style | [Coding Standards](https://claude.ai/artifact/3njNEGsu5wh6C72w3WUGoa) |
| Tests | [Testing Standards](https://claude.ai/artifact/8vnrhprzF3QPsLDKuyeatr) |

Where a standard and an ADR in `docs/adr/` disagree, the ADR wins. Where a standard and a check disagree, the check is what holds. Without connector access, rely on the checks and the ADRs.

## Prerequisites

- **Docker**, running, for `make check`. `make fmt` and `make fast` need none. Testcontainers does not follow the Docker CLI context, so the `Makefile` passes it the active context's endpoint when `DOCKER_HOST` is not set (OrbStack, Colima, Rancher).
- **No JDK to install.** The build compiles with Java 25 and downloads that toolchain when the machine has none; any JDK 17 or later starts Gradle.
- **No Node to install.** The website build downloads the Node version named by `nodeVersion` into `website/.gradle/nodejs` and ignores any Node on the path. To run npm by hand, put that directory's `bin` first on the path.
- **Symlinks** in the checkout (macOS, Linux). Windows is not supported.
- **`jq`**, for the agent hooks in `.claude/hooks/`. Without it a hook reports an error and does nothing; the deny rules still hold.
- Run every command from the repository root. A service build is not run on its own.

## Layout

| Path | Holds |
| --- | --- |
| `settings.gradle`, `build.gradle` | The root composite build: one `includeBuild` line per build, and the `spotlessApply`, `fast` and `check` tasks that run the same task in each |
| `gradle.properties` | Every version: Java, Gradle, plugins, libraries, test container images. Also the Gradle performance settings (see Caches) |
| `config/` | The Spotless formatter profile and the Checkstyle rules, shared by every build, and the samples the fixed-port check tests itself on |
| `platform/architecture-rules/` | The crypto-swap ArchUnit rules, with a violating and a compliant sample per rule |
| `exchange-service/` | The first service: `exchange-service`, `exchange-service-api`, `exchange-service-client`. Its guest routes' OpenAPI document is committed at `exchange-service/openapi/guest-api.json`. Guests create an Exchange (idempotent on a random `Idempotency-Key` scoped to the web channel, bound to the Exchange ID before any other service is asked) and read it by Exchange ID (#12). Creation writes the Exchange and a Workflow start entry to the outbox in one transaction; the outbox relay starts the Exchange Workflow on Temporal, whose worker runs in the service (ADR-0024); a stopped context only pauses the worker's polling, since a Temporal `WorkerFactory` cannot start again once shut down and the test framework stops and restarts the contexts it caches. custody-service's deposit notifications are consumed from `custody.deposit-notifications.v1` through the binder, with bounded retries and a dead-letter topic, and signal the Exchange's Workflow, whose Activity records the deposit and moves the Exchange to Confirming until the confirmations each Asset needs (`DEPOSIT_CONFIRMATIONS_*`, as custody-service reads them) are reached (#18). Every Status change is sent through the outbox to `exchange-exchange-status-notifications`, keyed by the Exchange ID. venue-service, custody-service and compliance-service are WireMock stubs in its tests; Workflow tests run on Temporal's time-skipping test environment, and the integration and business tests on the Temporal dev server in a container (`temporalImage`) |
| `compliance-service/` | Screening, the Compliance policy and the compliance record: `compliance-service`, `compliance-service-api`, `compliance-service-client`. Deposit screening requests are consumed from Kafka through the binder, with a dead-letter topic, and answered through the outbox (#20, #73). Operators' review decisions and KYC document links are recorded on internal routes once per Exchange and `Idempotency-Key`, and returned with the compliance record (#37). Didit is a WireMock stub in its tests |
| `custody-service/` | The Wallet interface and its BitGo adapter, the Deposit Address pool, address validation, the BitGo webhook, whose receives into the Deposit Address wallets become deposit notifications on Kafka through the outbox and whose sends out of our wallets settle transfers, the registration of BitGo's transfer webhooks after start-up on the Deposit Address and holding wallets (switched off in the test profiles; its own business tests switch it on), transfer requests consumed from Kafka and sent once through BitGo, completed only when BitGo's webhook, or a redelivered request's look-up, reports the send confirmed on chain (a replaced send followed to its replacement) with a result through the outbox, a ShedLock job that logs at ERROR, once, each accepted send not confirmed within `application.transfer.confirmation-deadline`, counting a failed alert against its transfer up to `max-attempts` (switched off in the test profiles; its business test switches it on), Deposit Address releases consumed from Kafka, and the network fee estimate on an internal route: `custody-service`, `custody-service-api`, `custody-service-client`. BitGo is a WireMock stub in its tests |
| `venue-service/` | The Venue (Binance): quotes and funding addresses on internal routes; deposit watches consumed from Kafka, polled by a ShedLock job and reported through the outbox; and Venue Orders consumed from `venue-place-order-commands`, placed at most once as Binance MARKET orders under a committed claim (ADR-0022) and reported on `venue-venue-order-status-notifications` through the outbox; and withdrawals consumed from `venue-withdraw-commands`, sent under a committed claim kept after a send whose outcome is unknown and looked up in Binance's history before any resend (ADR-0022), then polled by a ShedLock job until Binance reports them completed or failed, or parked for an operator (ADR-0021), and reported on `venue-withdrawal-status-notifications` through the outbox, with a dead-letter topic per consumed topic: `venue-service`, `venue-service-api`, `venue-service-client`. Binance is a WireMock stub in its tests (its order endpoints `POST`/`GET /api/v3/order` and `GET /api/v3/myTrades`, and `POST /sapi/v1/capital/withdraw/apply` and `GET /sapi/v1/capital/withdraw/history` among them), scriptable for late credits, fills, partial fills, rejected orders, an order taken only on the second try, and withdrawals accepted, refused, answered late and in every history status |
| `ledger-service/` | The Ledger: Postings and balances, Posting requests consumed from Kafka and results published through the outbox: `ledger-service`, `ledger-service-api`, `ledger-service-client`. It calls no vendor, so its tests have no WireMock stub |
| `website/` | The Guest website: Next.js in TypeScript, an included build whose `spotlessApply`, `fast` and `check` run npm scripts. Its pages are the home page with the exchange form, the information pages, and an Exchange's read-only status page at `/exchanges/{exchangeId}`, which reads the Exchange from the browser and reads it again until its Status is final (#14), and shows the deposit once exchange-service has seen one: the amount received, the transaction hash linked to a block explorer for its network (`explorer-link.ts`), and in Confirming the confirmations reached and needed (#18). `eslint-rules/` holds the crypto-swap ESLint rules, with a violating sample under `eslint-rules/samples/`. `src/api/generated/` is the exchange-service client generated from `exchange-service/openapi/guest-api.json` by `npm run generate:api` (`openapi-ts.config.ts`), committed as the generator writes it; `src/api/guest-api.ts` is the only module that imports it (ESLint `no-restricted-imports`). The browser calls exchange-service at `NEXT_PUBLIC_EXCHANGE_API_URL`, read by `next build` and declared as an input of `nextBuild`; unset, it calls `/v1/guest/**` on the page's own origin. That assumes the deployment serves the website and those routes under one host, which no ADR decides (ADR-0017 only has the ingress forward them); an API on another origin would need CORS on exchange-service, which it does not have. The Support page's email address is `NEXT_PUBLIC_SUPPORT_EMAIL`, also read by `next build` and an input of `nextBuild`; unset, it is the reserved placeholder `support@crypto-swap.example`, so a deployment sets it. The home page's `ExchangeFlow` takes a Guest from the form through a review to a created Exchange (#13). In its click handler, the browser makes the action secret (32 random bytes, base64url) and a version 4 `Idempotency-Key`, and reuses both while the same request is retried. The private link is `/exchanges/{exchangeId}#secret=<secret>`: the secret travels in the fragment, which no request carries. The created Exchange and its secret are kept in localStorage under `crypto-swap.exchanges`. `qrcode-generator` draws the Deposit Address as a QR code, and `jsqr` reads a scanned Recipient Address from camera frames. `QrScanner` takes the camera as a `scan` prop, so the unit tests fake it |

**Versions.** No build file states a version and there is no version catalog. Each included build reads the root file through a committed symlink (`exchange-service/gradle.properties -> ../gradle.properties`). To change a version, edit the root `gradle.properties` only. `verifyVersionPins`, part of `make fast`, fails on an inline version, a `*.versions.toml` file, a `gradle.properties` that is a copy, or a wrapper that is not at `gradleVersion`. The website's Node version is there too, but its npm libraries are pinned exactly in `website/package.json` with a committed `package-lock.json`, because npm cannot read `gradle.properties`. A website unit test fails on any version range in `package.json`. Add a library with `npm install --save-exact` from `website/`, using the downloaded Node. Two pins are below the latest release on purpose: TypeScript 6.0, because `typescript-eslint` accepts nothing from 6.1 on, and ESLint 9, because the plugins in `eslint-config-next` do not accept ESLint 10.

**A new service.** Copy `exchange-service/`, rename the modules, group and packages, keep the `gradle.properties` symlink, and add one `includeBuild` line to the root `settings.gradle`. `make fast` fails until the service has a `CryptoSwapArchitectureTest` at its base package. Its container suites run at the same time as every other service's; its tests take random ports (ADR-0016), and `verifyNoFixedTestPorts` fails on a port copied from the standards.

## Commands

| Command | Runs | When |
| --- | --- | --- |
| `make fmt` | Spotless apply, Prettier | After every edit (hook) |
| `make fast` | Spotless check; compile with Error Prone and NullAway; Checkstyle; unit tests; `ArchitectureTest` and crypto-swap architecture rules; Stage-to-Status and state machine transition tests; website ESLint, `tsc --noEmit` and unit tests | Before an agent ends its turn (hook); target under a minute |
| `make check` | `fast`, plus integration and business tests (Testcontainers: MySQL, Kafka), JaCoCo 80% line and 70% branch, japicmp on every `-api` module, OpenAPI drift, Ledger property tests, idempotency tests, PIT mutation testing on `domain..` (70% to start) | Before a PR; it is the gate, as no CI run starts for a pull request. In CI on every push to `main` |

`./gradlew check` at the root runs every service through the composite build.

The table is the target. What runs today, after the build skeleton (#4):

| Command | Runs today | Arrives with a later ticket |
| --- | --- | --- |
| `make fmt` | Spotless apply on every backend build; Prettier on the website | |
| `make fast` | Version pins; no fixed test ports; Spotless check; compile with Error Prone and NullAway, warnings as errors; Checkstyle; unit tests; `ArchitectureTest`, `TestPackageArchitectureTest` and the crypto-swap rules; website Prettier check, ESLint (with the action-secret rule and no direct `fetch`), `tsc --noEmit` and Vitest (with the generated-client drift test); exchange-service's Stage-to-Status, state machine transition and Exchange ID tests (`ExchangeTest`) and its Workflow tests on Temporal's time-skipping test environment | |
| `make check` | `fast`; integration and business tests on MySQL 8.4 and Kafka containers, and for exchange-service the Temporal dev server (custody-service's webhook tests among them); JaCoCo 80% line and 70% branch; PIT on `domain..` at 70%; japicmp on the `-api` module; the website's production build (`next build`); exchange-service's OpenAPI drift and public route tests, and its guest creation tests (a replay never returns a secret; non-UUID keys refused; same key with a different payload refused); the Ledger property tests (jqwik, in ledger-service's unit tests, so `fast` runs them too) | Idempotency and Deposit Address tests |

Warm, `make fast` takes about 1 second with nothing changed and about 8 seconds after an edit (Apple M1 Pro, one empty service).

## Caches

The root `gradle.properties` switches on three things for the root build and every included build. No other file sets them.

| Setting | What is reused | Where it is kept |
| --- | --- | --- |
| `org.gradle.caching` | The outputs of a task whose inputs are unchanged, test results included. The task prints `FROM-CACHE` | `~/.gradle/caches/build-cache-1`, on this machine only |
| `org.gradle.configuration-cache` | The configured task graph, while no build file, `gradle.properties` or file read during configuration has changed. The build prints `Reusing configuration cache` | `.gradle/configuration-cache/` at the repository root |
| `org.gradle.parallel` | Nothing; independent tasks run at the same time: PIT, `integrationTest` and `businessTest`, across services, and within a service while the configuration cache is on (without it Gradle runs one task of a project at a time). No test binds a fixed port (ADR-0016) | |

A few tasks always execute, by design or because copying is cheaper than caching: `verifyVersionPins`, `verifySharedArchitectureRules` and `verifyNoFixedTestPorts` (they declare no inputs, so no cache can skip them), the `jar` tasks, `process*Resources` and `bootBuildInfo`.

**How they fill.** Locally, by running any `make` target. In CI, `check.yml` runs on every push to `main` and on nothing else. Each run restores the Gradle User Home (the Gradle distribution, dependencies and the build cache) that the run before it saved to the GitHub Actions cache, and saves its own. Tasks whose inputs the merge did not change come from the build cache. CI does not carry the configuration cache between runs: `setup-gradle` saves it only when given an encryption key, and the workflow holds no secrets. The cache uses `setup-gradle`'s default provider (Enhanced Caching), which its documentation calls a free preview for private repositories; the open-source `basic` provider keys its one entry on the build files alone, so it would not pick up new task results from `main`.

**What a cached result means.** `FROM-CACHE` on `integrationTest`, `businessTest` or `pitest` means the same classes, dependencies and container image names passed before, here or on `main`; no container starts. Any change to code, tests, a version or an image name runs the task again. Two things are not inputs, so they do not: a new image published under the same tag (`mysql:8.4`), and the Docker environment.

**Running without them.** To rule a cache out, run everything from scratch:

```
make check GRADLE_ARGS="--no-build-cache --no-configuration-cache --rerun-tasks"
```

**Clearing them.**

| Cache | Clear with |
| --- | --- |
| Configuration cache | `rm -rf .gradle/configuration-cache` |
| Local build cache | `rm -rf ~/.gradle/caches/build-cache-1` |
| CI cache | `gh cache list`, then `gh cache delete --all`; the next push to `main` fills it again |
| Website packages and Node | `rm -rf website/node_modules website/.gradle/nodejs`; the next build runs `npm ci` and downloads Node again. In CI a second cache entry, keyed on `website/package-lock.json` and `gradle.properties`, keeps `~/.npm` (the Node archive is in the Gradle cache); the same `gh cache delete` clears it |

**Keeping the configuration cache useful.** Build logic that reads a file while the build is configured makes that file an input of the configuration cache. That is why the empty-domain check (below) is a `ValueSource`: it is asked on every build, and only a changed answer discards the cache. Spotless's default line-ending policy reads `.gitattributes`, the git configuration and every source file, which discarded the cache on every edit; both builds set `lineEndings` to `UNIX` instead. The forced `UNIX` also means a file checked out with CRLF line endings fails the format check. A task action must not use `project` or the script's `logger`: capture the value while configuring, and log through the task (see the `japicmp` task).

**One exception.** Generating a POM (`publish`) runs without the configuration cache: the `io.spring.dependency-management` plugin writes the managed versions into the POM through a hook that holds the project. `publish-lib.gradle` marks the task as not compatible, so Gradle reports the problems and the build still passes.

## What the checks expect of code

- **Format.** Two-space indent and continuation, 120 columns. Imports: static first, then one block of `com.cryptoswap`, third-party, `java`, `jakarta`, `org`. `make fmt` does it; `// @formatter:off` and `// @formatter:on` fence a block. `ArchitectureTest.java` is carried verbatim from the Architecture Standard and is neither formatted nor style-checked: never edit it.
- **Nulls.** Code under `com.cryptoswap` is non-null unless marked with JSpecify's `@Nullable`. NullAway checks production code and test fixtures; it is off in tests.
- **Warnings are errors.** Every Error Prone and javac warning fails compilation, in tests too. Fix the code; suppress one finding with `@SuppressWarnings("CheckName")` and a comment that says why.
- **To-dos** name their GitHub issue: `// TODO(#123): ...`. Checkstyle rejects any other `TODO`.
- **No Javadoc.** No `/** ... */` on a class, method, field or `package-info.java`. Class and method names say what the code does; rename instead of documenting. Checkstyle rejects a line that starts with `/**`.
- **No commented-out code.** A line comment that ends in `;`, `{` or `}` is treated as code. If it flags prose, reword the comment.
- **No field injection, also in test fixtures.** The architecture rules see the test fixtures. A test takes its beans through an `@Autowired` constructor (see `FullContextIntegrationTest`).
- **No AWS, LocalStack or OAuth2 library** on any classpath of any module (ADR-0015). No build check enforces this. The standards' build files still list these; do not copy them back.
- **Failed tests print their message** in the build output, so read the output before opening a report.

## Gates on a service with no domain code

A new service starts with no domain class (exchange-service gained its first with #8). Two gates cannot check an empty domain, so the build lets them pass while `src/main/java/.../domain` holds no Java source other than `package-info.java`, and applies them by itself from the first class on. Nothing is edited to switch them on.

- The standard's two domain rules in `ArchitectureTest` fail when they select no class. The `architectureTest` task sets ArchUnit's `archRule.failOnEmptyShould` to `false` only while the domain is empty.
- PIT's `failWhenNoMutations` is `false` only while the domain is empty.
- japicmp is skipped, with a line in the output, while `exchangeServiceApiBaselineVersion` in `gradle.properties` is empty. #5 publishes the first version and sets it.

The first ticket that adds domain code confirms in its own `make check` that the domain rules, the coverage gate and the mutation gate ran against it, and that the amount rule fires on the real `CryptoAmount`.

## Where the service build differs from the standard

The build files come from the Project Structure standard. They differ in these ways:

- **Removed for v1** (ADR-0014, ADR-0015): the Spring Cloud AWS BOM and its SQS, SNS and Secrets Manager starters, `spring-cloud-aws-testcontainers`, LocalStack and `localstackImage`, the OAuth2 resource-server and client starters, `spring-boot-starter-security-test`, and their configuration keys.
- **Deferred until a ticket uses them**: the Spring Cloud BOM, Spring Cloud Stream and its test binder, Namastack outbox, OpenFeign, ShedLock, Sentry, `nv-i18n`, `uuid-creator`, the called-service lines, PDF and CSV. Add each back from the standard, with its version in `gradle.properties`. venue-service has the Spring Cloud BOM (`springCloudVersion`) and OpenFeign, for Binance and its own `-client` (#7); its Binance client runs on `feign-java11`, so an order POST is never resent by the HTTP client (#25).
- **Added back by compliance-service** (#11): the Spring Cloud BOM and OpenFeign (as venue-service), and `uuid-creator`. #20 adds Namastack Outbox (`namastackVersion`), and #73 Spring Cloud Stream with its Kafka binder in place of Spring Boot's Kafka starter; the outbox's three tables are created by Flyway with the service's prefix.
- **Added back by exchange-service** (#8): the Spring Cloud BOM, Spring Security, and `venue-service-client` as the first called-service line (no version: the composite build substitutes the included build). `exchange-service-client` builds its Feign client on `feign-java11`, as compliance-service-client does. springdoc (`springdocVersion`) is on the integration-test classpath only, for the OpenAPI drift check. #12 adds `custody-service-client` and `compliance-service-client` as called-service lines, Namastack Outbox (`namastackVersion`, its tables created by Flyway with the `exchange_` prefix), `uuid-creator`, and the Temporal Java SDK (`temporalVersion`), wired by hand because Temporal's Spring Boot starter is built on Spring Boot 2.7; `temporal-testing` is in the test fixtures. #18 adds Spring Cloud Stream with its Kafka binder in place of Spring Boot's Kafka starter: the outbox handler starts Workflows on Temporal and sends every other entry through `StreamBridge`, and the test `TestcontainersConfiguration` registers the Kafka container's address for the binder; `KafkaTestProducer` and `KafkaTestTopic` in the test fixtures play the other services on the broker.
- **Added back by ledger-service** (#19): Spring Cloud Stream with its Kafka binder, Namastack Outbox (`namastackVersion`, with its BOM), the Spring Cloud BOM, OpenFeign for its `-client`, and `uuid-creator`. It also adds jqwik (`jqwikVersion`) for the Ledger property tests. jqwik asks for JUnit Platform 1.x, so the build excludes `org.junit.platform` from it; otherwise Gradle aligns the launcher to 1.x beside Spring Boot's Platform 6 and no test engine starts. jqwik keeps its database of failed seeds in `build/` (`src/test/resources/junit-platform.properties`).
- **Added back by venue-service** (#23): Spring Cloud Stream with its Kafka binder, Namastack outbox (`namastackVersion`), ShedLock (`shedlockVersion`) and `uuid-creator`. The Spring Cloud Stream test binder is not used: consumers are tested against the Kafka container. The binder reads its brokers from `spring.cloud.stream.kafka.binder.brokers`, not from the connection details `@ServiceConnection` provides, so `TestcontainersConfiguration` registers them.
- **Added back by custody-service** (#17): Namastack Outbox (`namastackVersion`, `namastack-outbox-starter-jdbc`) and Spring Cloud Stream with the Kafka binder, as the Architecture standard's outbox section writes them. The binder reads its brokers from `spring.cloud.stream.kafka.binder.brokers`, not from the connection Spring Boot configures, so `application.yml` points it at `spring.kafka.bootstrap-servers` and the test `TestcontainersConfiguration` registers the Kafka container's address for it. #22 adds its first consumers (transfer requests, Deposit Address releases), each with bounded retries, a dead-letter topic and a dead-letter binding that counts `messaging.dlq.messages`; the outbox key travels as UTF-8 bytes, with no binder-wide key serializer. #77 adds ShedLock (`shedlockVersion`) for its scheduled jobs, as venue-service has it. Its BitGo client runs on `feign-java11`, as venue-service's Binance client does, so a send is never resent by the HTTP client (#91).
- **Messaging is Spring Cloud Stream's Kafka binder in every service** (ADR-0014). Consumers and the outbox handler go through the binder, not `@KafkaListener` or `KafkaTemplate`; the binder makes bounded attempts and then sends the record to a dead-letter topic, and the dead-letter alert is the counter `messaging.dlq.messages` with tag `queue`.
- **ledger-service's messaging is Spring Cloud Stream's Kafka binder** (#19), as the standard says; its `max-attempts: 3` and `enable-dlq` give ADR-0014's bounded retries and dead-letter topic (`<topic>-dlq`), and its producer is `sync: true` so a failed send throws in the outbox handler. Its messaging tests use the real Kafka binder, not Spring Cloud Stream's test binder, which has no retries and no dead-letter topic. The binder reads `spring.kafka.bootstrap-servers` and ignores the connection details `@ServiceConnection` supplies, so `TestcontainersConfiguration` gives it the Kafka container's address through a `DynamicPropertyRegistrar`. The test binder stays off the classpath, where it would replace the Kafka binder.
- **compliance-service-client** builds its Feign client on the JDK HTTP client (`feign-java11`), not Feign's default `HttpURLConnection` client, which loses the body of a 401 answer and so the `ApiError` of a refused call. It sends no OAuth2 token (ADR-0015, ADR-0017).
- **Added**: Spring Boot's Kafka starter, JSpecify, Spotless, Error Prone with NullAway, Checkstyle, PIT, japicmp, the `architecture-rules` fixture, the `architectureTest` task, and the foojay toolchain resolver.
- **Changed, because the standard's line does not work here**:
  - The MapStruct compiler options go only to source sets that run the MapStruct processor. javac warns about options no processor reads, and warnings are errors.
  - `bootBuildInfo` leaves out the build time. With it the jar changes on every build and every test task reruns.
  - `publish-lib.gradle` sets repository credentials only when `MAVEN_REPOSITORY_URL` is set. Gradle rejects empty credentials on the local `build/repo` fallback.
  - `FullContextIntegrationTest` takes the `ObjectMapper` through its constructor, because `ArchitectureTest` forbids field injection and sees the test fixtures.
  - `BusinessTest` starts the service on a random port (`RANDOM_PORT`), not on 8080, and a subclass passes the port to its constructor from `@LocalServerPort`. WireMock, when a test needs it, is one server per test JVM on a dynamic port, whose URL reaches the application through `@DynamicPropertySource` (ADR-0016). `businessTest` does not wait for `integrationTest`.

## Checks beyond the standards

| Check | Proves | Where |
| --- | --- | --- |
| Stage-to-Status mapping | Every Stage maps to exactly one Status | `fast` |
| State machine transitions | Where a lifecycle uses a state machine, only listed transitions are allowed (ADR-0011) | `fast` |
| Injected `Clock` | No system clock in domain or jobs, so time-dependent code is testable (ADR-0011) | `fast`, ArchUnit, `platform/architecture-rules` |
| Amount placement | A class never uses `CryptoAmount` or `Asset` beside `Money` or `CurrencyCode`; no `double` or `float` in domain, contracts or persistence models (ADR-0013). That every coin amount is a `CryptoAmount` stays a review matter | `fast`, ArchUnit, `platform/architecture-rules` |
| Public routes | Only `/v1/guest/**` and `/webhooks/{vendor}/**` are public (ADR-0012). exchange-service pins the routes its controllers map and refuses every other path with 401 | `check`, `RouteAdmissionIntegrationTest` (venue-service: `InternalRoutesIntegrationTest`) |
| OpenAPI drift | The committed `exchange-service/openapi/guest-api.json` is what the guest routes generate. On a change, the test fails and names the generated file in `exchange-service/exchange-service/build/openapi/` to copy over it. springdoc is on the integration-test classpath only, so production serves no docs route | `check`, `OpenApiDriftIntegrationTest` |
| Guest creation | A replay never returns a secret; non-UUID keys refused; same key with a different payload refused (ADR-0012) | `check` |
| Exchange ID | Public ID is random, never time-based (ADR-0012) | `fast` |
| Webhook | Bad signature refused, replay processed once, body never trusted over the vendor's API (ADR-0012) | `check`, WireMock |
| Deposit Address assignment | Same Exchange ID returns the same address (ADR-0010) | `check` |
| Idempotency | Every Activity, consumer, irreversible POST and webhook changes state once when processed twice (ADR-0011) | `check` |
| Ledger properties | Random Postings always balance per Asset (jqwik) | `check` |
| Mutation score | Tests assert behaviour, not just coverage (PIT) | `check` |
| No fixed test ports | No test source, fixture or test resource fixes the port of the service or of WireMock, or sets any port (`DEFINED_PORT`; WireMock on a port number or its default 8080; a local HTTP URL with a port number; a non-zero port setting such as `redis.port: 6379`), so the container suites of every service can run at the same time (ADR-0016). `src/main` is not scanned, nor are the build output directories (`build/`, `<build>/build/`, `<build>/<module>/build/`), where Spotless rewrites copies of the sources while the scan may run; a test package named `build` is scanned. It matches numbers written on one line, so it catches a port copied from the standards; a port passed through a name passes. A line naming a local port nothing binds (a CORS origin) ends with `// fixed-port-ok: <reason>`. On every run it first checks itself against `config/fixed-test-ports/`: each `<rule> \| <line>` of `violating.txt` must be reported by that rule, and no line of `allowed.txt`; add a sample when you change a rule | `fast`, `verifyNoFixedTestPorts` in the root `build.gradle` |
| Action secret on the website | Only a module that starts with `'use client'` names the action secret or imports a module named after it (ADR-0012). Names looked up by string (`process.env["ACTION_SECRET"]`, a cookie) count. The rule applies to every website file except its own code in `website/eslint-rules/`, `website/eslint.config.mjs`, unit tests (`*.test.ts(x)`), which never run on the server, and the generated exchange-service client in `website/src/api/generated/`, which ESLint ignores so that it stays as the generator writes it. Two things stay a review matter: Next also renders client modules on the server, so a client module makes and reads the secret only in event handlers and effects; and the browser sends the secret straight to exchange-service's API, never to a server action (`'use server'`) or route handler. | `fast`, ESLint rule `crypto-swap/action-secret-in-client-only`, sample in `website/eslint-rules/samples/` |
| Generated exchange-service client | The website calls exchange-service only through the client generated from its committed OpenAPI document (ADR-0010): `website/src/api/generated/` is what the document generates, byte for byte; only `src/api/guest-api.ts` imports it; and no other website module calls `fetch` (`window.`, `globalThis.` and `self.fetch` included). On a change to the document, the test fails and says to run `npm run generate:api` from `website/` | `fast`, `generated-client-drift.test.ts`; ESLint `no-restricted-globals`, `no-restricted-properties` and `no-restricted-imports`, proved by `direct-fetch-lint.test.ts` |

Prove a new rule works by a deliberate violation that is seen to fail. A crypto-swap rule keeps its violation as a sample class in `platform/architecture-rules`, where a test asserts the rule rejects it.

## Work loop

`/issue-to-pr` (`.claude/skills/issue-to-pr/`) takes one `ready-for-agent` issue from pick to merged pull request: OpenSpec propose and apply on Opus 5.5, one review round by fresh agents on Fable 5.1 (`claude-fable-5-1`), fixes, learnings recorded in `docs/agents/learnings.md`, pull request, merge once `make check` passes on the committed branch, then a watch on the run on `main`. `/loop /issue-to-pr` repeats it until no issue is eligible. It hands an issue to a human, relabelled `ready-for-human`, when an ADR does not settle a decision, when review or the run on `main` cannot be made to pass, and before merging ledger-service, custody-service or payout code.

## Guardrails

- `.claude/settings.json` denies reading `.env*` and secret files, and pushing to `main` or force-pushing; a hook also refuses a bare `git push` while `main` is checked out where the push runs (the `-C` path, a leading `cd`, or the working directory), so a worktree on a feature branch can push while the main checkout is on `main`. These are rules of the agent harness, not of the operating system: keep real secrets out of the working tree. Its hooks run `make fmt` after an edit to a Java file or a website source file and `make fast` before a turn ends; a failing `make fast` hands its output back once, then lets the turn end so a broken environment cannot trap an agent.
- Agents never hold vendor credentials; tests use in-memory fakes and WireMock. Vendor sandboxes run only in CI with stored secrets, never for pull requests from forks.
- CI is GitHub Actions running `make check` on every push to `main` (`.github/workflows/check.yml`), with read-only permissions and no secrets. No run starts for a pull request, so nothing in GitHub stops a failing branch from merging: run `make check` before opening one, and fix a red run on `main` first. Each run fills the cache the next one restores (see Caches). Publishing to GitHub Packages, branch protection (which cannot require a check that pull requests do not run), and CODEOWNERS approval for ledger-service, custody-service and payout code arrive with #5.
