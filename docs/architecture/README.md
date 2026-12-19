# crypto-swap architecture description

A snapshot of the current (v1) architecture of crypto-swap, as one model seen through seven viewpoints, plus quality perspective reviews. It follows the method of *Modeling Software Architecture*: C4 levels 1-3 for structure, a sequence diagram per use case, and the information, operational, concurrency, development and deployment views.

- **State:** `current`, read from the code on `main` at commit `695c0d17`. The production deployment view is `target`: decided by ADRs, not built.
- **Date:** 2026-12-14.
- **System boundary:** the five backend services, the website, and the Kafka, Temporal and MySQL they run on. BitGo, Binance, Didit, Postmark and the blockchain networks are external systems.
- **Decisions** live in [`docs/adr`](../adr). This model links to them and does not restate them. Where a view and an ADR disagree, the ADR wins, and the view records the difference as an open question.
- **Language** follows [CONTEXT.md](../../CONTEXT.md).
- **Diagrams** are SVGs with icons, built from specs by [diagrams/build.py](diagrams/README.md); edit the spec and rebuild, never the SVG. They draw no arrows: layers, lanes and step numbers carry order and dependency. Every diagram has a legend and a detail table directly under it. Element types are in [metamodel.md](metamodel.md).

## Map of views

| # | Viewpoint | Question | Reader | Start here | State |
|---|---|---|---|---|---|
| - | Metamodel | Which element types, and how are they styled? | Everyone | [metamodel.md](metamodel.md) | current |
| 1 | Functional | What must the system do? | Product, business | [functional/](functional/README.md) | current |
| 2 | Context (C4) | What is the logical structure? | Management (L1), leads (L2), developers (L3) | [context/](context/README.md) | current |
| 3 | Information | What data does it hold, and how is it shaped? | Developers, auditors | [information/](information/README.md) | current |
| 4 | Operational | How do functions, components and data work together, per use case? | Developers, operators | [operational/](operational/README.md) | current |
| 5 | Concurrency | Where does work overlap, and what keeps it correct? | Senior developers | [concurrency/](concurrency/README.md) | current |
| 6 | Development | Where does code live, and how does a change ship? | Contributors, human or agent | [development/](development/README.md) | current |
| 7 | Deployment | Where does each component run? | Operations | [deployment/](deployment/README.md) | current (local, CI); target (production) |
| - | Perspectives | Does the architecture meet its quality concerns? | Leads, reviewers | [perspectives/](perspectives/README.md) | current |

## C4 diagrams

| Level | Diagram |
|---|---|
| 1 System context | [context/l1-system-context.md](context/l1-system-context.md) |
| 2 Containers | [context/l2-containers.md](context/l2-containers.md) |
| 3 Components | [website](context/l3-website.md), [exchange-service](context/l3-exchange-service.md), [custody-service](context/l3-custody-service.md), [venue-service](context/l3-venue-service.md), [ledger-service](context/l3-ledger-service.md), [compliance-service](context/l3-compliance-service.md) |
| Catalogue | [context/component-map.md](context/component-map.md): every component, Kafka topic and internal route, with its canonical name |

## Use cases and sequence diagrams

One file per use case, each with a sequence diagram of the main path, branches for timeouts and refusals, alternate flows and the source files it was read from. [operational/README.md](operational/README.md) maps every one of the 55 OpenSpec capabilities to a use case.

| ID | Use case | Primary actor |
|---|---|---|
| [UC-01](operational/sequences/uc-01-get-an-estimate.md) | Get an Estimate | Guest |
| [UC-02](operational/sequences/uc-02-create-an-exchange.md) | Create an Exchange | Guest |
| [UC-03](operational/sequences/uc-03-follow-an-exchange.md) | Follow an Exchange | Guest |
| [UC-04](operational/sequences/uc-04-receive-a-deposit.md) | Receive a deposit | BitGo (for the Guest) |
| [UC-05](operational/sequences/uc-05-screen-a-deposit.md) | Screen a deposit | Exchange Workflow |
| [UC-06](operational/sequences/uc-06-recheck-and-approve.md) | Re-check the Estimate and approve | Exchange Workflow, Guest |
| [UC-07](operational/sequences/uc-07-sweep-to-the-venue.md) | Sweep to the Venue | Exchange Workflow |
| [UC-08](operational/sequences/uc-08-convert-on-the-venue.md) | Convert on the Venue | Exchange Workflow |
| [UC-09](operational/sequences/uc-09-pay-out.md) | Pay out | Exchange Workflow |
| [UC-10](operational/sequences/uc-10-refund-a-deposit.md) | Refund a deposit | Exchange Workflow, Guest |
| [UC-11](operational/sequences/uc-11-expire-and-release-the-deposit-address.md) | Expire and release the Deposit Address | Exchange Workflow (timers) |
| [UC-12](operational/sequences/uc-12-notify-the-guest.md) | Notify the Guest | Notifier, Operator |
| [UC-13](operational/sequences/uc-13-handle-an-extra-deposit.md) | Handle an Extra deposit | Extra Deposit Workflow, Operator |
| [UC-14](operational/sequences/uc-14-refund-a-cooldown-deposit.md) | Refund a Cooldown deposit | Extra Deposit Workflow, Guest, Operator |
| [UC-15](operational/sequences/uc-15-return-an-unassigned-deposit.md) | Return an Unassigned deposit | Operator |
| [UC-16](operational/sequences/uc-16-operator-views-an-exchange.md) | Operator views an Exchange | Operator |
| [UC-17](operational/sequences/uc-17-review-a-held-exchange.md) | Review a held Exchange | Operator |
| [UC-18](operational/sequences/uc-18-recover-a-stopped-exchange.md) | Recover a stopped Exchange | Operator |
| [UC-19](operational/sequences/uc-19-approve-a-write-off.md) | Approve a Write-off | Operator |
| [UC-20](operational/sequences/uc-20-pause-exchange-creation.md) | Pause Exchange creation | Operator |
| [UC-21](operational/sequences/uc-21-post-to-the-ledger.md) | Post to the Ledger (shared by every money movement) | Workflow Activities |

## Other views worth knowing

- [information/stage-status.md](information/stage-status.md): all 73 Stages grouped by the Status each maps to.
- [information/events.md](information/events.md): every Kafka event, its key, topic, producer and consumer, and the idempotency reference formats.
- [concurrency/README.md](concurrency/README.md): seven pipelines and the main concurrency risks.
- [development/l3-quality-gates.md](development/l3-quality-gates.md): what `make fast` and `make check` run, and what each step catches.
- [deployment/l3-local.md](deployment/l3-local.md): the laptop environment against vendor test environments.

## Model-wide open questions

Found while modeling, where specs, ADRs and code disagree. Each view has its own list of open questions too.

1. **Workflow at a stop.** exchange-conversion, exchange-payout and exchange-sweep say the Workflow "SHALL complete" at a stop. exchange-operator-recovery says it "SHALL NOT end", and `ExchangeWorkflowImpl` waits for an operator. The sequences draw what the code does.
2. **Signals, not updates.** ADR-0005 says Ops Console actions reach the Workflow "as signals or updates". The code uses only signals, relayed by the outbox.
3. **Sell-back topic name.** The exchange-operator-recovery spec says `venue-order-commands`; the code uses `venue-place-order-commands`.
4. **Ingress routes.** ADR-0017 has the ingress forward only `/v1/guest/**` and `/webhooks/{vendor}/**`. The local proxy forwards `/v1/`, and BitGo reaches custody-service through a tunnel. No production ingress exists yet.
5. **Asset names.** custody-service uses `USDT_ERC20` and `USDC_ERC20`; the other services use `USDT` and `USDC`.
6. **Unused internal routes.** `GET /internal/v1/deposit-address-pools/{asset}` and `GET /internal/v1/balances` have no caller in v1.
7. **Production.** Hosting provider, ingress, private network, secrets, and Temporal Cloud credentials are undecided. See [deployment/README.md](deployment/README.md).
8. **Supported networks.** v1 supports only Bitcoin and Ethereum (the `Network` enums), but CONTEXT.md defines an Asset with the example "USDT on Tron".

## Keeping it current

The model is a snapshot. Take a new one when a change moves a box, a flow, a table or a topic. Update the component map first, because every other view takes its names from it. Then update the affected views and this index's date and commit.
