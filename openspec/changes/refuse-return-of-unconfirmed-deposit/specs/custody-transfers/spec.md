## MODIFIED Requirements

### Requirement: One deposit can be returned by its vendor transfer ID
A request to return one deposit SHALL name the deposit by the vendor's transfer ID and its Deposit Address, and SHALL work for a deposit no Exchange holds. custody-service SHALL send it only when it has recorded that deposit, in the request's Asset, for the request's Exchange (or none), the deposit is not dropped and has at least the confirmations its Asset requires (`application.deposit-confirmations`), the amount is no larger than the deposit, and no other return of it has been sent or is in flight.

#### Scenario: Deposit no Exchange holds
- **WHEN** a request with no Exchange ID asks to return 0.4 ETH of a recorded 0.5 ETH deposit that no Exchange held, to an address
- **THEN** the vendor is asked to send 0.4 ETH to that address, and the result is keyed by the Deposit Address

#### Scenario: Deposit of an Exchange
- **WHEN** a request for an Exchange asks to return a recorded deposit that Exchange held
- **THEN** it is sent, and the result is keyed by the Exchange ID

#### Scenario: Unknown or mismatched deposit
- **WHEN** a return names a transfer ID and Deposit Address custody-service has not recorded, a deposit of another Asset or another Exchange, or more than the deposit's amount
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Deposit returned already
- **WHEN** a return, under a new reference, names a deposit that another return has sent or is sending, including one checked at the same moment (a unique index lets one return at a time hold a deposit)
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Dropped deposit
- **WHEN** a return names a recorded deposit that the chain has since dropped (status `DROPPED`)
- **THEN** a failed result is published with the reason "The deposit was dropped from the chain", the deposit is not held, and the vendor is not asked to send

#### Scenario: Deposit not yet confirmed
- **WHEN** a return names a recorded 0.5 ETH deposit with 11 confirmations, and ETH requires 12
- **THEN** a failed result is published with the reason "The deposit has 11 of the 12 confirmations ETH requires", the deposit is not held, and the vendor is not asked to send

#### Scenario: Deposit just confirmed
- **WHEN** a return names a recorded deposit with exactly the confirmations its Asset requires
- **THEN** it is sent
