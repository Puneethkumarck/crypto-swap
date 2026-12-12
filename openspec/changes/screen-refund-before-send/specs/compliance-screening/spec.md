# Spec Delta

## ADDED Requirements

### Requirement: An address screening request is consumed from Kafka
compliance-service SHALL consume address screening requests from `compliance-address-screening-requests` (`KAFKA_TOPIC_ADDRESS_SCREENING_REQUESTS`). Each request SHALL carry an Exchange ID, a reference, an Asset and an address. The consumer SHALL have bounded retries and a dead-letter topic. A request that fails validation SHALL be dead-lettered at once.

#### Scenario: Request screened
- **WHEN** a valid address screening request for an Exchange is consumed
- **THEN** the address is screened on its Asset and the screening is kept in the Exchange's compliance record under the request's reference

#### Scenario: Invalid request
- **WHEN** a request lacks its reference, its Asset or its address, or has a blank address
- **THEN** it is dead-lettered without being retried and nothing is screened

#### Scenario: Database unavailable
- **WHEN** the screening cannot be recorded for a transient database failure
- **THEN** the request is tried again, and dead-lettered after the last attempt

### Requirement: The address screening decision is published on a result topic
compliance-service SHALL decide an address screening under the Recipient Address policy and SHALL publish `AddressScreeningDecision` (Exchange ID, reference, decision) on `compliance-address-screening-results` (`KAFKA_TOPIC_ADDRESS_SCREENING_RESULTS`). It SHALL do so through the outbox, in the transaction that records the screening, keyed by the Exchange ID.

#### Scenario: Clear address
- **WHEN** the vendor reports the address clear
- **THEN** one decision `PROCEED` is published under the request's reference

#### Scenario: Flagged address
- **WHEN** the vendor reports the address flagged
- **THEN** one decision `REFUSE` is published under the request's reference

#### Scenario: Vendor unavailable
- **WHEN** the vendor cannot answer
- **THEN** the policy's decision for an unavailable screening, `REFUSE` by default, is published

### Requirement: A redelivered address screening request screens once
A request whose reference is already on record for the same Exchange, Asset and address SHALL screen nothing, record nothing and publish nothing again. A request whose reference is on record for another Exchange, Asset or address SHALL be dead-lettered with nothing screened.

#### Scenario: Request redelivered
- **WHEN** the same request is consumed twice
- **THEN** the vendor is asked once and one decision is published

#### Scenario: Reference reused for another address
- **WHEN** a request carries a reference on record for another address
- **THEN** it is dead-lettered, the vendor is not asked and no decision is published

### Requirement: The address screening contract is in compliance-service-api
`AddressScreeningRequest` and `AddressScreeningDecision` SHALL be records in `compliance-service-api`, with fixtures in its test fixtures. The request SHALL bound its reference and address to 128 characters each, trimmed.

#### Scenario: Contract validated
- **WHEN** a request with a reference of 129 characters is validated
- **THEN** it is refused
