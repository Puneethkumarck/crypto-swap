# Spec Delta

## MODIFIED Requirements

### Requirement: One build covers every included service
The repository SHALL have a root build that includes each backend service as its own build, so that one command at the repository root builds and checks all of them. exchange-service SHALL be included, with an application module, an `-api` contracts module and a `-client` module under group `com.cryptoswap.exchange`. venue-service SHALL be included the same way, under group `com.cryptoswap.venue`.

#### Scenario: Fresh clone
- **WHEN** an engineer clones the repository on a machine with Docker and runs `make check`
- **THEN** exchange-service's three modules and venue-service's three modules are built and checked and the command exits 0

#### Scenario: No JDK 25 installed
- **WHEN** `make fast` is run on a machine whose installed JDK is not Java 25
- **THEN** the build obtains a Java 25 toolchain itself and compiles with it

#### Scenario: venue-service breaks a gate
- **WHEN** venue-service breaks an architecture rule, the coverage gate, the mutation gate or the fixed-test-port check
- **THEN** `make fast` or `make check` fails exactly as it would for exchange-service
