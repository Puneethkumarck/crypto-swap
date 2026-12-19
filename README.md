# crypto-swap

[![check](https://github.com/Puneethkumarck/crypto-swap/actions/workflows/check.yml/badge.svg)](https://github.com/Puneethkumarck/crypto-swap/actions/workflows/check.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 25](https://img.shields.io/badge/Java-25-orange)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6db33f)
![Next.js 16](https://img.shields.io/badge/Next.js-16-black)

**A no-sign-up crypto exchange.** A Guest sends one coin and receives another in their own wallet, with no account. crypto-swap runs the execution itself: it holds the deposit through a custody vendor, trades on an external Venue, records every movement in a double-entry Ledger and pays out to the Guest's address.

> Status: in active development (v1). Not deployed and not audited, so don't send it real funds. It runs end to end on a laptop against vendor test environments ([below](#run-the-whole-system-on-a-laptop)).

**v1 at a glance**

| | |
| --- | --- |
| Assets | BTC on Bitcoin; ETH, USDT and USDC on Ethereum |
| Rates | Floating only, with the Margin built into the rate ([ADR-0003](docs/adr/0003-floating-rates-only-in-v1.md)) |
| Vendors | BitGo (custody), Binance (Venue), Didit (screening), Postmark (email) |
| Guests | No account: the Exchange ID lets a Guest view, a private action secret lets them act |
| Operators | An Ops Console for reviews, recovery, returns and write-offs, every action audited |

## How an Exchange works

![Six panels: Estimate, Create, Deposit, Re-check, Execute and Payout](docs/images/exchange-flow.svg)

1. **Estimate.** The Guest picks a pair, such as ETH → USDC, and sees an Estimate. v1 uses floating rates only, and the Margin is built into the rate, so no fee is shown separately.
2. **Create.** The Guest gives a Recipient Address and, optionally, a Refund Address and an email. They get a Deposit Address and a private link that carries an action secret in its `#secret=` fragment.
3. **Deposit.** BitGo reports the deposit, which is confirmed, posted to the Ledger and screened by compliance.
4. **Re-check.** Before the sweep, a fresh Estimate is compared with the first. If it is more than 2% worse for the Guest, the Exchange waits in *Awaiting Approval* for the Guest to approve or decline. A decline, or no answer within 24 hours, refunds the deposit.
5. **Execute.** The deposit is swept to the Venue and converted with Venue Orders. A remainder left unfilled goes into a new order, up to 5 orders by default.
6. **Payout.** The proceeds, less the Venue's fees and the Margin, are withdrawn to the Recipient Address. The payout, its network fee and the Margin are posted to the Ledger.

If an Exchange can't complete (an amount outside the limits, a declined or unanswered Estimate, a compliance refusal), the deposit is refunded to the Refund Address with no Margin taken: BTC and ETH less the network-fee estimate, USDT and USDC whole. The Refund Address is screened again before the refund is sent. After the sweep, an Exchange that stops waits for an operator, who can return the deposit from the Venue, including when part or all of it was already converted.

### What the Guest sees

![Exchange Statuses: the happy path from Waiting to Finished, and the detours Expired, Verifying, Awaiting Approval, Failed, Refund Pending and Refunded](docs/images/statuses.svg)

The Guest sees these **Statuses** on the status page and in the tracker. Internally, each Exchange moves through finer-grained **Stages**, and every Stage maps to exactly one Status. Every refund starts in *Refund Pending*, while the Refund Address is screened again or awaited, and ends in *Refunded*. A refund for an amount outside the limits, a compliance refusal or a failed Exchange shows *Failed* while it is sent; a declined or unanswered Estimate's refund is sent from *Refund Pending*.

When a step fails or passes its timer, the Exchange stops for an operator and the Guest sees *taking longer than usual* under the same Status. The timers default to 30 minutes for a Posting, screening or Venue Order, and 2 hours for the sweep, the Venue credit, the payout and a refund. [CONTEXT.md](CONTEXT.md) defines the full domain language.

### When a deposit doesn't fit

![Six safety nets: extra deposits, cooldown deposits, unassigned deposits, screened refunds, operator recovery and write-offs](docs/images/safety-nets.svg)

Coins don't always arrive the way an Exchange expects. Each of these cases has its own path:

- **Extra deposit.** Another Asset or a second transfer to a Deposit Address gets its own record and Workflow and is posted as owed to the Guest. One received while the Exchange is in progress, or in another Asset, is returned or closed by an operator. The Guest sees *Verifying* while it is open.
- **Cooldown deposit.** One in the Exchange's own Asset, sent after it is Finished or Refunded, or Expired past its late-deposit window, is screened and refunded to the Refund Address on file. With no address on file it waits in *Refund Pending*, then moves to the holding wallet after the holding-move delay (7 days by default), if it is worth more than twice the network fee.
- **Unassigned deposit.** Coins that no Exchange holds are owed to their unknown sender until an operator returns them.
- **Refunds are screened.** The Refund Address is screened wherever it comes in, and again before every refund and every return from the Venue. One that doesn't clear waits for an operator, who retries or gives another address.
- **Operator recovery.** A failure after the sweep, a held review or a stopped refund waits in the Ops Console. Every operator action in the Ops Console writes an audit record. For all but one, it is in the same transaction as the change it makes ([ADR-0026](docs/adr/0026-an-operator-action-is-recorded-in-the-transaction-of-its-change.md)). The exception is linking a KYC document: that change is made in compliance-service, and the record is written once its answer comes back.
- **Write-off.** Coins lost with no one to owe them to become a pending Write-off. Only an operator's approval posts it to `LOSSES` ([ADR-0031](docs/adr/0031-losses-are-written-off-after-an-operator-approves.md)).

## Architecture

A monorepo with five hexagonal backend services and the Guest website ([ADR-0008](docs/adr/0008-monorepo-of-five-hexagonal-services.md)). The services are split only where there's an outside vendor or an audit boundary, so custody credentials, Venue credentials, the Ledger and compliance records each live in a service that nothing else can reach into.

![crypto-swap as a map: Guests and operators reach the front door; exchange-service holds the Estimator, Workflow, Notifier and outbox; Kafka links it to the custody, venue, ledger and compliance services, each behind its vendor](docs/images/architecture.svg)

| Module | Responsibility |
| --- | --- |
| [`exchange-service`](exchange-service) | Guest API, Estimator, the Exchange Workflow on Temporal, the Ops Console API, email notices, creation limits and pauses, outbox |
| [`custody-service`](custody-service) | Wallet interface and BitGo adapter: Deposit Address pool and cooldown, deposit notifications, transfers, the holding wallet |
| [`venue-service`](venue-service) | Venue interface and Binance adapter: quotes, funding addresses, Venue Orders, withdrawals |
| [`ledger-service`](ledger-service) | Postings and balances in a double-entry Ledger, including `LOSSES` for approved Write-offs |
| [`compliance-service`](compliance-service) | Screening through Didit, the Compliance policy (proceed, hold or refuse) and the compliance record |
| [`website`](website) | Guest website: exchange form, status page, tracker, information pages, with its own design system |
| [`platform/architecture-rules`](platform/architecture-rules) | Shared ArchUnit rules that enforce the hexagonal dependency direction |

Key design choices:

- **Hexagonal services.** Domain and application code depend on no framework or vendor, and an ArchUnit test fails the build if the dependency direction breaks.
- **Temporal drives the lifecycle.** Each Exchange is one Workflow, keyed by its Exchange ID, that owns the durable timers for expiry, late deposits, approval and cooldown ([ADR-0005](docs/adr/0005-temporal-drives-exchange-lifecycle.md)). Every Workflow change must replay recorded histories, and a test proves it ([ADR-0030](docs/adr/0030-exchange-workflow-changes-replay-recorded-histories.md)).
- **Kafka for asynchronous communication.** Every service sends to Kafka only from its transactional outbox. A message is keyed by its Exchange ID, or by the Deposit Address when no Exchange holds the deposit (an unassigned deposit, a Write-off with no Exchange). Consumers have bounded retries and a dead-letter topic each ([ADR-0014](docs/adr/0014-kafka-for-asynchronous-communication.md)).
- **Idempotent requests.** Each request to another service carries a reference built from the Exchange ID and its Stage, such as `{exchangeId}:REFUND_TRIGGERED`, and vendor sends are held by a committed claim, so a redelivery never sends twice ([ADR-0022](docs/adr/0022-a-vendor-send-is-held-by-a-claim.md)). The Exchange Workflow asks the other services through Kafka ([ADR-0024](docs/adr/0024-the-exchange-workflow-asks-through-kafka.md)); exchange-service also calls the other four services directly over HTTP: custody-service to assign a Deposit Address and estimate fees, venue-service for funding addresses and trading terms, compliance-service to screen an address and record review decisions and KYC links, and ledger-service to list Postings for the Ops Console.
- **No accounts.** The Exchange ID lets a Guest view an Exchange, and only the action secret lets them act on it ([ADR-0009](docs/adr/0009-exchange-id-to-view-action-secret-to-act.md)). The website and the Guest API share one origin ([ADR-0023](docs/adr/0023-website-and-guest-api-share-one-origin.md)).
- **Operators by key.** The Ops Console admits an operator by a key from configuration, which holds only its SHA-256 ([ADR-0025](docs/adr/0025-operators-are-admitted-by-a-key-from-configuration.md)).
- **An accessible website of its own.** The Guest website has its own identity and targets WCAG 2.2 AA ([ADR-0032](docs/adr/0032-the-website-has-its-own-identity-and-meets-wcag-2-2-aa.md)). Its tokens and rules are in [DESIGN.md](DESIGN.md), and a test holds the stylesheet to it.

All 32 decisions are recorded as [Architecture Decision Records](docs/adr), and the behaviour of each capability is specified in [`openspec/specs`](openspec/specs). The [architecture description](docs/architecture/README.md) has the C4 diagrams, a sequence diagram per use case, and the information, concurrency, development and deployment views.

## Tech stack

- **Backend:** Java 25, Spring Boot 4.2, Spring Cloud Stream (Kafka binder), OpenFeign, Temporal Java SDK, MySQL, ShedLock, MapStruct, Lombok, JSpecify + NullAway
- **Frontend:** Next.js 16, TypeScript, a client generated from the OpenAPI document, Vitest, axe for accessibility checks
- **Build:** Gradle 9 composite build. Every version is pinned in [`gradle.properties`](gradle.properties)
- **Quality gates:** Spotless, Checkstyle (which also refuses Java comments outside an allow-list), Error Prone, ArchUnit, JaCoCo coverage, PIT mutation testing, japicmp API compatibility, jqwik property tests for the Ledger
- **Tests:** Testcontainers (MySQL, Kafka, Temporal dev server), WireMock stubs for every vendor, Temporal's time-skipping test environment, replay of recorded Workflow histories

## Getting started

### Prerequisites

- macOS or Linux (Windows is not supported, because the checkout uses symlinks)
- Docker, running, for `make check` and the laptop sandbox
- Any JDK 17+ to start Gradle. The build downloads the Java 25 toolchain and Node itself. The laptop sandbox needs a Java 25 JDK and the website's Node version installed
- `jq`, for the agent hooks in `.claude/hooks/`

### Build and test

Run every command from the repository root:

```bash
make fmt            # format all backend and website sources
make fast           # format check, compile, style, unit and architecture tests (no containers)
make check          # fast + container tests, coverage, mutation and API-compatibility gates (needs Docker)
make check-changed  # check only the builds changed since origin/main
```

`make check` runs at most four Gradle workers, so the container suites don't starve Docker. [docs/agents/harness.md](docs/agents/harness.md) covers caches, worker limits and how to run without the caches.

To create an Ops Console key for an operator ([ADR-0025](docs/adr/0025-operators-are-admitted-by-a-key-from-configuration.md)):

```bash
make operator-key NAME=ops-alice
```

### Run the whole system on a laptop

`local/sandbox.sh` starts every service, the website and their infrastructure for manual testing, against vendor test environments:

```bash
local/sandbox.sh up       # compose stack, jars, services, website; waits for health
local/sandbox.sh status
local/sandbox.sh down     # stops everything; data volumes stay
```

The website and the Guest API share one origin at <http://localhost:3100>, and the Temporal UI is at <http://localhost:8233>.

| Vendor | In the sandbox |
| --- | --- |
| BitGo | Its real test environment, with Hoodi testnet Ether and test tokens |
| Didit | Its real sandbox |
| Binance | A local stub with switches for part-filled orders, refused orders and failed withdrawals |
| Postmark | The test token, which accepts mail and delivers none |

Copy `local/sandbox.env.example` to `~/.crypto-swap-sandbox.env` and fill it in first. [local/README.md](local/README.md) covers the setup, the timers you can shorten for a test day, recording evidence per test case and the known limits (BTC can't run on testnet, and payouts are stubbed).

## Agentic development workflow

crypto-swap is built with an agentic workflow in [Claude Code](https://claude.com/claude-code), driven by specs.

- **Specs first.** Each change is proposed, applied and archived with [OpenSpec](https://github.com/Fission-AI/OpenSpec). The current specs, one per capability, are in [`openspec/specs`](openspec/specs).
- **Issue to PR.** The `/issue-to-pr` skill takes one `ready-for-agent` GitHub issue all the way to a merged pull request: OpenSpec propose and apply, one review round by fresh agents, fixes, and a merge after a passing `make check`.
- **Illustrated summaries.** `/issue-to-pr` posts an illustrated summary on each pull request through `/illustrated-pr-summary`, so a reader can see what changed for Guests, operators and the money without reading code. It needs the `illustrated-feature-guide` skill, which is not in this repository.
- **Guardrails.** Hooks format each edited file, run `make fast` before an agent ends its turn and guard `git push`.
- **Shared memory.** [`docs/agents/learnings.md`](docs/agents/learnings.md) collects what earlier agents learned the hard way.

Contributors, human or agent, start with [AGENTS.md](AGENTS.md).

## Repository layout

```
.
├── exchange-service/       # Guest API, Workflow, Ops Console (+ -api and -client modules)
├── custody-service/        # BitGo adapter, Deposit Address pool, holding wallet
├── venue-service/          # Binance adapter
├── ledger-service/         # double-entry Ledger
├── compliance-service/     # Didit screening and compliance record
├── website/                # Next.js Guest website
├── platform/               # shared ArchUnit rules
├── local/                  # laptop sandbox: compose stack, Binance stub, evidence capture
├── config/                 # Spotless and Checkstyle configuration
├── bin/                    # build helpers (changed-build check, worker limit)
├── docs/architecture/      # C4, sequence diagrams and other architecture views
├── docs/adr/               # Architecture Decision Records
├── docs/agents/            # harness, work loop, learnings, triage
├── docs/images/            # the illustrations in this README
├── openspec/specs/         # capability specs
├── CONTEXT.md              # domain language
├── DESIGN.md               # the website's design system
└── AGENTS.md               # guide for coding agents
```

## License

[MIT](LICENSE)
