## ADDED Requirements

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
