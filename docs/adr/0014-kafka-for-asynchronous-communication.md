# Services communicate asynchronously through Kafka events; SQS and SNS are not used

The Architecture Standard sends commands to another service on SQS, publishes status events on SNS with an SQS queue per subscriber, and keeps Kafka for ordered history or replay. crypto-swap instead uses Kafka events for all asynchronous communication between services: the requests a service is asked to act on (sweep requested, Venue Order requested, Posting requested and so on), the results it reports for them, custody-service's deposit notifications, and exchange-service's Status changes. Every event is written through the publishing service's outbox and keyed by the Exchange ID, so each service sees one Exchange's events in order and any consumer can replay them. The one exception is money no Exchange holds, keyed by the Deposit Address instead: custody-service's notification and drop of a deposit to an address no Exchange holds, which carry no Exchange ID; custody-service's `RETURN_DEPOSIT` transfer requests and results that send such a deposit back; and ledger-service's Posting requests and results that record it and its return, which carry the Deposit Address in place of the Exchange ID (amended for #44, 2026-12-03). The email notices now, and webhooks for Delegates later (ADR-0006), are consumers of the same Status topic. We chose one broker because every request already has a result event on Kafka, so moving the request side there too removes SQS without adding request and reply plumbing.

The one synchronous state change on a Guest's path is still the Deposit Address assignment at creation (ADR-0010), and synchronous calls are still used for data needed to finish a request, as the standard allows. Two operator actions also change another service's state synchronously: recording a review decision and linking a KYC document are calls from the Ops Console to compliance-service, because the decision must be on record before the Exchange Workflow applies it. Each carries an idempotent reference.

## Considered Options

- **SQS for commands, SNS for events, as the standard says**: no departure, but two AWS services beside Kafka, and no ordering across one Exchange's events or replay for a consumer added later.
- **SQS for commands, Kafka for events**: keeps the standard's command rule and SQS's redelivery and dead-letter queue, but two brokers, and each request and its result travel on different infrastructure.

## Consequences

- **Contract ownership**: a request topic's contract is owned by the service that acts on it and lives in that service's `-api` module, as a queue would be; exchange-service depends on it to publish. A result, deposit-notification or Status topic is owned by its publisher. Every contract is versioned and checked by japicmp.
- **Retries and dead letters**: what SQS gave us is now ours. Every service sends and consumes through Spring Cloud Stream's Kafka binder, as the Architecture Standard says, not through Spring Kafka directly. Consumers use the binder's bounded retries and a dead-letter topic per consumed topic; a record in a dead-letter topic raises an alert.
- **Idempotency**: Kafka delivers at least once, so every consumer must change state once when it processes an event twice (ADR-0011), using the idempotent reference each request carries.
- The `EventRouting` outbound routes use only `KAFKA`; no service depends on Spring Cloud AWS SQS or SNS.
- Integration and business tests run MySQL and Kafka; LocalStack is not needed for messaging.
- This refines ADR-0008 and ADR-0010.
