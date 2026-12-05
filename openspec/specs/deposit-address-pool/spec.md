# deposit-address-pool Specification

## Purpose

Gives each Exchange the Deposit Address its Guest sends coins to, from a bounded pool per Asset held at the custody vendor, so the same Exchange always gets the same address and the number of addresses stays bounded.

## Requirements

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
- **THEN** both answer with the same address, only one slot is taken from the pool, and the custody vendor is asked once

#### Scenario: Concurrent requests for one Exchange ID with different Assets
- **WHEN** two requests for the same Exchange ID, one for ETH and one for BTC, arrive at the same time
- **THEN** one is answered with an address and the other is refused with 422 and error code `CSW-CUS-0003`, the Exchange holds one address, and the custody vendor is asked once

### Requirement: The pool is bounded per Asset, at the vendor too
Each Asset's pool SHALL hold at most its configured capacity of slots, reserved, free and held together. Before asking the custody vendor for an address, custody-service SHALL commit a reservation of a slot for the Exchange, and SHALL fill the address into that slot afterwards, so that every address it asks the vendor for has a slot (ADR-0004). The custody vendor SHALL be called with no transaction open and no lock held.

#### Scenario: Last address raced for
- **WHEN** two Exchanges ask for an address at the same time and the pool has room for one
- **THEN** one gets an address, the other is told the pool is empty, and the custody vendor is asked once

#### Scenario: Vendor fails
- **WHEN** the custody vendor fails while a slot is reserved for an Exchange
- **THEN** the reservation is released, so vendor failures, however many, leave the pool's capacity for later assignments

#### Scenario: Assignment rolled back
- **WHEN** the transaction that fills the issued address into its slot rolls back
- **THEN** the slot is released and the next assignment reuses it, without the pool growing past its capacity

#### Scenario: Abandoned reservation
- **WHEN** a reservation's claim has passed without its address being filled in (the request that made it died)
- **THEN** the next assignment for that Exchange, or for another Exchange of the Asset, reuses the slot instead of reserving another

#### Scenario: Assignment in progress
- **WHEN** a request for an Exchange finds that Exchange's reservation still claimed by another request
- **THEN** it waits, holding no transaction and no lock, and answers with the address the other request fills in, without asking the vendor itself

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
- **THEN** it is not recorded a second time, the assignment fails with a sanitised 500, and its slot is released

### Requirement: Business tests drive the pool through the client
The pool's main flows SHALL be covered by business tests that start custody-service on a random port, call it through `custody-service-client`, and stub the custody vendor with WireMock, running locally with no vendor credential.

#### Scenario: Assignment flow end to end
- **WHEN** the business tests assign addresses for several Exchanges until a pool is empty, repeat one Exchange ID, and query the remaining size
- **THEN** each answer matches the scenarios above and the vendor stub received exactly the expected address requests

### Requirement: A Deposit Address can be released back to the pool
custody-service SHALL consume Deposit Address release requests, each naming an Exchange ID, from its release request topic (ADR-0014). The address the Exchange holds SHALL return to the pool, free for the next assignment of its Asset, and SHALL no longer name the Exchange. A release publishes no event.

#### Scenario: Release of a held address
- **WHEN** a release request arrives for an Exchange that holds an ETH Deposit Address
- **THEN** the address no longer names that Exchange, the ETH pool's remaining size rises by one, and the next ETH assignment receives that address without asking the custody vendor

#### Scenario: Released twice
- **WHEN** the same release request is delivered twice
- **THEN** the second delivery changes nothing and nothing is dead-lettered

#### Scenario: Address assigned again since the release
- **WHEN** a release request for an Exchange is redelivered after its address was assigned to another Exchange
- **THEN** the other Exchange keeps the address and nothing is dead-lettered

#### Scenario: Exchange holds no address
- **WHEN** a release request names an Exchange that holds no Deposit Address, or only a reservation still waiting for its address
- **THEN** nothing changes

#### Scenario: Request that breaks the contract
- **WHEN** a release request has no Exchange ID, or is not JSON
- **THEN** it is dead-lettered and counted on `messaging.dlq.messages`

### Requirement: A pool below its configured level raises an alert
Each Asset's pool SHALL have a low level in configuration (`application.deposit-address-pool.low-level`, per Asset, 10 by default), from 0 to the pool's capacity; custody-service SHALL NOT start with a level outside that range or with an Asset missing. custody-service SHALL publish, per Asset (tag `asset`), the gauge `deposit.address.pool.remaining` with how many more Exchanges can be given an address now, and the gauge `deposit.address.pool.low`, 1 while that number is below the Asset's low level and 0 otherwise, each read from the database when it is scraped, so every instance reports the same. Each assignment that leaves the pool below its low level SHALL be logged at ERROR with the Exchange ID, the Asset, the remaining number and the level. A low level of 0 SHALL never alert. A failure to read the pool for the gauges SHALL NOT fail the scrape or an assignment.

#### Scenario: Pool falls below its level
- **WHEN** the ETH pool has capacity 3 and low level 2, and a second Exchange is given an ETH address, leaving 1
- **THEN** the assignment is logged at ERROR naming ETH, 1 remaining and level 2, and `deposit.address.pool.low` for ETH reads 1 and `deposit.address.pool.remaining` reads 1

#### Scenario: Pool at its level
- **WHEN** the ETH pool has capacity 3 and low level 2, and one Exchange holds an ETH address
- **THEN** no ERROR is logged and `deposit.address.pool.low` for ETH reads 0

#### Scenario: Pool back above its level
- **WHEN** the ETH pool was below its level and a released address leaves it at or above the level
- **THEN** `deposit.address.pool.low` for ETH reads 0

#### Scenario: Level zero
- **WHEN** the BTC pool's low level is 0 and its last address is assigned
- **THEN** no ERROR is logged for the level and `deposit.address.pool.low` for BTC reads 0

#### Scenario: Level outside its range
- **WHEN** custody-service starts with a low level above the Asset's capacity, below 0, or with no level for an Asset
- **THEN** it fails to start
