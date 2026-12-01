# venue-funding-address Specification

## Purpose

Gives exchange-service the Venue's funding address for an Asset, so a deposit can be swept to the Venue, without exchange-service reaching the Venue or its credentials itself.

## Requirements

### Requirement: Funding address for every supported Asset
venue-service SHALL answer, on `GET /internal/v1/funding-addresses?asset={asset}`, the Venue's deposit address for any of BTC, ETH, USDT (ERC-20) and USDC (ERC-20), on the Asset's own network, so exchange-service knows where on the Venue to sweep that Asset (ADR-0002). The answer SHALL carry the Asset and the address, and SHALL come from the Venue at the time of the query, never from a default.

#### Scenario: Address for each Asset
- **WHEN** a caller asks for the funding address of each of the four Assets while the Venue is available
- **THEN** each answer carries the Asset asked for and the address the Venue gives for that coin on the Asset's network (Bitcoin for BTC, Ethereum for ETH, USDT and USDC)

#### Scenario: Asked on the Asset's network
- **WHEN** venue-service asks the Venue for the deposit address of USDT
- **THEN** the signed request names the coin `USDT` and the network `ETH`, so the address is never the one of another network the Venue lists for that coin

#### Scenario: Unknown Asset
- **WHEN** a caller asks for the funding address of an Asset outside the four supported Assets
- **THEN** the query is refused with a `CSW-VEN-NNNN` error code and no Venue call is made

### Requirement: An unusable funding address is never returned
venue-service SHALL answer 503 with the Venue-unavailable error code (ADR-0019) when the Venue gives no address, gives one for another coin, or gives one that needs a memo or tag (none of the supported Assets uses one, so such an address could not receive a sweep). A Venue that is down, slow, rate-limits us or answers 5xx SHALL give 503 after the read retries; a Venue 4xx caused by our configuration SHALL give a sanitised 500. The query SHALL answer within a budget (10 s by default) shorter than `venue-service-client`'s read timeout.

#### Scenario: Venue gives a tag
- **WHEN** the Venue's answer carries a non-empty `tag`
- **THEN** the query answers 503 with the Venue-unavailable error code and no address

#### Scenario: Venue gives no address or another coin's
- **WHEN** the Venue's answer has an empty address, or names a coin other than the one asked for
- **THEN** the query answers 503 with the Venue-unavailable error code and no address

#### Scenario: Venue answers 5xx
- **WHEN** the Venue answers the deposit-address request with a 5xx status every time
- **THEN** venue-service tries it three times in all and the query answers 503 with the Venue-unavailable error code

#### Scenario: Venue refuses our credentials
- **WHEN** the Venue answers the deposit-address request with 401
- **THEN** the query answers a sanitised 500 whose body names no vendor

#### Scenario: Venue slower than the budget
- **WHEN** the Venue's answers, each within its own timeout, together take longer than the funding-address budget
- **THEN** the query answers 503 with the Venue-unavailable error code at the budget, before the client's read timeout

### Requirement: The funding-address query is a pinned internal route
The funding-address route SHALL be in venue-service's pinned list of internal routes, admitted with no credential (ADR-0017), and `venue-service-client` SHALL offer it as `fundingAddress(Asset)`, raising `VenueUnavailableException` on the Venue-unavailable 503 and `VenueServiceException` on any other failure or an incomplete answer.

#### Scenario: Route is pinned
- **WHEN** the route-pin test lists every path venue-service maps
- **THEN** `/internal/v1/funding-addresses` is in the pinned internal list beside `/internal/v1/quotes`

#### Scenario: Address through the client
- **WHEN** a caller uses `venue-service-client` to ask for the funding address of ETH while the Venue is available
- **THEN** it receives the Asset and the address, and the request carried no `Authorization` header

#### Scenario: Unavailable Venue through the client
- **WHEN** a caller uses the client to ask for a funding address while the Venue is unavailable
- **THEN** the client raises `VenueUnavailableException` and returns no address

#### Scenario: Incomplete answer through the client
- **WHEN** venue-service, or anything in front of it, answers the client with a 200 whose body lacks the Asset or the address
- **THEN** the client raises `VenueServiceException` and returns no address
