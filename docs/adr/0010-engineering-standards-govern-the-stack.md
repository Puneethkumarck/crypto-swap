# The engineering standards govern the stack; ADRs record where crypto-swap departs from them

Code, build and tests follow our five engineering standards: [Engineering](https://claude.ai/artifact/E71vc1FPGtD4c1MWkPy1Ef), [Architecture](https://claude.ai/artifact/5mwpdRjK5yjvdTnjgX74mE), [Project Structure and Build Configuration](https://claude.ai/artifact/PHT21RnVf3UCc4NXuZQeR1), [Coding](https://claude.ai/artifact/3njNEGsu5wh6C72w3WUGoa) and [Testing](https://claude.ai/artifact/8vnrhprzF3QPsLDKuyeatr). Where they disagree with an earlier ADR, the standards win and the ADR is refined or superseded; where crypto-swap must depart from a standard, an ADR records it and the ADR wins. We chose one shared standard over a stack reasoned out for this project alone, so that every service, and every agent working on one, follows the same conventions.

The standards live as Claude artifacts, not in this repository. Agents read them through the Claude Docs connector; CI and agents without that access cannot, so every rule an agent must follow is also a check in the build (see `docs/agents/harness.md`). Where a standard and a check disagree, the check is what holds, and the standard is corrected.

## What this means for crypto-swap

- **Platform**: Java 25 (overriding the standard's `javaVersion=21`), Spring Boot 4, Spring Cloud, Spring Cloud AWS, MySQL 8.4 with Flyway, and every library on its latest stable release at bootstrap, pinned in the root `gradle.properties`. Test container images match the production engine versions.
- **Messaging**: commands to another service travel on SQS, status notifications on SNS, and Kafka is used only for ordered history or replay. The platform is AWS.
- **Architecture**: each service follows the standard's layers (`api.model`, `application`, `domain`, `infrastructure`) and carries its `ArchitectureTest` verbatim. Spring stereotype and transaction annotations are allowed in the domain.
- **Build**: one repository. Each service is its own Gradle build with `{service}`, `{service}-api` and `{service}-client` modules; a root composite build includes all five, so a contract and its consumers compile and test together in one change. Every `-api` module is checked for binary compatibility against its last published version.
- **Names**: base package and Maven group `com.cryptoswap.{exchange|custody|venue|ledger|compliance}`; error codes `CSW-{EXC|CUS|VEN|LED|CMP}-NNNN`; AWS resource prefix `{env}-cswap-`.
- **Website**: TypeScript on Next.js, calling exchange-service's public API through a client generated from its OpenAPI spec.

## Departures from the standards

- **Deposit Address assignment is synchronous.** The standard changes another service's state only by command message. Creating an Exchange calls custody-service once, over HTTP, to assign a Deposit Address, with the Exchange's public ID as the idempotency key, because the Guest must see the address in the response. This is the only such call.
- Guest and webhook access (ADR-0012), crypto amounts (ADR-0013) and the Exchange ID (ADR-0012) depart from the standard as those ADRs say.

## Considered Options

- **ADRs win and the standards are forked for crypto-swap**: keeps Temporal, Postgres and Kafka-only events, but leaves crypto-swap on conventions no other project shares.
- **Decide each conflict separately**: no single rule for the next agent to follow.
- **Copy the standards into the repository as the source of truth**: readable by every agent and CI, but a second copy to keep in step with the shared one.

## Consequences

- ADR-0008 is refined: services own MySQL rather than Postgres databases, commands travel by SQS rather than HTTP from Activities, status events by SNS rather than Kafka, and domain code may carry Spring stereotype and transaction annotations.
- The standards still contain template placeholders (`acme`, `orders`) and rules this ADR overrides; they are to be edited to point at the ADR wherever crypto-swap departs.

ADR-0014 refines this: all asynchronous communication between services, requests as well as events, travels as Kafka events; SQS and SNS are not used. It also records two more synchronous state changes, both operator actions on compliance-service: recording a review decision and linking a KYC document.

ADR-0015 refines this: v1 uses no AWS service and no OAuth2. No service depends on Spring Cloud AWS, secrets come from environment variables, and the AWS resource prefix names nothing in v1.

ADR-0016 refines this: tests listen on random ports, not the fixed ports of the Testing and Project Structure standards, so the container suites of several services can run at the same time.

ADR-0005 stands: Temporal drives the Exchange lifecycle, a departure from the Architecture Standard's state machine, which ADR-0011 keeps as the fallback for a lifecycle that does not need Temporal.
