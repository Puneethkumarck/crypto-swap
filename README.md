# crypto-swap

[![check](https://github.com/Puneethkumarck/crypto-swap/actions/workflows/check.yml/badge.svg)](https://github.com/Puneethkumarck/crypto-swap/actions/workflows/check.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 25](https://img.shields.io/badge/Java-25-orange)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6db33f)
![Next.js 16](https://img.shields.io/badge/Next.js-16-black)

**A no-sign-up crypto exchange.** A Guest sends one coin and receives another in their own wallet, with no account. crypto-swap runs the execution itself: it holds the deposit through a custody vendor, trades on an external Venue such as Binance, records every movement in a double-entry Ledger and pays out to the Guest's address.

> Status: in active development (v1). Not deployed and not audited, so don't send it real funds.

## How an Exchange works

1. **Estimate.** The Guest picks a pair, such as BTC → USDT on Tron, and sees an Estimate. v1 uses floating rates only, and the Margin is built into the rate, so no fee is shown separately.
2. **Create.** The Guest gives a Recipient Address and, optionally, a Refund Address and an email. They get a Deposit Address and a private link that carries an action secret in its `#secret=` fragment.
3. **Deposit.** The custody vendor reports the deposit, which is confirmed, posted to the Ledger and screened by compliance.
4. **Re-check.** Before the sweep, a fresh Estimate is compared with the original. If it has drifted more than 2% against the Guest, the Exchange waits in *Awaiting Approval* until the Guest approves or declines.
5. **Execute.** The deposit is swept to the Venue and converted with one or more Venue Orders.
6. **Payout.** The proceeds, less fees and Margin, are withdrawn to the Recipient Address.

If anything can't complete (an amount outside the limits, a declined Estimate, a compliance refusal), the deposit is refunded to the Refund Address, with no Margin taken.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Waiting
    Waiting --> Confirming: deposit seen
    Waiting --> Expired: 24h, no deposit
    Confirming --> Verifying: screening hold
    Confirming --> AwaitingApproval: rate drift > 2%
    Confirming --> Exchanging: sweep to Venue
    AwaitingApproval --> Exchanging: approved
    AwaitingApproval --> RefundPending: declined / timed out
    Exchanging --> Sending: converted
    Sending --> Finished: paid out
    RefundPending --> Refunded
    Finished --> [*]
    Refunded --> [*]
```

The Guest sees these **Statuses**. Internally, each Exchange moves through finer-grained **Stages**, and every Stage maps to exactly one Status. [CONTEXT.md](CONTEXT.md) defines the full domain language.

## Architecture

A monorepo with five hexagonal backend services and the Guest website ([ADR-0008](docs/adr/0008-monorepo-of-five-hexagonal-services.md)). The services are split only where there's an outside vendor or an audit boundary, so custody credentials, Venue credentials, the Ledger and compliance records each live in a service that nothing else can reach into.

```mermaid
flowchart LR
    Guest((Guest)) --> Web[website<br/>Next.js]
    Web --> EX[exchange-service<br/>API · Workflow · Ops Console]
    EX <-->|HTTP + Kafka| CU[custody-service<br/>BitGo]
    EX <-->|HTTP + Kafka| VE[venue-service<br/>Binance]
    EX <-->|Kafka| LE[ledger-service<br/>double-entry Ledger]
    EX <-->|HTTP + Kafka| CO[compliance-service<br/>screening · KYC]
    EX --> T[(Temporal)]
    EX --> PM[Postmark email]
```

| Module | Responsibility |
| --- | --- |
| [`exchange-service`](exchange-service) | Public Guest API, Estimator, the Exchange Workflow on Temporal, Ops Console API, email notices, outbox |
| [`custody-service`](custody-service) | Wallet interface and BitGo adapter, Deposit Address pool and cooldown, deposit notifications, transfers |
| [`venue-service`](venue-service) | Venue interface and Binance adapter: quotes, funding addresses, Venue Orders, withdrawals |
| [`ledger-service`](ledger-service) | Postings and balances in a double-entry Ledger |
| [`compliance-service`](compliance-service) | Screening, the Compliance policy (proceed, hold or refuse) and the compliance record |
| [`website`](website) | Guest website: exchange form, status page, tracker, information pages |
| [`platform/architecture-rules`](platform/architecture-rules) | Shared ArchUnit rules that enforce the hexagonal dependency direction |

Key design choices:

- **Hexagonal services.** Domain and application code depend on no framework or vendor, and an ArchUnit test fails the build if the dependency direction breaks.
- **Temporal drives the lifecycle.** Each Exchange is one Workflow, keyed by its Exchange ID, that owns the durable timers for expiry, late deposits, approval and cooldown ([ADR-0005](docs/adr/0005-temporal-drives-exchange-lifecycle.md)).
- **Kafka for asynchronous communication.** Every event goes through the publisher's transactional outbox, keyed by Exchange ID, with bounded retries and a dead-letter topic per consumer ([ADR-0014](docs/adr/0014-kafka-for-asynchronous-communication.md)).
- **Idempotent everywhere.** Each cross-service request carries an idempotent reference, and vendor sends are held by a committed claim, so a redelivery never sends twice ([ADR-0022](docs/adr/0022-a-vendor-send-is-held-by-a-claim.md)).
- **No accounts.** The Exchange ID lets a Guest view an Exchange, and only the action secret lets them act on it ([ADR-0009](docs/adr/0009-exchange-id-to-view-action-secret-to-act.md)).

All the decisions are recorded as [Architecture Decision Records](docs/adr), and the behaviour of each capability is specified in [`openspec/specs`](openspec/specs).

## Tech stack

- **Backend:** Java 25, Spring Boot 4.2, Spring Cloud Stream (Kafka binder), OpenFeign, Temporal Java SDK, MySQL, ShedLock, MapStruct, Lombok, JSpecify + NullAway
- **Frontend:** Next.js 16, TypeScript, a client generated from the OpenAPI document, Vitest
- **Build:** Gradle 9 composite build. Every version is pinned in [`gradle.properties`](gradle.properties)
- **Quality gates:** Spotless, Checkstyle, Error Prone, ArchUnit, JaCoCo coverage, PIT mutation testing, japicmp API compatibility, jqwik property tests for the Ledger
- **Tests:** Testcontainers (MySQL, Kafka, Temporal dev server), WireMock stubs for every vendor, Temporal's time-skipping test environment

## Getting started

### Prerequisites

- macOS or Linux (Windows is not supported, because the checkout uses symlinks)
- Docker, running, for `make check`
- Any JDK 17+ to start Gradle. The build downloads the Java 25 toolchain and Node itself
- `jq`, for the agent hooks in `.claude/hooks/`

### Build and test

Run every command from the repository root:

```bash
make fmt            # format all backend and website sources
make fast           # format check, compile, style, unit and architecture tests (no containers)
make check          # fast + container tests, coverage, mutation and API-compatibility gates (needs Docker)
make check-changed  # check only the builds changed since origin/main
```

To create an Ops Console key for an operator ([ADR-0025](docs/adr/0025-operators-are-admitted-by-a-key-from-configuration.md)):

```bash
make operator-key NAME=ops-alice
```

[docs/agents/harness.md](docs/agents/harness.md) covers caches, Gradle worker limits and how to run without the caches.

## Agentic development workflow

crypto-swap is built with an agentic workflow in [Claude Code](https://claude.com/claude-code), driven by specs.

- **Specs first.** Each change is proposed, applied and archived with [OpenSpec](https://github.com/Fission-AI/OpenSpec). The current specs are in [`openspec/specs`](openspec/specs).
- **Issue to PR.** The `/issue-to-pr` skill takes one `ready-for-agent` GitHub issue all the way to a merged pull request.
- **Guardrails.** Hooks format each edited file, run `make fast` before an agent ends its turn and guard `git push`.
- **Shared memory.** [`docs/agents/learnings.md`](docs/agents/learnings.md) collects what earlier agents learned the hard way.

Contributors, human or agent, start with [AGENTS.md](AGENTS.md).

## Repository layout

```
.
├── exchange-service/       # API, Workflow, Ops Console (+ -api and -client modules)
├── custody-service/        # custody vendor adapter and Deposit Address pool
├── venue-service/          # Binance adapter
├── ledger-service/         # double-entry Ledger
├── compliance-service/     # screening and compliance record
├── website/                # Next.js Guest website
├── platform/               # shared ArchUnit rules
├── config/                 # Spotless and Checkstyle configuration
├── docs/adr/               # Architecture Decision Records
├── docs/agents/            # harness, work loop, learnings, triage
├── openspec/specs/         # capability specs
├── CONTEXT.md              # domain language
└── AGENTS.md               # guide for coding agents
```

## License

[MIT](LICENSE)
