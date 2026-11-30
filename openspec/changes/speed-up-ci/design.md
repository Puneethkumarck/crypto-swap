# Design

## Context

See proposal.md for the motivation and issue #50 for the measurements. The constraints that shape the approach:

- The repository is a composite build: the root build includes `platform/architecture-rules` and `exchange-service`, and each included build reads the root `gradle.properties` through a committed symlink. `org.gradle.*` settings are read from the root of the build that is invoked, and every command runs from the repository root, so one file governs the whole build tree.
- `check.yml` is deliberately free of secrets and has read-only permissions, so it is safe for pull requests from forks.
- Some build logic reads the file system while Gradle configures the build: `domainHasCode` in `exchange-service/exchange-service/build.gradle` (it relaxes two gates while the domain is empty) and the service detection in the root `verifySharedArchitectureRules`. The `japicmp` task reads `project` and `logger` while it executes.
- The engineering standards and the ADRs say nothing about Gradle performance settings or CI caching, so no ADR is touched.

## Goals / Non-Goals

**Goals:**

- A warm pull request run with no source change finishes `make check` in under 90 seconds.
- No cache, local or in CI, can make a failing check pass.

**Non-Goals:**

- Sharing containers between the two container suites (excluded by the issue).
- A remote build cache service, or any secret in the workflow.
- Making a cold run, or a run whose sources changed, hit a time target.

## Decisions

### `main` writes the CI cache; pull requests only read it

`check.yml` gains `push: branches: [main]`. `setup-gradle` keeps its default: it saves the Gradle User Home (wrapper distribution, dependencies, the downloaded toolchain when there is one, and the local build cache) on the default branch and restores it read-only elsewhere. This is what the issue asks for.

*Alternative: let pull requests write too.* A pull request's second run would be warm even when `main` is stale, but every pull request would add a cache entry of several hundred megabytes to a 10 GB quota and push out the `main` entry that everyone depends on. Rejected.

The concurrency group is the pull request number, or the commit for a push, and only pull request runs cancel an earlier run in progress. A cancelled `main` run would never save its cache, and a shared group for `main` would let a third push drop the run still waiting.

### The Gradle build cache carries task results, including container tests

`org.gradle.caching=true`. The local build cache lives in the Gradle User Home, so the CI cache carries it from `main` to pull requests with no extra service. Test tasks are cacheable: when no input of `integrationTest`, `businessTest` or `pitest` differs from the run on `main`, their results are taken from the cache and no container starts. That is what brings a no-change run under the target, and it is why caching container images is left out: a warm run pulls none, and a run that does pull them is not the one the criterion measures.

A test task's inputs are its classpath, its system properties (the container image names are among them) and its JVM, so any change to production code, test code, a dependency version or an image name reruns the suite. What is not an input is the content behind a mutable image tag such as `mysql:8.4`; a new patch release of the image does not rerun a cached suite until something else changes. Accepted: the suite reruns on every real change, and harness.md says how to run without the cache.

*Alternative: mark the container suites as never cacheable.* Honest about the outside world, but it puts a floor of about a minute under every run and misses the target. Rejected.

### Parallel execution and the configuration cache are on

`org.gradle.parallel=true` and `org.gradle.configuration-cache=true`. With the configuration cache, tasks of one project also run in parallel. The two container suites of a service must not: both bind the ports the standards fix (8080 for the service under test, 4444 for WireMock), so `businessTest` has `mustRunAfter(integrationTest)`. PIT binds nothing and overlaps them. A cold run therefore gains little from parallelism today; the gain is across modules and builds, and it grows with each service.

The container suites of two different services would still overlap and bind the same ports. Gradle has no ordering or shared lock across included builds, and giving each service its own port departs from the Project Structure standard, which an ADR must record. There is one service today, so this is left to #51, which must be settled before the second service.

The configuration cache is on for every build that formats, checks or tests. One task cannot use it, POM generation (see "Publishing runs without the configuration cache"); harness.md and the pull request record the plugin and why, as the acceptance criterion asks.

In CI the configuration cache itself is not carried between runs: `setup-gradle` saves it only when given an encryption key, which would be a secret. CI still gains the parallelism within a project. Locally, the second and later runs skip configuration.

### Configuration-time file reads must not go stale

Gradle records the files, directory listings, system properties and environment variables that build logic reads during configuration, and discards the cached configuration when one changes. That is safe but too eager for the empty-domain check: read directly, every domain file becomes an input and each domain edit discards the cache. The check is a `ValueSource`, which Gradle asks on every build and which discards the cache only when its answer changes. This is verified, not assumed: with a warm configuration cache, adding the first domain class must switch on the two relaxed gates, and removing a service's `CryptoSwapArchitectureTest` must fail `verifySharedArchitectureRules`. Where Gradle does not detect the change, the read moves to execution time (a provider, or a task input) so it is evaluated on every run.

Task actions that reach for `project` at execution time (`japicmp`) capture the values they need during configuration instead.

### Spotless takes its line endings from the build, not from git

Found while applying: Spotless's default line-ending policy reads `.gitattributes`, the git configuration and every source file while the build is configured. Each became an input of the configuration cache, so any source edit or commit discarded it. Both builds set `lineEndings` to `UNIX`. The repository has no `.gitattributes` and no CRLF file, so no file is reformatted; a CRLF checkout would now fail the format check, which harness.md states.

### Publishing runs without the configuration cache

Found while applying: `io.spring.dependency-management` customises the generated POM through a hook that holds the project, which cannot be stored. `publish-lib.gradle` marks `GenerateMavenPom` as not compatible, so a build that publishes runs without the configuration cache and every other build keeps it. Switching the plugin's POM customisation off would publish POMs without versions, so it was rejected. The `japicmp` task resolves its baseline through the configuration's files instead of the `Configuration`, so it can be stored once #5 names a baseline.

### `make` passes extra Gradle arguments

`GRADLE_ARGS` on the three targets, so the documented way to run without the caches still goes through the `Makefile`, which is what gives Testcontainers its Docker endpoint. Running `./gradlew` directly loses that on OrbStack, Colima and Rancher.

### The warm-cache violation check is run by hand for this change

Each deliberate violation in harness.md is applied to a tree whose caches are warm from a passing `make check`, the command is run, and the non-zero exit and its message are recorded; the table goes in the pull request. The procedure is a script kept outside the repository for this change.

*Alternative: commit the script as a `make` target.* It would rerun on demand, but it rewrites and restores tracked files and takes many minutes, and each rule already has a permanent proof (a sample class or a test). Left for a follow-up if a cache-related miss ever happens.

## Risks / Trade-offs

- [A stale cached result hides a failure] → Inputs are tracked by Gradle; the violation matrix is run warm; harness.md gives `--no-build-cache --rerun-tasks` and the commands to delete each cache.
- [The first pull request after this merges has no `main` cache until the `main` run finishes] → Expected; the run takes its cold time once.
- [This pull request cannot show a restore from `main`, since no `main` cache exists before it merges] → The restore and the timing are shown on this pull request through a temporary commit that lets the pull request write its own cache, reverted before merge; the pull request says so. After the merge, the `main` run's saved entry is confirmed and noted on the issue.
- [`setup-gradle`'s default caching provider is proprietary and a free preview for private repositories, and this repository is private] → Kept, since the workflow already used it and the open-source `basic` provider keys on build files only, so it would not carry new task results. Raised in the pull request for the owner to decide.
- [A compile input that Gradle does not know, such as `lombok.config`, lets a cached compile hide a change] → `lombok.config` is declared as an input; a new file of that kind must be declared when it is added.
- [The Actions cache quota fills] → Only `main` writes; GitHub evicts entries unused for seven days.

## Migration Plan

Merge. The push to `main` fills the cache; pull requests opened or updated after that run restore it. To roll back, revert the commit: the build needs none of the caches to pass.
