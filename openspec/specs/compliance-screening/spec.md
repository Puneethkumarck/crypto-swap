# compliance-screening Specification

## Purpose

compliance-service screens the addresses an Exchange pays out to, turns each screening result into proceed, hold or refuse under a configurable Compliance policy, and keeps every result in its own compliance record, so exchange-service only ever sees a decision.

## Requirements

### Requirement: compliance-service is a service of the root build
The root build SHALL include compliance-service as its own build, with an application module, an `-api` contracts module and a `-client` module under group `com.cryptoswap.compliance`. It SHALL own a MySQL database migrated by Flyway, and SHALL be checked by the standard's `ArchitectureTest` and the crypto-swap architecture rules.

#### Scenario: Root check covers compliance-service
- **WHEN** `make check` is run at the repository root
- **THEN** compliance-service's three modules are compiled and their unit, architecture, integration and business tests run, and its coverage and mutation gates apply

#### Scenario: Database is migrated at start-up
- **WHEN** compliance-service starts against an empty MySQL database
- **THEN** Flyway creates the compliance record and reports no pending migration

#### Scenario: Shared rules applied
- **WHEN** compliance-service has no `CryptoSwapArchitectureTest` at `com.cryptoswap.compliance`
- **THEN** `make fast` fails

### Requirement: compliance-service has its own amount types
compliance-service SHALL define its own `Asset` and `CryptoAmount` (ADR-0013) and SHALL NOT use another service's domain code (ADR-0008). The supported Assets SHALL be BTC on Bitcoin (8 decimals), ETH on Ethereum (18), USDT on Ethereum (6) and USDC on Ethereum (6).

#### Scenario: Too many decimal places
- **WHEN** a `CryptoAmount` of 1.0000001 USDT is created
- **THEN** it is refused, because USDT has 6 decimals

#### Scenario: Arithmetic across Assets
- **WHEN** a USDT amount is added to a USDC amount
- **THEN** the addition is refused

#### Scenario: Arithmetic within one Asset
- **WHEN** 0.5 ETH is added to 0.25 ETH
- **THEN** the result is 0.75 ETH

### Requirement: The business tests run without the vendor
compliance-service SHALL have business tests that start the service on a random port and call it through `compliance-service-client`, with Didit replaced by a WireMock stub on a dynamic port (ADR-0016), so that they run on a laptop with Docker and no vendor credentials.

#### Scenario: Business tests on a laptop
- **WHEN** `make check` runs on a machine with Docker and no Didit credentials
- **THEN** compliance-service's business tests pass, and every call to Didit they cause is answered by the stub

### Requirement: Screening a Recipient Address returns only a decision
compliance-service SHALL offer an internal call, under `/internal/v1/` (ADR-0017), that takes a reference, an Exchange ID, an Asset and an address (a Recipient Address, or a Refund Address under the same rules), screens the address on that Asset's network, and answers with the Exchange ID and one decision: proceed, hold or refuse. The answer SHALL NOT carry the vendor's result, score or name.

#### Scenario: Clear address
- **WHEN** a caller screens a Recipient Address that the vendor reports clean
- **THEN** the answer is 200 with the Exchange ID and the decision proceed

#### Scenario: Flagged address
- **WHEN** a caller screens a Recipient Address that the vendor flags
- **THEN** the answer is 200 with the decision refuse, under the default Compliance policy

#### Scenario: Vendor unavailable
- **WHEN** a caller screens a Recipient Address and the vendor does not answer usably
- **THEN** the answer is 200 with the decision refuse, under the default Compliance policy

#### Scenario: Vendor too slow
- **WHEN** a caller screens a Recipient Address through `compliance-service-client` and the vendor does not answer within its timeouts
- **THEN** the caller gets 200 with the decision refuse before the client's own read timeout, under the default Compliance policy

#### Scenario: Vendor refuses our configuration
- **WHEN** a caller screens a Recipient Address and the vendor answers a 4xx other than 429 or 418, such as 401 or 403 for our API key (ADR-0019)
- **THEN** the answer is 500 with error code `CSW-CMP-0007` and the message "Internal Server Error", naming no vendor and carrying no vendor text; nothing is recorded; and the vendor's status, with its body when the HTTP client gives one, is logged at ERROR without the API key

#### Scenario: Invalid request
- **WHEN** a caller sends no reference, a reference longer than 128 characters, no Exchange ID, an unknown Asset, a blank address, or an address not shaped as an address on the Asset's network (such as an Ethereum address for BTC, `not-an-address`, or an address with surrounding spaces)
- **THEN** the answer is 400 with error code `CSW-CMP-0001` and a link to that code's documentation, and no screening is made or recorded

### Requirement: A repeated screening returns the recorded decision
An address screening under a reference already screened with a clear or flagged result for the same Exchange ID, Asset and address SHALL return the decision recorded with the first such result, without calling the vendor again, whatever unavailable results were recorded under it before or after. A reference with no clear or flagged result on record SHALL be screened again. A new reference SHALL be screened afresh, even for an Exchange ID, Asset and address screened before. Addresses SHALL be compared exactly, letter case and trailing spaces included.

#### Scenario: Creation retried
- **WHEN** a creation is retried, or a request redelivered, with the same reference, Exchange ID, Asset and address are screened twice and the first result was flagged
- **THEN** both answers are refuse, the vendor is called once, and the compliance record holds one result for them

#### Scenario: New reference for the same address
- **WHEN** an Exchange ID, Asset and address are on record with a clear result under one reference and are screened under another
- **THEN** the vendor is called again, and the answer is the decision of that new result

#### Scenario: Retry after the vendor was unavailable
- **WHEN** the vendor was unavailable for the first screening under a reference and reports the address clean on the second
- **THEN** the second answer is proceed, and the compliance record holds both results

#### Scenario: A late unavailable result does not hide a settled one
- **WHEN** a clear result is on record under a reference and an overlapping call with that reference records an unavailable result after it
- **THEN** the next screening with that reference answers with the decision recorded with the clear result, and the vendor is not called

#### Scenario: Addresses differing only in letter case
- **WHEN** a reference is on record with a clear result and is screened with that address in upper case
- **THEN** the answer is 422 with `CSW-CMP-0008`

### Requirement: Only named routes are admitted
compliance-service SHALL admit on its application port, with no credential, its internal routes under `/internal/v1/**` (ADR-0017) and the public routes of ADR-0012 that it serves (none), and SHALL refuse every other path there, `/actuator/**` included, with 401 and error code `CSW-CMP-0002`. The lists SHALL be pinned by a test. `compliance-service-client` SHALL send no `Authorization` header and read only its base URL from configuration.

#### Scenario: Internal call without a credential
- **WHEN** a caller on the private network sends a screening request to `/internal/v1/screenings/recipient-address` with no credential
- **THEN** the request is admitted and answered

#### Scenario: Path outside the lists
- **WHEN** a request is sent to the application port on a path outside the admitted lists, such as `/v1/screenings/recipient-address`, `/internalx/v1/screenings/recipient-address`, `/actuator/health` or `/actuator/prometheus`
- **THEN** the answer is 401 with error code `CSW-CMP-0002`, and no screening is made or recorded

#### Scenario: Route lists pinned
- **WHEN** a route is added to or removed from the admitted lists
- **THEN** the test that pins them fails until it is updated

#### Scenario: Client sends no credential
- **WHEN** `compliance-service-client` screens a Recipient Address
- **THEN** its request carries no `Authorization` header

### Requirement: The actuator answers only on the management port
compliance-service's actuator SHALL listen on its own management port (ADR-0018), not on the application port, and SHALL expose health with the liveness and readiness groups, info and the Prometheus scrape there with no credential.

#### Scenario: Probes and scrape on the management port
- **WHEN** the liveness and readiness probes, health, info and the Prometheus scrape are requested on the management port with no credential
- **THEN** each answers 200

#### Scenario: Actuator refused on the application port
- **WHEN** the same actuator paths are requested on the application port
- **THEN** each answers 401 with error code `CSW-CMP-0002`

### Requirement: The Screening interface returns clear, flagged or unavailable
compliance-service's Screening interface SHALL screen an address on an Asset's network, and a deposit transaction on an Asset's network, and return exactly one of clear, flagged or unavailable. What a result means for the Exchange SHALL be decided by the Compliance policy, not by the vendor adapter. An unavailable vendor SHALL give the result unavailable, not an error (ADR-0019).

#### Scenario: Vendor unavailable is a result
- **WHEN** the vendor times out, cannot be reached, answers 5xx, limits or bans us (429 or 418), or returns a body that cannot be read
- **THEN** the Screening interface returns unavailable and raises no error to the caller

#### Scenario: Deposit transaction screened
- **WHEN** a deposit transaction is screened
- **THEN** the Screening interface returns clear, flagged or unavailable for it

### Requirement: A vendor refusing our configuration is not a screening result
A vendor 4xx caused by our own configuration SHALL NOT be a screening result: the Screening interface SHALL raise an error instead, so that a bad credential is never recorded as a decision (ADR-0019).

#### Scenario: Vendor refusing our configuration is not a result
- **WHEN** the vendor answers a 4xx other than 429 or 418, such as 401 or 403
- **THEN** the Screening interface raises an error and returns no result

### Requirement: The Compliance policy is configurable
The Compliance policy SHALL turn each screening result into proceed, hold or refuse by configuration, without a code change, with one set of rules for Recipient Addresses and one for deposits. The Recipient Address defaults SHALL be: clear proceeds, flagged is refused, unavailable is refused. The deposit defaults SHALL be: clear proceeds, flagged is held, unavailable is held.

#### Scenario: Default policy
- **WHEN** the service runs with no policy configuration
- **THEN** for a Recipient Address clear gives proceed, flagged gives refuse and unavailable gives refuse, and for a deposit clear gives proceed, flagged gives hold and unavailable gives hold

#### Scenario: Flagged held instead of refused
- **WHEN** the policy is configured to hold a flagged Recipient Address
- **THEN** a flagged Recipient Address gives the decision hold

#### Scenario: Deposit rules configured on their own
- **WHEN** the deposit rules are configured to refuse a flagged deposit
- **THEN** a flagged deposit gives refuse, and the Recipient Address rules are unchanged

### Requirement: Each screening result is kept in the compliance record
Every screening that returns a result SHALL be recorded in compliance-service's own database, keyed by Exchange ID, with the Asset, the address, the result, the decision and the time it was made. An address screening SHALL also be recorded with its reference, and a deposit screening with its idempotent reference, the transaction hash and the amount.

#### Scenario: Result recorded
- **WHEN** a Recipient Address is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the reference, the Asset, the address, the screening result, the decision and the time of the screening

#### Scenario: Deposit result recorded
- **WHEN** a deposit is screened for an Exchange ID
- **THEN** the compliance record holds, under that Exchange ID, the reference, the Asset, the Deposit Address, the transaction hash, the amount, the screening result, the decision and the time of the screening

### Requirement: The Didit adapter is thin
The Didit adapter SHALL send the address and the Asset's network to Didit's wallet screening API with the API key from configuration, and SHALL map Didit's answer to clear, flagged or unavailable without any other decision, or raise an error for a 4xx caused by our configuration (ADR-0019). It SHALL be tested against a WireMock stub.

#### Scenario: Sanctions hit
- **WHEN** Didit reports a screened address with a sanctions hit
- **THEN** the adapter returns flagged

#### Scenario: High severity
- **WHEN** Didit reports a screened address with severity HIGH or CRITICAL and no sanctions hit
- **THEN** the adapter returns flagged

#### Scenario: Low severity
- **WHEN** Didit reports a screened address with severity UNKNOWN, LOW or MEDIUM and no sanctions hit
- **THEN** the adapter returns clear

#### Scenario: Not screened
- **WHEN** Didit answers with status PENDING or ERROR, times out, cannot be reached, or answers 5xx, 429 or 418
- **THEN** the adapter returns unavailable

#### Scenario: Didit refuses our request
- **WHEN** Didit answers 400, 401, 403, 404, 409 or 422
- **THEN** the adapter raises an error, logs Didit's status, with its body when the HTTP client gives one, at ERROR without the API key, and returns no result

#### Scenario: Screened answer without a usable verdict
- **WHEN** Didit answers SCREENED without `sanctions_hit`, without a severity, or with a severity it does not list (such as `SEVERE` or `low`)
- **THEN** the adapter returns unavailable, so the default policy refuses

#### Scenario: Flagged severities misconfigured
- **WHEN** `application.clients.didit.flagged-severities` is empty or names a severity Didit does not list (such as `CRITCAL` or `high`)
- **THEN** compliance-service refuses to start

#### Scenario: Request sent
- **WHEN** a USDT Recipient Address is screened
- **THEN** Didit receives the address with blockchain ETH and the configured API key in the `x-api-key` header

### Requirement: The compliance record is read on an internal route
compliance-service SHALL answer `GET /internal/v1/compliance-records/{exchangeId}` (ADR-0017) with the Exchange ID and every Recipient Address and deposit screening on record for it, oldest first, each with its Asset, address, result, decision and time, and for a deposit its reference, transaction hash and amount. It SHALL NOT carry the vendor's raw answer, score or name. `compliance-service-client` SHALL offer this read.

#### Scenario: Record with both kinds of screening
- **WHEN** an Exchange's Recipient Address and a deposit have been screened and its compliance record is read through `compliance-service-client`
- **THEN** the answer is 200 with both screenings, each with its result and decision

#### Scenario: Exchange with nothing on record
- **WHEN** the compliance record is read for an Exchange ID with no screening on record
- **THEN** the answer is 200 with empty lists

#### Scenario: Not an Exchange ID
- **WHEN** the compliance record is read with a path segment that is not a UUID
- **THEN** the answer is 400 with error code `CSW-CMP-0001`

### Requirement: The Didit adapter screens a deposit transaction
The Didit adapter SHALL submit a deposit to Didit's transaction API as an inbound crypto deposit, under a new transaction id for each call, and SHALL return clear or flagged only when Didit's transaction screening has completed with a severity Didit lists; otherwise unavailable. A 4xx caused by our configuration SHALL raise an error (ADR-0019).

#### Scenario: High severity transaction
- **WHEN** Didit completes the transaction screening with severity HIGH or CRITICAL
- **THEN** the adapter returns flagged

#### Scenario: Low severity transaction
- **WHEN** Didit completes the transaction screening with severity UNKNOWN, LOW or MEDIUM and leaves the transaction APPROVED
- **THEN** the adapter returns clear

#### Scenario: Transaction not approved
- **WHEN** Didit completes the transaction screening with a listed severity and the transaction's status is DECLINED, IN_REVIEW or AWAITING_USER
- **THEN** the adapter returns flagged

#### Scenario: Several transaction screenings
- **WHEN** Didit answers with more than one transaction screening result
- **THEN** a flag from any completed one decides; otherwise every one of them must have completed with a listed severity

#### Scenario: Flag known before screening finishes
- **WHEN** Didit declines the transaction, or one completed screening has a flagged severity, while another screening is still pending
- **THEN** the adapter returns flagged

#### Scenario: Screening not finished
- **WHEN** Didit answers with no transaction status, no transaction screening result, or one whose status is not COMPLETED (such as PENDING, ERROR or FAILED), or with a severity it does not list
- **THEN** the adapter returns unavailable

#### Scenario: Didit unavailable for a deposit
- **WHEN** Didit times out, cannot be reached, or answers 5xx, 429 or 418 to a deposit screening
- **THEN** the adapter returns unavailable

#### Scenario: Didit refuses our deposit request
- **WHEN** Didit answers 400, 401, 403, 404, 409 or 422 to a deposit screening
- **THEN** the adapter raises an error, logs Didit's status at ERROR without the API key, and returns no result

#### Scenario: Deposit request sent
- **WHEN** a USDT deposit is screened
- **THEN** Didit receives an inbound crypto transaction with the hash as `payment_reference_id`, the Deposit Address as the subject's wallet, currency USDT, chain ETH, the amount as a decimal string, and the configured API key in the `x-api-key` header

### Requirement: A reference is not reused for another address
An address screening whose reference has a clear or flagged result on record for another Exchange ID, Asset or address SHALL be answered 422 with error code `CSW-CMP-0008`, and nothing SHALL be screened or recorded.

#### Scenario: Same reference, other address
- **WHEN** a reference is on record with a clear result for one address and is screened with another address
- **THEN** the answer is 422 with `CSW-CMP-0008`, the vendor is not called, and nothing is recorded

### Requirement: An address screening names an Exchange or an unassigned deposit
`POST /internal/v1/screenings/recipient-address` SHALL take exactly one of `exchangeId` and `unassignedDepositId`, and answer 400 when both or neither are given. The decision SHALL echo the one given. A screening that names an unassigned deposit SHALL be recorded under that deposit and its reference, and SHALL NOT appear in any Exchange's compliance record. A reference on record for another subject, Asset or address SHALL be answered 422 `CSW-CMP-0008` with nothing screened.

#### Scenario: Screening for an unassigned deposit
- **WHEN** exchange-service screens an address with an `unassignedDepositId`, a reference and no `exchangeId`
- **THEN** the address is screened, the result is recorded under the deposit and the reference, and the answer echoes the `unassignedDepositId` with the decision

#### Scenario: Both or neither subject
- **WHEN** a request gives both `exchangeId` and `unassignedDepositId`, or neither
- **THEN** the answer is 400 and nothing is screened

#### Scenario: Reference reused for another subject
- **WHEN** a reference on record for one unassigned deposit is sent for another deposit or an Exchange
- **THEN** the answer is 422 `CSW-CMP-0008` and nothing is screened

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
