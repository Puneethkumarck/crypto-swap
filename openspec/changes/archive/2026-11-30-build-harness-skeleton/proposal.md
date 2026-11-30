# Proposal

Source: GitHub issue #4, "Build and harness skeleton with exchange-service" (parent #3).

## Why

The repo holds only the glossary, ADR-0001 to ADR-0014 and the harness description; there is no code, build or CI. Every other v1 ticket (#6 onward) needs a build it can add to and checks that tell an agent within a minute whether it broke a rule, so the skeleton has to land first. ADR-0010 also requires that every rule an agent must follow is a build check, because the engineering standards live outside the repo.

## What Changes

- Add a root composite Gradle build that includes `exchange-service`, a Gradle build of three modules (`exchange-service`, `exchange-service-api`, `exchange-service-client`) under group and base package `com.cryptoswap.exchange`.
- Pin Java 25, Spring Boot 4, the MySQL 8.4 and Kafka test images and every library and plugin version as properties in the root `gradle.properties`. No version catalog, no inline versions.
- Add `make fmt`, `make fast` and `make check`, running what `docs/agents/harness.md` lists for a backend service: formatting, compile-time bug and null checks, style checks, unit tests, architecture tests, integration and business tests on MySQL and Kafka containers, coverage gates, mutation testing on the domain and binary-compatibility checking of the `-api` module.
- Carry the standard's `ArchitectureTest` verbatim in exchange-service.
- Add the crypto-swap architecture rules (injected `Clock`, amount placement, no `double` or `float`) as a shared test fixture that every service applies, each proved by a deliberate violation.
- Keep exchange-service empty: an application class and the `application`, `domain` and `infrastructure` packages, no domain code. The gates that need domain code to check (two layering rules and mutation testing) pass while the domain is empty and apply by themselves as soon as it has a class.
- Add a GitHub Actions workflow that runs `make check` on every pull request.
- Add `.claude/settings.json` with deny rules (secret files, pushing to `main`, force-pushing) and hooks (`make fmt` after edits, `make fast` before a turn ends).

Not in this change:

- The other four services and the website; each is scaffolded by the first ticket that needs it.
- Branch protection, CODEOWNERS and package publishing (#5).
- OAuth2, Secrets Manager and every AWS service. v1 uses none of them, so the build carries no OAuth2 or Spring Cloud AWS dependency at all, and no ticket adds one back.
- The standard's other dependencies that an empty service does not use (outbox, ShedLock, Sentry, OpenFeign). Each arrives with the first ticket that uses it.
- `Asset`, `CryptoAmount` and every other domain type; the first feature ticket that needs one adds it.
- Harness checks that have nothing to check yet: Stage-to-Status and state machine tests, public routes, guest creation, webhook, idempotency, Ledger properties, OpenAPI drift and the website checks.

## Capabilities

### New Capabilities

- `build-harness`: the `make fmt`, `make fast` and `make check` commands, the gates each one enforces, version pinning, and the pull-request check in CI.
- `architecture-rules`: the layering rules every service's build enforces, and the crypto-swap rules for time and amounts, shared across services.
- `agent-guardrails`: what a coding agent is denied in this repo and which commands run automatically around its edits and turns.

### Modified Capabilities

None. `openspec/specs/` is empty.

## Impact

- **New code**: root Gradle files, wrapper and `Makefile`; `exchange-service/` (three modules); `platform/architecture-rules/` (shared test fixture); `config/` (formatter and style configuration); `.github/workflows/`; `.claude/settings.json`; `.gitignore`.
- **Docs**: `docs/agents/harness.md` gains prerequisites and the notes this change makes true (which checks exist now, how versions are shared).
- **Dependencies**: Gradle, Spring Boot 4, Spring Kafka, JPA, Flyway, MySQL driver, Lombok, MapStruct, JSpecify, ArchUnit, Testcontainers, WireMock, Awaitility, and the Spotless, Error Prone, NullAway, Checkstyle, JaCoCo, PIT and japicmp tooling.
- **Local requirements**: Docker for `make check`; JDK 25 is provisioned by the build. Symlinks must be supported by the checkout (macOS and Linux).
- **Later tickets**: #5 gives japicmp its first published baseline; every later backend ticket adds its checks to these commands.
