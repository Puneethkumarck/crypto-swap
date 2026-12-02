# guest-estimate Specification

## Purpose

Lets a Guest, with no account, see the supported Assets and pairs, a pair's minimum and maximum, and an Estimate of what they will probably receive, through exchange-service's public routes.

## Requirements

### Requirement: Assets and pairs are listed
exchange-service SHALL list, on public routes with no credential, the four supported Assets (BTC, ETH, USDT and USDC), each with its network and its number of decimals, and the 12 ordered pairs of two different Assets.

#### Scenario: Assets with their network
- **WHEN** a Guest asks for the Assets
- **THEN** the answer lists BTC on the Bitcoin network with 8 decimals, ETH on Ethereum with 18, and USDT and USDC on Ethereum (ERC-20) with 6 each, and no venue-service call is made

#### Scenario: Pairs
- **WHEN** a Guest asks for the pairs
- **THEN** the answer lists the 12 ordered pairs of two different Assets, each with its send and receive Asset, and none with the same Asset on both sides

### Requirement: A pair's minimum and maximum
exchange-service SHALL answer a pair's minimum and maximum, in the send Asset, from venue-service's current quote. The maximum SHALL be the Venue's maximum. The minimum SHALL be the larger of the Venue's minimum and the smallest send amount, rounded up to the send Asset's decimals, whose Estimate is at least the network fee.

#### Scenario: Network fee raises the minimum
- **WHEN** a Guest asks for the limits of BTC to ETH, the Venue quotes a price of 20 ETH per BTC, a Venue fee rate of 0.001, a network fee of 0.001 ETH, a minimum of 0.0001 BTC and a maximum of 100 BTC, and the Margin is 0.005
- **THEN** the minimum is 0.00010061 BTC and the maximum is 100 BTC

#### Scenario: Venue minimum is the larger
- **WHEN** a Guest asks for the limits of a pair whose Venue minimum is larger than the amount whose Estimate covers the network fee
- **THEN** the minimum is the Venue's minimum

#### Scenario: Pair with no amount between the limits
- **WHEN** the minimum derived from the network fee is not below the Venue's maximum
- **THEN** the query answers 503 with the Venue-unavailable error code, as the pair cannot be exchanged now

### Requirement: Estimate for an amount sent
For an amount on the send side, the Estimate SHALL be the amount times the Venue's price, less the Venue fee rate and the Margin rate of it, less the network fee, rounded down to the receive Asset's decimals. The answer SHALL carry the send amount as entered, the Estimate, and the pair's minimum and maximum.

#### Scenario: Estimate on the send side
- **WHEN** a Guest asks for an Estimate of sending 0.5 BTC for ETH with the quote and Margin of the limits scenario
- **THEN** the answer is a send amount of 0.5 BTC, a receive amount of 9.93905 ETH, a minimum of 0.00010061 BTC and a maximum of 100 BTC

#### Scenario: Estimate rounded down
- **WHEN** the computed receive amount has more decimal places than the receive Asset allows
- **THEN** the receive amount is rounded down to the receive Asset's decimals, so it never promises more than the price gives

### Requirement: Send amount for an amount to receive
For an amount on the receive side, exchange-service SHALL answer the send amount whose Estimate is at least that amount: the amount plus the network fee, divided by the Venue's price less the Venue fee rate and the Margin rate, rounded up to the send Asset's decimals. The answer SHALL carry the receive amount as entered, that send amount, and the pair's minimum and maximum.

#### Scenario: Estimate on the receive side
- **WHEN** a Guest asks how much BTC to send to receive 10 ETH, with the quote and Margin of the limits scenario
- **THEN** the answer is a receive amount of 10 ETH and a send amount of 0.50306588 BTC

#### Scenario: Receive side round trip
- **WHEN** a Guest asks how much BTC to send to receive 9.93905 ETH, with the quote and Margin of the limits scenario
- **THEN** the send amount is 0.5 BTC

### Requirement: No fee or Margin line
Every amount in a guest answer SHALL be a crypto amount: a decimal string with its Asset, never binary floating point (ADR-0013). No guest answer SHALL carry a fee, a fee rate, the Margin or the Venue's price.

#### Scenario: Estimate fields
- **WHEN** a Guest gets an Estimate
- **THEN** the answer holds only the pair, the side the amount was entered on, the send amount, the receive amount, the minimum and the maximum, each amount with its value as a plain decimal string and its Asset

### Requirement: Margin is configuration
The Margin SHALL be a configured fraction of the traded amount, at least 0 and below 1, with no default: exchange-service SHALL refuse to start without it or with a value outside that range.

#### Scenario: Margin missing
- **WHEN** exchange-service starts with no Margin configured
- **THEN** it fails to start

#### Scenario: Margin out of range
- **WHEN** exchange-service starts with a Margin of 1 or more, or below 0
- **THEN** it fails to start

### Requirement: Amounts outside the limits are refused
An amount whose send amount, entered or computed, is below the pair's minimum or above its maximum SHALL be refused with 400 and a `CSW-EXC-NNNN` code for each case, whose message names the limit with its Asset. No Estimate SHALL be returned.

#### Scenario: Below the minimum on the send side
- **WHEN** a Guest asks for an Estimate of sending 0.0001 BTC for ETH with the quote and Margin of the limits scenario
- **THEN** the query answers 400 with the below-minimum code and a message naming 0.00010061 BTC

#### Scenario: Above the maximum on the send side
- **WHEN** a Guest asks for an Estimate of sending 100.00000001 BTC for ETH with the quote of the limits scenario
- **THEN** the query answers 400 with the above-maximum code and a message naming 100 BTC

#### Scenario: Above the maximum on the receive side
- **WHEN** a Guest asks how much BTC to send to receive 2000 ETH with the quote of the limits scenario, which needs more than 100 BTC
- **THEN** the query answers 400 with the above-maximum code

### Requirement: Amounts are checked against their Asset
The amount SHALL be a positive plain decimal: digits with at most one decimal point, no sign, exponent, spaces or grouping. An amount that is not SHALL be refused with 400 and the invalid-amount code. An amount with more decimal places than the Asset of its side allows, not counting trailing zeros, SHALL be refused with 400 and the too-many-decimals code. No venue-service call SHALL be made for either.

#### Scenario: Too many decimals
- **WHEN** a Guest asks for an Estimate of sending 0.123456789 BTC
- **THEN** the query answers 400 with the too-many-decimals code, naming 8 decimals for BTC, and venue-service is not called

#### Scenario: Too many decimals on the receive side
- **WHEN** a Guest asks how much ETH to send to receive 1.0000001 USDT
- **THEN** the query answers 400 with the too-many-decimals code, naming 6 decimals for USDT

#### Scenario: Trailing zeros past the decimals
- **WHEN** a Guest asks for an Estimate of sending 0.5000000000 BTC
- **THEN** the amount is taken as 0.5 BTC and an Estimate is returned

#### Scenario: Not a positive plain decimal
- **WHEN** a Guest asks for an Estimate with an amount of `0`, `-1`, `abc`, `1e-3`, `1,5`, `.5`, `1.` or an empty value
- **THEN** the query answers 400 with the invalid-amount code and venue-service is not called

### Requirement: Pair and side are checked
A pair with the same Asset on both sides and an Asset outside the four SHALL each be refused with 400 and its own `CSW-EXC-NNNN` code; a side other than send or receive and a missing parameter SHALL be refused with 400 and the invalid-request code. None SHALL call venue-service.

#### Scenario: Same Asset on both sides
- **WHEN** a Guest asks for the limits or an Estimate of ETH to ETH
- **THEN** the query answers 400 with the unsupported-pair code and venue-service is not called

#### Scenario: Unknown Asset
- **WHEN** a Guest names an Asset outside BTC, ETH, USDT and USDC
- **THEN** the query answers 400 with the unknown-Asset code and venue-service is not called

#### Scenario: Missing parameter
- **WHEN** a Guest asks for an Estimate without the amount or the side
- **THEN** the query answers 400 with the invalid-request code

#### Scenario: Unknown side
- **WHEN** a Guest asks for an Estimate with a side other than SEND or RECEIVE
- **THEN** the query answers 400 with the invalid-request code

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

### Requirement: Only the guest routes are public
exchange-service SHALL admit without a credential only `/v1/guest/**` (ADR-0012) and `/internal/v1/**` (ADR-0017), serve no route under `/internal/v1/` yet, and refuse every other path on its application port with 401 and the not-admitted code, the actuator and `/webhooks/**` included. The actuator SHALL answer only on the management port (ADR-0018). A test SHALL pin the mapped routes.

#### Scenario: Routes are pinned
- **WHEN** the route-pin test lists every route exchange-service's own controllers map
- **THEN** they are exactly `GET /v1/guest/assets`, `GET /v1/guest/pairs`, `GET /v1/guest/limits` and `GET /v1/guest/estimates`

#### Scenario: Guest route without a credential
- **WHEN** a Guest calls a guest route with no `Authorization` header
- **THEN** it is answered

#### Scenario: Any other path
- **WHEN** a caller calls a path outside `/v1/guest/**` and `/internal/v1/**` on the application port, such as `/v1/estimates`, `/webhooks/bitgo/transfers`, `/actuator/health` or `/`
- **THEN** the call is refused with 401 and the not-admitted code, and venue-service is not called

#### Scenario: Probes on the management port
- **WHEN** a probe or the scraper calls `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` or `/actuator/prometheus` on the management port
- **THEN** it is answered with 200

### Requirement: The OpenAPI document is generated and checked
The OpenAPI document of the guest routes SHALL be generated from the routes the service maps and committed in the repository. `make check` SHALL fail when the committed document differs from the generated one, and say how to update it.

#### Scenario: Document up to date
- **WHEN** `make check` runs and the committed document matches the generated one
- **THEN** the drift check passes

#### Scenario: Document out of date
- **WHEN** a guest route, parameter or response field changes and the committed document is not regenerated
- **THEN** `make check` fails, naming the committed file and the generated file to copy over it

#### Scenario: Document covers only the guest routes
- **WHEN** the document is generated
- **THEN** it lists the four guest routes and no other path, and carries no server address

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

### Requirement: Another crypto-swap service is answered as a vendor
Wherever exchange-service calls another crypto-swap service synchronously, a callee that cannot be reached, times out or answers 5xx SHALL give a 503 with an exchange-service `CSW-EXC-NNNN` code the caller may retry, and a callee's 4xx SHALL give a sanitised 500, logged at ERROR, never a 400 (ADR-0019). No body SHALL name the callee or carry its text. venue-service's quote is the only such call today.

#### Scenario: A failing callee
- **WHEN** a guest route needs an answer from another crypto-swap service and that service cannot be reached, times out or answers 5xx
- **THEN** the route answers 503 with an exchange-service code the caller may retry, and the body names no service

#### Scenario: A refusing callee
- **WHEN** a guest route needs an answer from another crypto-swap service and that service answers 4xx
- **THEN** the route answers 500 with the internal-error code and the reason phrase, logged at ERROR, never a 400
