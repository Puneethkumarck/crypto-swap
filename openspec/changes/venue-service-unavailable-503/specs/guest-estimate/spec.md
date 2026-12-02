# Spec Delta

## ADDED Requirements

### Requirement: Another crypto-swap service is answered as a vendor
Wherever exchange-service calls another crypto-swap service synchronously, a callee that cannot be reached, times out or answers 5xx SHALL give a 503 with an exchange-service `CSW-EXC-NNNN` code the caller may retry, and a callee's 4xx SHALL give a sanitised 500, logged at ERROR, never a 400 (ADR-0019). No body SHALL name the callee or carry its text. venue-service's quote is the only such call today.

#### Scenario: A failing callee
- **WHEN** a guest route needs an answer from another crypto-swap service and that service cannot be reached, times out or answers 5xx
- **THEN** the route answers 503 with an exchange-service code the caller may retry, and the body names no service

#### Scenario: A refusing callee
- **WHEN** a guest route needs an answer from another crypto-swap service and that service answers 4xx
- **THEN** the route answers 500 with the internal-error code and the reason phrase, logged at ERROR, never a 400

## MODIFIED Requirements

### Requirement: An unavailable Venue is reported as such
When venue-service reports the Venue unavailable, cannot be reached, times out or answers 5xx, the limits and Estimate queries SHALL answer 503 with one `CSW-EXC-NNNN` code the Guest may retry, with no amount, logging the cause (ADR-0019). An answer that is not a quote, or a 4xx (logged at ERROR, never a 400), SHALL answer a sanitised 500. No body SHALL name the Venue or venue-service, or carry its text.

#### Scenario: Venue unavailable
- **WHEN** a Guest asks for an Estimate while venue-service answers 503 with its Venue-unavailable code
- **THEN** the query answers 503 with the exchange-service Venue-unavailable code and no amount

#### Scenario: Venue unavailable for the limits
- **WHEN** a Guest asks for a pair's limits while venue-service answers 503 with its Venue-unavailable code
- **THEN** the query answers 503 with the exchange-service Venue-unavailable code and no amount

#### Scenario: venue-service fails
- **WHEN** a Guest asks for an Estimate while venue-service answers 500, 502 or a 503 without its Venue-unavailable code, cannot be reached, or its answer breaks off or times out after the headers
- **THEN** the query answers 503 with the exchange-service Venue-unavailable code and the reason phrase as its message, and the body names no service and carries none of venue-service's code or message

#### Scenario: venue-service fails the limits query
- **WHEN** a Guest asks for a pair's limits while venue-service answers 500, 502 or a 503 without its Venue-unavailable code, cannot be reached, or its answer breaks off or times out after the headers
- **THEN** the query answers 503 with the exchange-service Venue-unavailable code and the reason phrase as its message

#### Scenario: A failing venue-service is logged at ERROR
- **WHEN** venue-service answers the quote query with a 5xx, or gives no answer
- **THEN** exchange-service logs at ERROR a line with the Venue-unavailable code and the cause: venue-service's status, or that it gave no answer

#### Scenario: venue-service answers something that is not a quote
- **WHEN** a Guest asks for an Estimate while venue-service answers 200 with a body that is not a usable quote
- **THEN** the query answers 500 with the internal-error code and the reason phrase as its message

#### Scenario: venue-service refuses the query
- **WHEN** a Guest asks for an Estimate while venue-service answers the quote query with a 400 or a 422 carrying its own error code and message
- **THEN** the query answers 500 with the internal-error code and the reason phrase as its message, and the body names no service and carries none of venue-service's code or message

#### Scenario: venue-service refuses the limits query
- **WHEN** a Guest asks for a pair's limits while venue-service answers the quote query with a 400 or a 422
- **THEN** the query answers 500 with the internal-error code and the reason phrase as its message

#### Scenario: A refusal is logged at ERROR
- **WHEN** venue-service refuses the quote query with a 4xx carrying its own error code and message
- **THEN** exchange-service logs at ERROR a line with venue-service's status, error code and message

#### Scenario: The quote-refused code is retired
- **WHEN** any guest route answers an error
- **THEN** its code is never `CSW-EXC-0014`, and the committed OpenAPI document lists 400 on a guest route only for the Guest's own mistakes, with venue-service's failures under 500 and 503

#### Scenario: 503 in the OpenAPI document
- **WHEN** the OpenAPI document of the guest routes is generated
- **THEN** it lists 503 on the limits and Estimate routes, and the committed document matches it

### Requirement: Business tests drive the public API through the client
exchange-service SHALL have a business-test suite that starts it on a random port and drives the guest routes through `exchange-service-client`, with venue-service played by a WireMock stub, so it runs with Docker and no other service.

#### Scenario: Estimate through the client
- **WHEN** a business test asks for an Estimate through `exchange-service-client` while the venue-service stub answers a quote
- **THEN** it receives the Estimate, and the stub saw one quote query for the pair

#### Scenario: Refusal through the client
- **WHEN** a business test asks through the client for an amount the service refuses
- **THEN** the client raises an exception carrying the HTTP status and the service's `CSW-EXC-NNNN` error

#### Scenario: Unavailable Venue through the client
- **WHEN** a caller asks through the client while exchange-service answers 503 with its Venue-unavailable code
- **THEN** the client raises its own Venue-unavailable exception, which the caller may retry and which is not the exception for other failures, and keeps the code as its own constant (ADR-0019)

#### Scenario: venue-service refusal through the client
- **WHEN** a business test asks through the client for the limits or an Estimate while the venue-service stub answers the quote query with a 400 or a 422
- **THEN** the client raises the exception for other failures with status 500 and the internal-error code, not the Venue-unavailable exception

#### Scenario: Error for a caller that accepts no JSON
- **WHEN** a caller calls a guest route accepting only a type other than JSON
- **THEN** the call answers 406 with a `CSW-EXC-NNNN` error written as JSON, not the not-admitted 401

#### Scenario: Client outlasts venue-service's client
- **WHEN** a consuming service sets no timeout for `exchange-service-client`
- **THEN** the client reads for longer than `venue-service-client` can take (2 s to connect and 13 s to read; it reads an answer that takes just over 15 s), so the 503 caused by a slow venue-service reaches the caller before its own timeout

#### Scenario: Slow venue-service through the client
- **WHEN** a business test asks for an Estimate while the venue-service stub answers after 14 s, with neither client's timeout shortened
- **THEN** the client raises its Venue-unavailable exception carrying exchange-service's 503 with the Venue-unavailable code and the reason phrase, not its own timeout

#### Scenario: Slow venue-service for the limits through the client
- **WHEN** a business test asks for a pair's limits while the venue-service stub answers after 14 s, with neither client's timeout shortened
- **THEN** the client raises its Venue-unavailable exception carrying exchange-service's 503 with the Venue-unavailable code and the reason phrase, not its own timeout
