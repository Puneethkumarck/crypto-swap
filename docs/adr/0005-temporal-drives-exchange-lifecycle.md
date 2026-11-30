---
status: superseded by ADR-0011
---

# Temporal drives the Exchange lifecycle; Postgres is the source of truth

Each Exchange runs as one Temporal Workflow whose Workflow ID is the Exchange ID, so starting it is idempotent. The Workflow waits for the deposit (signalled from the custody vendor's webhook), runs screening, the sweep, Venue Orders and the payout as Activities, and owns the durable timers (24-hour expiry, 7-day late-deposit window, 24-hour Awaiting Approval timeout). Ops Console actions reach it as signals or updates. Postgres, written by Activities, holds the Exchange record and the Ledger and is what the Ops Console, reporting and reconciliation read. We chose this over treating Workflow history as the source of truth (it is not a queryable database) and over a hand-rolled state machine with cron sweeps. Production uses Temporal Cloud; local development and CI use the Temporal dev server.

ADR-0008 refines this: the Exchange record and the Ledger are in separate services' databases, and the custody vendor's webhook reaches the Workflow through custody-service.
