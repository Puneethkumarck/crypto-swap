# The Exchange Workflow asks other services through Kafka and waits for their results as signals

ADR-0005 has Temporal drive the Exchange lifecycle but leaves open how an Activity reaches another service: by an HTTP call (ADR-0008) or by Kafka request and result events (ADR-0014). By the time this was decided, custody-service, venue-service and compliance-service already acted on Kafka request topics and reported on result topics, each request held by an idempotent reference and, where it sends through a vendor, by a claim (ADR-0022). We would rather the Workflow use those topics than add a second, synchronous route to each service.

## What this means

- **An Activity publishes, it does not call**: an Activity writes the Exchange's Stage change and the request event in one transaction through exchange-service's outbox, keyed by the Exchange ID, with a reference derived from the Exchange ID and the Stage. It returns once that is committed.
- **A result is a signal**: a consumer of each result topic signals the Exchange's Workflow, whose Workflow ID is the Exchange ID. The Workflow applies a result for the reference it is waiting on once, and ignores a redelivered or stale one. Deposit notifications from custody-service reach the Workflow the same way.
- **The Workflow is started through the outbox**: creating an Exchange writes the Exchange record and a start entry to the outbox in one transaction. The outbox relay starts the Workflow and retries until it succeeds; a start that finds the Workflow already running counts as done. An Exchange whose record committed therefore always gets its Workflow, and with it the expiry timer, even if the start lags the creation response.
- **A wait has a timeout, then an operator**: each wait for a result has a configurable timeout. When it passes, the Exchange stops and waits for an operator, as a failure after the sweep does (#40), and the Guest is told it is taking longer than usual. The operator's retry publishes the same request with the same reference, so the acting service does not act twice. A result that arrives after the timeout is still applied. The Workflow never guesses an outcome, as ADR-0022 requires of the acting service.
- **The timers are the Workflow's**: the 24-hour expiry, the 7-day late-deposit window, the 24-hour Awaiting Approval timeout, the 7-day move to the holding wallet and the end of the Deposit Address cooldown are durable timers in the Workflow, not scheduled jobs. Workflow code takes its time from Temporal (ADR-0011).
- **The Exchange record keeps its Stage**: Activities write the Stage to the Exchange record in MySQL, which the Ops Console and the status page read (ADR-0005). The Exchange aggregate still refuses a Stage change that is not listed, so the Stage-to-Status test and the transition test (ADR-0011) still apply, to the record the Activities write.

## Considered Options

- **HTTP calls from Activities, retried by Temporal** (ADR-0008's design): simpler Workflow code, but every service would need synchronous action routes beside the Kafka consumers it already has, and ADR-0014 would be reversed. ADR-0008 had rejected Kafka for commands because every Stage becomes a request and result pair on top of Temporal; ADR-0014 has since put those pairs on Kafka anyway, so the cost is already paid.
- **HTTP for quick actions, Kafka for long ones**: two styles in one Workflow, and the line between them would be redrawn with each new Stage.
- **Start the Workflow in the creation request, after the commit**: no relay involved, but a Guest who never retries a failed start leaves an Exchange with no Workflow, and a repair job would be needed to find it.
- **Wait for a result with no timeout**: the acting service's dead-letter alert brings in an operator, but a request lost before it reached that service would leave the Exchange hanging without anyone being told.

## Consequences

- This settles the question ADR-0005 left open and refines ADR-0008: Activities do not call the other services over HTTP. The synchronous calls left are those ADR-0010 and ADR-0014 list: the Deposit Address assignment and the Recipient Address check at creation, prices for an Estimate, and the two compliance operator actions.
- exchange-service runs a Temporal worker. Its Workflow tests run on Temporal's time-skipping test environment, so the timers are tested without waiting. Its business tests run against the Temporal dev server in a container (ADR-0005), with the other services as stubs and their results played as Kafka events.
- Every result consumer has bounded retries and a dead-letter topic (ADR-0014). Signalling a Workflow that has already finished is not an error; the result is recorded and dropped.
- Workflow code must be deterministic. Activities, not the Workflow, read the database, publish through the outbox and read time, from the injected `Clock`.
