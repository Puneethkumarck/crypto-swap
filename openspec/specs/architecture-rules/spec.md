# architecture-rules Specification

## Purpose

Keeps every backend service's code in its layers and keeps time and coin amounts handled the way ADR-0011 and ADR-0013 require, by failing the build when a rule is broken.

## Requirements

### Requirement: Standard layering rules
Each service's build SHALL enforce the Architecture Standard's layering rules, unchanged: contracts and domain reach no other layer, application and infrastructure reach only contracts, configuration and domain, entities stay in persistence adapters, controllers stay in the application layer, and adapters implement domain ports.

#### Scenario: Domain reaches infrastructure
- **WHEN** a domain class references a class in the infrastructure layer
- **THEN** `make fast` fails and names both classes

#### Scenario: Domain uses a persistence or web type
- **WHEN** a domain class references a JPA, web, messaging, HTTP-client or JSON type
- **THEN** `make fast` fails

#### Scenario: General coding rules
- **WHEN** production code writes to standard output, uses `java.util.logging`, uses field injection or throws a generic exception
- **THEN** `make fast` fails

### Requirement: Spring wiring and transactions are allowed in the domain
The domain SHALL be allowed Spring's stereotype and transaction annotations and no other Spring type (ADR-0010).

#### Scenario: Stereotype in the domain
- **WHEN** a domain class is annotated with a Spring stereotype or transaction annotation
- **THEN** the architecture tests pass

#### Scenario: Other Spring type in the domain
- **WHEN** a domain class references any other Spring type
- **THEN** `make fast` fails

### Requirement: Time comes from an injected Clock
Domain code and scheduled jobs SHALL NOT read the system clock. They obtain the time only from a `Clock` given to them (ADR-0011).

#### Scenario: Domain reads the system clock
- **WHEN** a domain class obtains the current time without a `Clock` argument, for example `Instant.now()` or `System.currentTimeMillis()`
- **THEN** `make fast` fails and names the class

#### Scenario: Job creates its own clock
- **WHEN** a scheduled job obtains a system clock itself, for example `Clock.systemUTC()`
- **THEN** `make fast` fails

#### Scenario: Time read from a given Clock
- **WHEN** a domain class reads the time from a `Clock` it was given
- **THEN** the architecture tests pass

### Requirement: No binary floating point
Domain code, contracts and persistence models SHALL NOT declare a field, parameter or return value of type `double` or `float`, primitive or boxed (ADR-0013).

#### Scenario: Floating-point field
- **WHEN** a domain, contract or persistence class declares a `double` or `float` field, parameter or return type
- **THEN** `make fast` fails and names the member

### Requirement: Crypto and fiat amount types stay apart
A class that uses `CryptoAmount` or `Asset` SHALL NOT use the fiat `Money` type or `CurrencyCode`, and the reverse (ADR-0013).

#### Scenario: Fiat currency code beside a crypto amount
- **WHEN** a class references both `CryptoAmount` and `CurrencyCode`
- **THEN** `make fast` fails and names the class

#### Scenario: Fiat-only class
- **WHEN** a class references `CurrencyCode` and neither `CryptoAmount` nor `Asset`
- **THEN** the architecture tests pass

### Requirement: The crypto-swap rules are shared
The Clock, floating-point and amount rules SHALL be defined once and applied by every service's build, so that a service cannot carry a weaker copy.

#### Scenario: Service without the shared rules
- **WHEN** a service in the root build does not apply the shared rules
- **THEN** `make fast` fails

### Requirement: Each crypto-swap rule is proved by a violation
For each crypto-swap rule the build SHALL contain a deliberate violation that the rule is shown to reject, so that a rule that stops detecting anything fails the build.

#### Scenario: Rule stops detecting
- **WHEN** a crypto-swap rule is changed so that it no longer rejects its violation sample
- **THEN** `make fast` fails
