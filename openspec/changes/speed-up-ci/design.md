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

The concurrency group is the pull request number, or the ref for a push, and only pull request runs cancel an earlier run in progress. A cancelled `main` run would never save its cache.

### The Gradle build cache carries task results, including container tests

`org.gradle.caching=true`. The local build cache lives in the Gradle User Home, so the CI cache carries it from `main` to pull requests with no extra service. Test tasks are cacheable: when no input of `integrationTest`, `businessTest` or `pitest` differs from the run on `main`, their results are taken from the cache and no container starts. That is what brings a no-change run under the target, and it is why caching container images is left out: a warm run pulls none, and a run that does pull them is not the one the criterion measures.

A test task's inputs are its classpath, its system properties (the container image names are among them) and its JVM, so any change to production code, test code, a dependency version or an image name reruns the suite. What is not an input is the content behind a mutable image tag such as `mysql:8.4`; a new patch release of the image does not rerun a cached suite until something else changes. Accepted: the suite reruns on every real change, and harness.md says how to run without the cache.

*Alternative: mark the container suites as never cacheable.* Honest about the outside world, but it puts a floor of about a minute under every run and misses the target. Rejected.

### Parallel execution and the configuration cache are on

`org.gradle.parallel=true` and `org.gradle.configuration-cache=true`. With the configuration cache, tasks of one project also run in parallel, so the two container suites and PIT can overlap on a cold run. Each suite starts its own containers on random ports, so they do not share state; a few cold runs in a row confirm it holds on this machine and in CI.

The configuration cache is kept only if every plugin in the build accepts it. If one does not, the setting is left out, and the issue and harness.md record which plugin and why (the acceptance criterion allows this).

In CI the configuration cache itself is not carried between runs: `setup-gradle` saves it only when given an encryption key, which would be a secret. CI still gains the parallelism within a project. Locally, the second and later runs skip configuration.

### Configuration-time file reads must not go stale

Gradle records the files, directory listings, system properties and environment variables that build logic reads during configuration, and discards the cached configuration when one changes. This is verified, not assumed: with a warm configuration cache, adding the first domain class must switch on the two relaxed gates, and removing a service's `CryptoSwapArchitectureTest` must fail `verifySharedArchitectureRules`. Where Gradle does not detect the change, the read moves to execution time (a provider, or a task input) so it is evaluated on every run.

Task actions that reach for `project` at execution time (`japicmp`) capture the values they need during configuration instead.

### The warm-cache violation check is run by hand for this change

Each deliberate violation in harness.md is applied to a tree whose caches are warm from a passing `make check`, the command is run, and the non-zero exit and its message are recorded; the table goes in the pull request. The procedure is a script kept outside the repository for this change.

*Alternative: commit the script as a `make` target.* It would rerun on demand, but it rewrites and restores tracked files and takes many minutes, and each rule already has a permanent proof (a sample class or a test). Left for a follow-up if a cache-related miss ever happens.

## Risks / Trade-offs

- [A stale cached result hides a failure] → Inputs are tracked by Gradle; the violation matrix is run warm; harness.md gives `--no-build-cache --rerun-tasks` and the commands to delete each cache.
- [The first pull request after this merges has no `main` cache until the `main` run finishes] → Expected; the run takes its cold time once.
- [This pull request cannot show a restore from `main`, since no `main` cache exists before it merges] → The restore and the timing are shown on this pull request through a temporary commit that lets the pull request write its own cache, reverted before merge; the pull request says so. After the merge, the `main` run's saved entry is confirmed and noted on the issue.
- [Container suites and PIT overlapping on a small runner slow each other or time out] → Measured on cold runs in CI; if it is unstable, the suites are ordered again with a `mustRunAfter`.
- [The Actions cache quota fills] → Only `main` writes; GitHub evicts entries unused for seven days.

## Migration Plan

Merge. The push to `main` fills the cache; pull requests opened or updated after that run restore it. To roll back, revert the commit: the build needs none of the caches to pass.
