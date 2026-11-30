# Spec Delta

## Purpose

Gives each Exchange the Deposit Address its Guest sends coins to, from a bounded pool per Asset held at the custody vendor, so the same Exchange always gets the same address and the number of addresses stays bounded.

## ADDED Requirements

### Requirement: Assign a Deposit Address to an Exchange
custody-service SHALL assign a Deposit Address for an Asset to an Exchange on an internal route, keyed by the Exchange ID, and answer with the Exchange ID, the Asset and the address.

#### Scenario: First assignment
- **WHEN** an Exchange ID with no Deposit Address asks for one in ETH and the ETH pool has room
- **THEN** custody-service answers with a Deposit Address for ETH

#### Scenario: Pool has a free address
- **WHEN** the ETH pool holds an address that no Exchange holds
- **THEN** that address is assigned and the custody vendor is not asked for a new one

#### Scenario: Pool must grow
- **WHEN** the ETH pool holds no free address and has issued fewer addresses than its capacity
- **THEN** custody-service asks the custody vendor, through the Wallet interface, for one new ETH address and assigns it

### Requirement: The Exchange ID is the idempotency key
Asking again for the same Exchange ID SHALL return the same Deposit Address and change nothing; asking for it with a different Asset SHALL be refused.

#### Scenario: Same Exchange ID twice
- **WHEN** the same Exchange ID asks for an ETH Deposit Address twice
- **THEN** both answers carry the same address, the pool's remaining size drops by one only, and the vendor is asked at most once

#### Scenario: Same Exchange ID, different Asset
- **WHEN** an Exchange ID that holds an ETH address asks for a BTC address
- **THEN** the request is refused with 422 and error code `CSW-CUS-0003`, and nothing changes

#### Scenario: Concurrent requests for one Exchange ID
- **WHEN** two requests for the same Exchange ID and Asset arrive at the same time
- **THEN** both answer with the same address and only one address is taken from the pool

#### Scenario: Concurrent requests for one Exchange ID with different Assets
- **WHEN** two requests for the same Exchange ID, one for ETH and one for BTC, arrive at the same time
- **THEN** one is answered with an address and the other is refused with 422 and error code `CSW-CUS-0003`, and the Exchange holds one address

### Requirement: The pool is bounded per Asset
Each Asset's pool SHALL hold at most its configured capacity of Deposit Addresses, issued and free together. The custody vendor SHALL be called with no transaction open and no lock held.

#### Scenario: Last address raced for
- **WHEN** two Exchanges ask for an address at the same time and the pool has room for one
- **THEN** one gets an address and the other is told the pool is empty

### Requirement: An empty pool is refused cleanly
When an Asset's pool has no free address and has reached its capacity, assignment SHALL be refused with 409 and error code `CSW-CUS-0002`, naming the Asset, and nothing SHALL change.

#### Scenario: Pool empty
- **WHEN** every address the BTC pool may hold is held by an Exchange and a new Exchange asks for a BTC address
- **THEN** the request is refused with 409, error code `CSW-CUS-0002`, and the vendor is not called

### Requirement: The pool's remaining size can be queried
custody-service SHALL report, on an internal route, an Asset's pool capacity and how many more Exchanges can be given an address now.

#### Scenario: Remaining size after assignments
- **WHEN** the USDT pool has capacity 3 and one Exchange holds a USDT address
- **THEN** the query for USDT answers capacity 3 and remaining 2

#### Scenario: Unknown Asset
- **WHEN** the pool of an Asset that is not supported is queried
- **THEN** the request is refused with 400 and error code `CSW-CUS-0001`

### Requirement: custody-service records each address's holder
custody-service SHALL record, for each Deposit Address it holds, the Asset, the Exchange that holds it and when it was assigned. A Deposit Address SHALL be held by at most one Exchange.

#### Scenario: Holder recorded
- **WHEN** a Deposit Address is assigned to an Exchange
- **THEN** custody-service's records show that address held by that Exchange ID, with the time of assignment from its clock

#### Scenario: Address unique across Assets
- **WHEN** the vendor returns an address that custody-service already holds for any Asset
- **THEN** it is not recorded a second time and the assignment fails with a sanitised 500

### Requirement: Business tests drive the pool through the client
The pool's main flows SHALL be covered by business tests that start custody-service on a random port, call it through `custody-service-client`, and stub the custody vendor with WireMock, running locally with no vendor credential.

#### Scenario: Assignment flow end to end
- **WHEN** the business tests assign addresses for several Exchanges until a pool is empty, repeat one Exchange ID, and query the remaining size
- **THEN** each answer matches the scenarios above and the vendor stub received exactly the expected address requests
