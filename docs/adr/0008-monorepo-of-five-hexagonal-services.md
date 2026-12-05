# A monorepo of five hexagonal services

crypto-swap is built as five backend services and the website in one repository, not as a single deployable. We split only where there is an outside vendor or an audit boundary, so that custody credentials, Venue credentials, the Ledger and compliance records each sit in a service that nothing else can reach into. Each service owns its own Postgres database; no service reads another's tables.

- **exchange-service**: the public API, the Estimator, the Exchange Workflow and its Activities (ADR-0005), the Exchange record, the Ops Console API and the outbox. Email is an outbound adapter inside it.
- **custody-service**: the Wallet interface and its vendor adapter (ADR-0004), the Deposit Address pool and cooldown, and the custody vendor's webhook.
- **venue-service**: the Venue interface and its Binance adapter: prices and limits, the Venue's funding address, Venue Orders and withdrawals.
- **ledger-service**: Postings and balances.
- **compliance-service**: the Screening interface and its vendor adapter, the Compliance policy that turns a screening result into proceed, hold or refuse, and the compliance record of each Exchange: screening results, review decisions and KYC document references.

Every service is hexagonal. Its domain and application code depend on no framework and no vendor; they define ports. Inbound adapters (HTTP, Kafka consumers, Temporal workers) and outbound adapters (persistence, clients of other services, vendors) implement those ports. An architecture test in each service's build fails if the dependency direction is broken.

Services talk in two ways. exchange-service calls the other four over HTTP, from Activities and, for the Recipient Address check, at creation, each call carrying an idempotent reference; Temporal supplies the retries and durability, so those calls need no broker. Kafka carries events only: Status changes from exchange-service's outbox, and deposit notifications from custody-service's outbox. A topic's contract is versioned and owned by the service that publishes it.

## Considered Options

- **One deployable with the same ports**: least to run, but one process holds custody credentials, Venue credentials, the Ledger and compliance records together.
- **Four services, with screening inside exchange-service**: one fewer to run, but the compliance record would share a database with the Exchange record, and the Compliance policy could not change or be audited apart from the lifecycle.
- **Adding notification and API gateway services as well**: cleaner boundaries, but seven deployables for four assets and one Venue.
- **Kafka for commands as well as events**: maximum decoupling, but every Stage becomes a request and reply pair of topics on top of Temporal.

## Consequences

- The Deposit Address cooldown (ADR-0004) is a timer in the Exchange's Workflow: the Exchange holds its address until the cooldown ends and then returns it to custody-service's pool. No service other than exchange-service keeps a timer.
- This refines ADR-0005. The Exchange record lives in exchange-service's database and the Ledger in ledger-service's, so they are no longer written in one transaction. A Posting is made by an Activity with an idempotent reference, and the two agree once the Activity completes, not atomically. The custody vendor's webhook reaches the Workflow by way of custody-service and a Kafka event, not directly. The Ops Console reads the Ledger through ledger-service, not from a shared database.
- An Estimate needs a price from venue-service, and creating an Exchange needs compliance-service to screen the Recipient Address and custody-service to assign a Deposit Address, so both public API paths depend on other services being up.
- custody-service is reachable from the internet for the vendor's webhook; the internal APIs of venue-service, ledger-service and compliance-service are not.
- Shared code in the monorepo is limited to API and event contracts and test fixtures. Domain code is not shared between services.
- Email becomes a service of its own when something other than exchange-service needs it, such as webhooks for Delegates (ADR-0006).

ADR-0010 refines this: services own MySQL databases under the shared engineering standards; exchange-service sends commands to the other services by SQS and publishes Status changes by SNS, with Kafka used only for ordered history or replay; domain code may carry Spring stereotype and transaction annotations; and the one synchronous call is the Deposit Address assignment at creation.

ADR-0014 refines this: all asynchronous communication between services, requests as well as events, travels as Kafka events; SQS and SNS are not used.

ADR-0024 refines this: Activities do not call the other services over HTTP. They publish Kafka request events through the outbox, and the results reach the Workflow as signals. The exceptions, each a fresh read with no side effects that ADR-0024 lists, are the Venue's funding address, read from venue-service by the Activity that requests the sweep (#24), and a fresh Estimate before the sweep (#30): the pair's terms from venue-service, read by the Activity that checks the amount received, and custody-service's network-fee estimate, read by the Activity that requests a BTC or ETH refund.

ADR-0028 refines this: the email adapter sends through Postmark's HTTP API.
