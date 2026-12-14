# Information view

**Question:** what data does crypto-swap keep, which service owns each table, and how do records in different services refer to each other?

**Audience:**

| Level | Reader | Files |
|---|---|---|
| Overview | Technical leads, auditors | This file |
| One service's model | Developers and operators of that service | [exchange-service.md](exchange-service.md), [custody-service.md](custody-service.md), [venue-service.md](venue-service.md), [ledger-service.md](ledger-service.md), [compliance-service.md](compliance-service.md) |
| Data in flight | Developers of a producer or consumer | [events.md](events.md) |
| Exchange lifecycle | Developers, operators, support | [stage-status.md](stage-status.md) |

**State:** current, built 2026-12-14 from the Flyway migrations, JPA entities and `*-service-api` records on branch `docs/architecture-model`. crypto-swap has one operational model per service and no analytical model in v1 (see [metamodel](../metamodel.md)).

## Overview: who owns which tables

Each service owns its own MySQL database (ADR-0008, [L2 containers](../context/l2-containers.md)). Foreign keys exist only inside one database. Across services a record names another by value: the Exchange ID, the Deposit Address, the BitGo transfer ID, or an idempotency reference. The diagram groups each service's domain tables and draws every reference that crosses a group.

```mermaid
flowchart LR
  classDef store fill:#bbf7d0,stroke:#166534

  subgraph DBX["exchange_service [Store: MySQL]"]
    XEX[("Exchanges<br/>exchange, exchange_stage_history,<br/>exchange_extra_deposit")]:::store
    XACC[("Guest access<br/>exchange_action_token, exchange_notice,<br/>exchange_action_link_reissue")]:::store
    XCRE[("Creation guard<br/>exchange_creation_request, exchange_creation_attempt,<br/>exchange_creation_pause, exchange_creation_pause_history")]:::store
    XOPS[("Operator trail<br/>exchange_operator_action")]:::store
    XUN[("Unassigned deposits<br/>exchange_unassigned_deposit and its<br/>history, return orders, Posting retries")]:::store
    XWO[("Write-offs<br/>exchange_write_off and its<br/>history and orders")]:::store
  end
  subgraph DBC["custody_service [Store: MySQL]"]
    CPOOL[("Deposit Address pool<br/>deposit_address_pool, deposit_address")]:::store
    CDEP[("Deposits<br/>deposit, deposit_status_history")]:::store
    CTR[("Transfers<br/>transfer, transfer_status_history")]:::store
  end
  subgraph DBV["venue_service [Store: MySQL]"]
    VW[("Deposit watches<br/>deposit_watch and its history")]:::store
    VO[("Venue Orders<br/>venue_order and its history")]:::store
    VWD[("Withdrawals<br/>venue_withdrawal and its history")]:::store
  end
  subgraph DBL["ledger_service [Store: MySQL]"]
    LP[("Postings<br/>posting, posting_entry,<br/>posting_refusal, posting_reference")]:::store
  end
  subgraph DBO["compliance_service [Store: MySQL]"]
    OS[("Screenings<br/>address_screening, deposit_screening")]:::store
    OR[("Reviews<br/>review_decision, kyc_document")]:::store
  end

  XACC -- "exchange_id FK" --> XEX
  XOPS -.->|"subject = Exchange ID"| XEX
  XCRE -.->|"exchange_id = Exchange ID"| XEX
  XWO -.->|"exchange_id = Exchange ID"| XEX
  XWO -.->|"deposit_address"| XUN
  XEX -.->|"deposit_address"| CPOOL
  XEX -.->|"deposit.transferId"| CDEP
  XUN -.->|"transfer_id, deposit_address"| CDEP
  CPOOL -.->|"exchange_id = Exchange ID"| XEX
  CDEP -.->|"exchange_id = Exchange ID"| XEX
  CTR -.->|"exchange_id, idempotency_reference"| XEX
  CTR -.->|"deposit_transfer_id, deposit_address"| CDEP
  VW -.->|"exchange_id, idempotency_reference"| XEX
  VO -.->|"exchange_id, idempotency_reference"| XEX
  VWD -.->|"exchange_id, idempotency_reference"| XEX
  LP -.->|"exchange_id, reference"| XEX
  LP -.->|"deposit_address"| CPOOL
  LP -.->|"reference = writeOffId prefix"| XWO
  OS -.->|"exchange_id, reference"| XEX
  OS -.->|"unassigned_deposit_id"| XUN
  OR -.->|"exchange_id, deposit_reference"| XEX
```

| Shape / style | Meaning |
|---|---|
| Green cylinder | A group of tables in one service's database, owned by that service only |
| Subgraph | One service's database, named as in the L2 view |
| Solid arrow | A declared foreign key inside one database |
| Dashed arrow | A reference by value, with no foreign key; it points from the table that holds the value to the table it names |
| "Exchange ID" | `exchange.public_id`, the random UUID the Guest sees. Inside exchange-service, child tables point to `exchange.id`, the internal time-ordered ID, instead. Every other service stores the Exchange ID. |

Outbox and ShedLock tables are left out. Each service file lists them.

### Table counts (observed, end state of the migrations)

| Service | Domain tables | Infrastructure tables | Views |
|---|---|---|---|
| exchange-service | 18 | 4 (3 outbox, `shedlock`) | 4 |
| custody-service | 6 | 4 (3 outbox, `shedlock`) | 0 |
| venue-service | 6 | 4 (3 outbox, `shedlock`) | 0 |
| ledger-service | 4 | 3 (outbox) | 1 |
| compliance-service | 4 | 3 (outbox) | 0 |
| **Total** | **38** | **18** | **5** |

## Ledger accounts

The Ledger has nine accounts. Source: `Account` in `ledger-service/ledger-service/src/main/java/com/cryptoswap/ledger/domain/posting/model/core/Account.java` (observed). The same nine names are in the API enum `com.cryptoswap.ledger.api.model.Account` and in exchange-service's `LedgerAccount`. `posting_entry.account` stores the name as a string, with no lookup table.

| Account | Counts | Normal side | Balance means |
|---|---|---|---|
| `CUSTODY` | What we hold | Debit | Coins in our BitGo wallet at Deposit Addresses |
| `VENUE` | What we hold | Debit | Coins on the Venue |
| `HOLDING_WALLET` | What we hold | Debit | Coins moved to the holding wallet |
| `NETWORK_FEES` | What we pay | Debit | Network fees paid on sends |
| `VENUE_FEES` | What we pay | Debit | Fees the Venue charged on Venue Orders |
| `MARGIN` | What we earn | Credit | Our earnings on Exchanges |
| `OWED_TO_GUESTS` | What we owe | Credit | Coins of Guests' Exchanges and Extra deposits not yet paid out or refunded |
| `OWED_TO_UNKNOWN_SENDERS` | What we owe | Credit | Deposits no Exchange holds, still waiting to be returned |
| `LOSSES` | What we lose | Debit | Coins gone with no one to owe them to; posted only by a Write-off an operator approved (ADR-0031) |

Every amount is counted in one Asset (ADR-0013). A Posting balances per Asset: its debits equal its credits.

## Stage and Status

An Exchange has one **Stage** at a time. The Stage is our internal, finer-grained position, such as `SWEEP_TRIGGERED` or `VENUE_CREDIT_COMPLETED`. `exchange.stage` stores it, and `exchange_stage_history` keeps every Stage the Exchange has had. There are 73 Stages.

The **Status** is what the Guest sees, one of 11 words such as Waiting, Exchanging or Refunded. It is never stored. Each Stage maps to exactly one Status, its own Status. Two overlays can then replace it: open Extra deposits show Verifying, and Cooldown deposits waiting for a refund show Refund Pending. [stage-status.md](stage-status.md) has the full map.

## Derived values

These are computed from stored data, or copied from it for indexing. None is a source of truth.

| Value | Derived from | Where |
|---|---|---|
| Status shown to the Guest | Stage's own Status, then the two overlay counts | `Exchange.status()`; not stored |
| Own Status | `exchange.stage` | `Exchange.Stage.status()`; not stored |
| `exchange.stage` | Last entry of `exchange_stage_history` | Copied for Ops queries |
| `status` on `deposit`, `transfer`, `deposit_watch`, `venue_order`, `venue_withdrawal`, `exchange_unassigned_deposit`, `exchange_write_off`, `exchange_creation_pause` | Last entry of each table's history | Copied for lists and polls |
| `open_extra_deposits`, `refund_pending_extra_deposits` | Rows of `exchange_extra_deposit` in an open or refund-pending state | Counted and written with the Exchange row |
| `deposit_transaction_hash`, `sweep_transaction_hash`, `payout_transaction_hash`, `refund_transaction_hash`, `holding_move_transaction_hash`, `venue_return_transaction_hash` | JSON columns of `exchange` | Generated stored columns, for the Ops search |
| Account balances | `posting_entry`: debits minus credits per account and Asset | `account_balance_view`; turned to the normal side by the Internal Ledger API |
| Margin of one Exchange | Its Postings to `MARGIN` | Read from ledger-service; not stored on the Exchange |
| Deposit Address slot state (reserved, held, free) | Which of `address`, `exchange_id`, `claimed_until` are set | `deposit_address`; no status column (ADR-0020) |
| `exchange_unassigned_deposit.deposit_key` | SHA-256 of the length-prefixed BitGo transfer ID and Deposit Address | `UnassignedDeposit.keyOf` |
| Idempotency references | Exchange ID, Stage name and attempt or number | See [events.md](events.md) |
| Write-off Posting reference | `public_id` and the count of `RETRY` orders | `exchange_write_off_view.posting_retries` |
| Search and list views | `exchange_search_view`, `exchange_creation_pause_view`, `exchange_unassigned_deposit_view`, `exchange_write_off_view` | Ops Console reads views, never the aggregate |

The operator's review of a held deposit is stored twice: as the `review` JSON on `exchange` and as a `review_decision` row in compliance-service. compliance-service holds the compliance record. exchange-service holds the copy its Workflow acts on.

## Trace

Each table to the component that owns it ([component map](../context/component-map.md)) and to the context flow that supplies its rows. The functional view is empty, so no functional data elements are traced yet.

| Item | In view | Traced to | In view | Status |
|---|---|---|---|---|
| `exchange` | information | E5 Exchange Aggregate; `/v1/guest/**` create from W1 via E1, then Kafka results via E11 and Workflow Activities E10 | context | matched |
| `exchange_stage_history` | information | E5; written by E10 Workflow Activities with every Stage change | context | matched |
| `exchange_extra_deposit` | information | E5 and E9 Extra Deposit Workflow; `custody.deposit-notifications.v1` [Kafka] | context | matched |
| `exchange_creation_request` | information | E1 Guest API; `/v1/guest/**` create | context | matched |
| `exchange_creation_attempt` | information | E6 Creation Guard; `/v1/guest/**` create with the ingress's `X-Client-IP` | context | matched |
| `exchange_creation_pause`, `exchange_creation_pause_history` | information | E6; `/ops/v1/**` creation pause via E2 | context | matched |
| `exchange_operator_action` | information | E17 Operator Audit Trail; every `/ops/v1/**` action via E2 (ADR-0026) | context | matched |
| `exchange_action_token` | information | E7 Action Tokens; notices from E13 and `/ops/v1/**` reissue | context | matched |
| `exchange_notice` | information | E13 Notifier; `exchange-exchange-status-notifications` [Kafka] and Postmark's answer via E14 | context | matched |
| `exchange_action_link_reissue` | information | E7; `/ops/v1/**` reissue via E2 | context | matched |
| `exchange_unassigned_deposit`, `exchange_unassigned_deposit_history` | information | E15 Unassigned Deposits; `custody.deposit-notifications.v1` with no Exchange ID | context | matched |
| `exchange_unassigned_deposit_return_order`, `exchange_unassigned_deposit_posting_retry` | information | E15; `/ops/v1/**` via E2 | context | matched |
| `exchange_write_off`, `exchange_write_off_history` | information | E16 Write-offs; recorded from an in-process outbox entry (`WriteOffDueEntry`) that E8, E9 or E15 raise; no context flow names it | context | open |
| `exchange_write_off_order` | information | E16; `/ops/v1/write-offs/**` via E2 | context | matched |
| `exchange_outbox_*` (3) | information | E12 Exchange Outbox | context | matched |
| `shedlock` (exchange-service) | information | `CreationAttemptCleanupJob`; no component in the map owns exchange-service's scheduled jobs | context | open |
| `deposit_address_pool` | information | C3 Deposit Address Pool; seeded by `V1__10_create_deposit_address.sql`, no flow supplies it | context | open |
| `deposit_address` | information | C3; `PUT /internal/v1/exchanges/{exchangeId}/deposit-address` [HTTP], BitGo address via C6, `custody.deposit-address-releases.v1` [Kafka] | context | matched |
| `deposit`, `deposit_status_history` | information | C4 Deposit Tracker; `/webhooks/bitgo/transfers` via C2 and the BitGo transfer look-up | context | matched |
| `transfer`, `transfer_status_history` | information | C5 Transfer Executor; `custody.transfer-requests.v1` [Kafka] and BitGo sends via C6 | context | matched |
| `custody_outbox_*` (3) | information | C8 Custody Outbox | context | matched |
| `shedlock` (custody-service) | information | C7 Custody Jobs | context | matched |
| `deposit_watch`, `deposit_watch_status_history` | information | V2 Deposit Watch; `venue-watch-deposit-commands` [Kafka] and Binance deposit history via V5 | context | matched |
| `venue_order`, `venue_order_status_history` | information | V3 Venue Order Executor; `venue-place-order-commands` [Kafka] and Binance via V5 | context | matched |
| `venue_withdrawal`, `venue_withdrawal_status_history` | information | V4 Withdrawal Executor; `venue-withdraw-commands` [Kafka] and Binance via V5 | context | matched |
| `venue_outbox_*` (3) | information | V6 Venue Outbox | context | matched |
| `shedlock` (venue-service) | information | V2 and V4 poll jobs | context | matched |
| `posting`, `posting_entry`, `posting_refusal`, `posting_reference` | information | L1 Posting Consumer and L2 Ledger; `ledger-posting-requests` [Kafka] | context | matched |
| `account_balance_view` | information | L2, read by L3 Internal Ledger API; `/internal/v1/balances` | context | matched |
| `ledger_service_outbox_*` (3) | information | L4 Ledger Outbox | context | matched |
| `deposit_screening` | information | O1 Screening Consumers and O2 Compliance Policy; `compliance-deposit-screening-requests` [Kafka] | context | matched |
| `address_screening` | information | O1 and O4; `compliance-address-screening-requests` [Kafka] and `POST /internal/v1/screenings/recipient-address` [HTTP]. The HTTP route also screens Refund Addresses and return destinations, including for unassigned deposits, but the component map names only "Recipient Address at creation" | context | open |
| `review_decision`, `kyc_document` | information | O3 Compliance Review; `/internal/v1/compliance-records/{exchangeId}` review and KYC routes [HTTP] | context | matched |
| `compliance_service_outbox_*` (3) | information | O6 Compliance Outbox | context | matched |
| Each of the 18 Kafka events | information ([events.md](events.md)) | Topic row in the component map, with the same producer and consumer | context | matched |
| `ExchangeStatusChangedEvent.status` | information | Component map row "Turns Status changes into email notices"; the event carries the shown Status, overlays included | context | matched |
| 73 Stages, 11 Statuses | information ([stage-status.md](stage-status.md)) | E5 Exchange Aggregate | context | matched |
| Functional data elements | functional | none: the functional view has no diagrams yet | functional | open |

## Open questions

1. **`exchange_write_off` has no supplying context flow.** Write-offs are recorded from an in-process outbox entry raised by the Exchange Workflow, the Extra Deposit Workflow or Unassigned Deposits. Should the component map show a flow from those components to E16 Write-offs?
2. **exchange-service's `shedlock` has no owning component.** It serves `CreationAttemptCleanupJob`. Should the component map add an "Exchange Jobs" component, as custody-service has C7?
3. **`deposit_address_pool` is reference data seeded by a migration.** Adding an Asset needs a new migration. Is that the intended way to add an Asset, and should the model show it as reference data?
4. **The HTTP screening route does more than its row in the component map says.** `POST /internal/v1/screenings/recipient-address` also screens Refund Addresses given at creation or later and the destinations of Extra deposit and unassigned deposit returns. Should the route's purpose in the component map be widened?
5. **Asset names differ across services.** custody-service uses `USDT_ERC20` and `USDC_ERC20`. The venue, ledger, compliance and exchange APIs use `USDT` and `USDC`, with the network implied (Ethereum). CONTEXT.md says an Asset is a coin on a specific network. Which name is canonical for the model, and where does the mapping live?
6. **Temporal's own store is outside this model.** Workflow state (timers, signals, history) lives in Temporal's database, not in any service's. Should the information view list it, as the platform's store?
7. **The functional view is empty.** No functional data elements could be traced to tables. Revisit this trace when the functional view exists.
