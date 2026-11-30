# Our own state machine drives the Exchange lifecycle

Each Exchange's lifecycle is the Architecture Standard's state machine, held in exchange-service's database: every Stage is a state, every asynchronous step is a triplet (`_TRIGGERED`, then `_COMPLETED` or `_FAILED`), and compensation runs after an irreversible step. The durable timers (24-hour expiry, 7-day late-deposit window, 24-hour Awaiting Approval timeout, the Deposit Address cooldown) are scheduled jobs under ShedLock that find Exchanges whose deadline has passed. This supersedes ADR-0005, which chose Temporal and rejected a hand-rolled state machine with cron sweeps; we reverse that so the lifecycle follows the same standard as every other service (ADR-0010).

## Consequences

- Retries and durability that Temporal gave us are now ours. Every consumer, every irreversible request and the custody webhook must be idempotent, and a test for each proves that processing it twice changes state once.
- The timers can only be tested if time is controlled, so domain code and jobs read time only from an injected `Clock`; an architecture rule forbids reading the system clock there.
- A test proves that every Stage maps to exactly one Status, and that the state machine allows exactly its listed transitions.
- Where earlier ADRs say the Exchange's Workflow or an Activity does something (ADR-0004, 0006, 0008), read the Exchange's state machine and its steps.
