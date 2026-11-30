# Coding harness

How an agent gets fast, mechanical feedback in this repo. The rule behind it: when a mistake repeats, add a check, not more prose. Decisions behind the stack are in ADR-0010 to ADR-0013.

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

## Commands

| Command | Runs | When |
| --- | --- | --- |
| `make fmt` | Spotless apply, Prettier | After every edit (hook) |
| `make fast` | Spotless check; compile with Error Prone and NullAway; Checkstyle; unit tests; `ArchitectureTest` and crypto-swap architecture rules; Stage-to-Status and state machine transition tests; website ESLint, `tsc --noEmit` and unit tests | Before an agent ends its turn (hook); target under a minute |
| `make check` | `fast`, plus integration and business tests (Testcontainers: MySQL, Kafka, LocalStack), JaCoCo 80% line and 70% branch, japicmp on every `-api` module, OpenAPI drift, Ledger property tests, idempotency tests, PIT mutation testing on `domain..` (70% to start) | Before a PR, and in CI on every PR |

`./gradlew check` at the root runs every service through the composite build.

## Checks beyond the standards

| Check | Proves | Where |
| --- | --- | --- |
| Stage-to-Status mapping | Every Stage maps to exactly one Status | `fast` |
| State machine transitions | Only listed transitions are allowed (ADR-0011) | `fast` |
| Injected `Clock` | No system clock in domain or jobs, so timers are testable (ADR-0011) | `fast`, ArchUnit |
| Amount placement | `CryptoAmount` for coin amounts, `CurrencyCode` never in crypto domain code, no `double` or `float` (ADR-0013) | `fast`, ArchUnit |
| Public routes | Only `/v1/guest/**` and `/webhooks/{vendor}/**` are public (ADR-0012) | `check` |
| Guest creation | A replay never returns a secret; non-UUID keys refused; same key with a different payload refused (ADR-0012) | `check` |
| Exchange ID | Public ID is random, never time-based (ADR-0012) | `fast` |
| Webhook | Bad signature refused, replay processed once, body never trusted over the vendor's API (ADR-0012) | `check`, WireMock |
| Deposit Address assignment | Same Exchange ID returns the same address (ADR-0010) | `check` |
| Idempotency | Every consumer, irreversible POST and webhook changes state once when processed twice (ADR-0011) | `check` |
| Ledger properties | Random Postings always balance per Asset (jqwik) | `check` |
| Mutation score | Tests assert behaviour, not just coverage (PIT) | `check` |
| Action secret on the website | Only client code touches it (ADR-0012) | ESLint rule |

Prove a new rule works by committing a deliberate violation once and watching it fail.

## Guardrails

- `.claude/settings.json` denies reading `.env*` and secret files, and pushing to `main` or force-pushing.
- Agents never hold vendor credentials; tests use in-memory fakes and WireMock. Vendor sandboxes run only in CI with stored secrets, never for pull requests from forks.
- CI is GitHub Actions running `make check`; artifacts publish to GitHub Packages. Branch protection requires a green `make check` and CODEOWNERS approval for ledger-service, custody-service and payout code.

## Work loop

1. Take an issue labelled `ready-for-agent` (see `triage-labels.md`).
2. Write the failing test first, then the code, until `make fast` passes.
3. Run `make check`, open a PR, and review it against the standards and the issue.
4. A human approves anything that moves funds.
5. If review finds a mistake that has happened before, add a check here rather than a sentence.
