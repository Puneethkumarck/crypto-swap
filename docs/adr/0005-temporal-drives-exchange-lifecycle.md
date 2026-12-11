# Temporal drives the Exchange lifecycle; Postgres is the source of truth

Each Exchange runs as one Temporal Workflow whose Workflow ID is the Exchange ID, so starting it is idempotent. The Workflow waits for the deposit (signalled from the custody vendor's webhook), runs screening, the sweep, Venue Orders and the payout as Activities, and owns the durable timers (24-hour expiry, 7-day late-deposit window, 24-hour Awaiting Approval timeout). Ops Console actions reach it as signals or updates. Postgres, written by Activities, holds the Exchange record and the Ledger and is what the Ops Console, reporting and reconciliation read. We chose this over treating Workflow history as the source of truth (it is not a queryable database) and over a hand-rolled state machine with cron sweeps. Production uses Temporal Cloud; local development and CI use the Temporal dev server.

ADR-0008 refines this: the Exchange record and the Ledger are in separate services' databases, and the custody vendor's webhook reaches the Workflow through custody-service.

ADR-0010 refines this: the Exchange record is in MySQL, not Postgres. Temporal is a departure from the Architecture Standard, which drives every lifecycle by state machine; ADR-0011 keeps that state machine as the fallback for a lifecycle that does not need Temporal.

ADR-0024 refines this: an Activity reaches another service by publishing a Kafka request event through the outbox, and the result reaches the Workflow as a signal. The Workflow is started through the outbox, and each wait for a result has a timeout after which an operator takes over.

An extra deposit (#39) refines this: a deposit an Exchange did not take as its own gets a second Workflow type, `ExtraDepositWorkflow`, for its separate lifecycle. It has its own Workflow ID (`extra-deposit-{exchangeId}-{12 hex}`), is started by signal-with-start through the outbox, has its own recorded histories under `ExtraDepositWorkflowReplayTest` from its first commit, and its results reach it by reference (`{exchangeId}:X{10 hex}:{STEP}:{N}`).
