# Proposal

## Why

Every deposit must be screened when it arrives and before it is swept, so that flagged funds never reach the Venue (#3, story 66). exchange-service asks for that screening asynchronously (ADR-0014), and the Ops Console needs to read an Exchange's compliance record (#20). compliance-service so far screens only a Recipient Address, synchronously, and offers no read of its record.

## What Changes

- compliance-service consumes deposit screening requests from a Kafka request topic whose contract it owns, screens the deposit transaction through its Screening interface, decides proceed, hold or refuse under the Compliance policy, records the result, and publishes the decision on a result topic.
- A redelivered request is screened once: the request's idempotent reference is unique in the compliance record, and a request whose reference is on record is not screened or published again.
- The result is written through a transactional outbox (Namastack Outbox, as the Architecture standard requires) in the same commit as the record, keyed by the Exchange ID.
- The consumer retries a retryable failure a bounded number of times, then sends the request to a dead-letter topic; a record sent there is logged at ERROR and counted on a metric an alert watches. An invalid request goes there at once.
- The Compliance policy gets a second set of rules, for deposits, with its own defaults: clear proceeds, flagged and unavailable hold the Exchange for review (Verifying). **BREAKING** for configuration only: the Recipient Address rules move under `application.compliance-policy.recipient-address`; nothing is deployed yet.
- The Screening interface screens a deposit transaction, and the Didit adapter does it through Didit's transaction screening API, returning clear, flagged or unavailable and failing closed.
- A new internal route, `GET /internal/v1/compliance-records/{exchangeId}`, returns an Exchange's compliance record (Recipient Address and deposit screenings, each with its result, decision and time), and `compliance-service-client` gains a method for it.
- The request and result contracts are versioned in `compliance-service-api` and checked by japicmp once a baseline is published.

## Capabilities

### New Capabilities

- `deposit-screening`: the asynchronous screening of a deposit transaction: the request and result contracts and topics, idempotent processing by reference, outbox publication, bounded retries and the dead-letter topic with its alert.

### Modified Capabilities

- `compliance-screening`: the Screening interface also screens deposit transactions; the Compliance policy holds separate rules for Recipient Addresses and deposits; the Didit adapter maps transaction screening; the compliance record holds deposit screenings and can be read on an internal route.

## Impact

- `compliance-service`: new domain model and handlers for deposit screening, a Kafka listener, an outbox publisher and handler, a Flyway migration (deposit screening table and the outbox tables), Kafka error handling, a new controller route, configuration.
- `compliance-service-api`: new contracts `DepositScreeningRequest`, `DepositScreeningDecision` and `ComplianceRecordResponse`.
- `compliance-service-client`: a method to read the compliance record.
- Build: Namastack Outbox (`namastackVersion` in `gradle.properties`); Spring Kafka (already on the classpath) carries the messages.
- `docs/agents/harness.md`: records that compliance-service adds back the outbox and uses Spring Kafka, not Spring Cloud Stream, for messaging.
- exchange-service will publish the request and consume the result in its own ticket; nothing changes there now.
