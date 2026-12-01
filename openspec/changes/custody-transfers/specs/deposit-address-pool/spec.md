## ADDED Requirements

### Requirement: A Deposit Address can be released back to the pool
custody-service SHALL consume Deposit Address release requests, each naming an Exchange ID, from its release request topic (ADR-0014). The address the Exchange holds SHALL return to the pool, free for the next assignment of its Asset, and SHALL no longer name the Exchange. A release publishes no event.

#### Scenario: Release of a held address
- **WHEN** a release request arrives for an Exchange that holds an ETH Deposit Address
- **THEN** the address no longer names that Exchange, the ETH pool's remaining size rises by one, and the next ETH assignment receives that address without asking the custody vendor

#### Scenario: Released twice
- **WHEN** the same release request is delivered twice
- **THEN** the second delivery changes nothing

#### Scenario: Address assigned again since the release
- **WHEN** a release request for an Exchange is redelivered after its address was assigned to another Exchange
- **THEN** the other Exchange keeps the address

#### Scenario: Exchange holds no address
- **WHEN** a release request names an Exchange that holds no Deposit Address, or only a reservation still waiting for its address
- **THEN** nothing changes

#### Scenario: Request that breaks the contract
- **WHEN** a release request has no Exchange ID, or is not JSON
- **THEN** it is dead-lettered and counted on `messaging.dlq.messages`
