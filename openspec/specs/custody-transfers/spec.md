# custody-transfers Specification

## Purpose

custody-service moves coins out of custody when exchange-service asks, through the custody vendor (ADR-0004), sending each request once and reporting one result for it; it also tells what a transfer would cost in network fees before it is asked.

## Requirements

### Requirement: Transfer requests are consumed from Kafka
custody-service SHALL consume transfer requests from its transfer request topic (ADR-0014). A request carries an idempotent reference, the purpose, the Asset, the amount, and, by purpose, the Exchange ID, the destination address, and the vendor's transfer ID and Deposit Address of the deposit to return.

#### Scenario: Sweep to the Venue
- **WHEN** a request to sweep 0.5 ETH for an Exchange to a Venue funding address arrives
- **THEN** the custody vendor is asked to send 0.5 ETH from the ETH wallet to that address

#### Scenario: Refund to a Guest
- **WHEN** a request to refund 0.01 BTC for an Exchange to a Refund Address arrives
- **THEN** the custody vendor is asked to send 0.01 BTC from the BTC wallet to that address

#### Scenario: Move to the holding wallet
- **WHEN** a request to move 100 USDT for an Exchange to the holding wallet arrives, with no destination address
- **THEN** the custody vendor is asked to send 100 USDT from the Ethereum wallet to the holding wallet's address configured for USDT

#### Scenario: Refund out of the holding wallet
- **WHEN** a request to refund 100 USDT for an Exchange out of the holding wallet to a Refund Address arrives
- **THEN** the custody vendor is asked to send 100 USDT from the holding wallet to that address

#### Scenario: Request that breaks the contract
- **WHEN** a request lacks a field its purpose needs, carries one its purpose forbids (a destination for a move to the holding wallet), or has an amount that is not positive or has more decimal places than its Asset
- **THEN** it is dead-lettered at once, nothing is recorded and the vendor is not called

### Requirement: A request is recorded before it is sent and sent once
custody-service SHALL record each request under its idempotent reference before asking the vendor to send, and SHALL give the vendor a dedupe key that is the same on every attempt for that request, so a redelivered or retried request is never sent twice.

#### Scenario: Redelivered after it finished
- **WHEN** a request that already has a result is delivered again
- **THEN** the vendor is not called and no second result is published

#### Scenario: Redelivered while in flight
- **WHEN** a request whose send was not confirmed (the process stopped, or the vendor did not answer) is delivered again
- **THEN** custody-service first asks the vendor for a transfer with that request's dedupe key; when there is one, the result is published from it and nothing is sent

#### Scenario: Retried after the vendor had not sent
- **WHEN** a redelivered request in flight finds no transfer at the vendor under its dedupe key
- **THEN** it is sent once with the same dedupe key as before

#### Scenario: Reference reused for another transfer
- **WHEN** a request arrives with the idempotent reference of an earlier request but a different purpose, Exchange, Asset, amount or destination
- **THEN** it is dead-lettered, the vendor is not called and nothing is published

### Requirement: Each request has one result
custody-service SHALL publish exactly one result, completed or failed, for each recorded request once it settles; a request still in flight has none. A completed result SHALL carry the vendor's transfer ID, the transaction hash and the network fee paid, in the Asset the fee is paid in. A failed result SHALL carry the reason.

#### Scenario: Vendor sends
- **WHEN** the vendor accepts the send and answers with its transfer ID, the transaction hash and the fee
- **THEN** a completed result is published with the reference, the purpose, the Asset, the amount, the destination, the vendor's transfer ID, the hash and the fee

#### Scenario: Fee of an ERC-20 transfer
- **WHEN** a USDT transfer completes and the vendor reports its fee in wei
- **THEN** the result's network fee is in ETH

#### Scenario: Vendor refuses
- **WHEN** the vendor refuses the send with a 4xx other than 429 or 418 (for example insufficient funds)
- **THEN** a failed result is published with the reason and the request is not sent again

#### Scenario: Vendor refuses a send an earlier attempt may have made
- **WHEN** the vendor refuses the send of a request whose earlier attempt went unconfirmed, and has no transfer under its dedupe key
- **THEN** no failed result is published: the request stays in flight, is tried again within the bounded attempts and is then dead-lettered for an operator

#### Scenario: Destination address is not valid
- **WHEN** a request's destination is not a valid address for its Asset's network
- **THEN** a failed result is published and the vendor is not asked to send

#### Scenario: Vendor unavailable
- **WHEN** the vendor times out, cannot be reached, answers 5xx or limits us (429, 418), or answers without a transaction hash
- **THEN** no result is published, the request stays in flight and is tried again within the consumer's bounded attempts, after which it is dead-lettered and alerted on (ADR-0019)

### Requirement: One deposit can be returned by its vendor transfer ID
A request to return one deposit SHALL name the deposit by the vendor's transfer ID and its Deposit Address, and SHALL work for a deposit no Exchange holds. custody-service SHALL send it only when it has recorded that deposit, in the request's Asset, for the request's Exchange (or none), with an amount no larger than the deposit, and no other return of it has been sent or is in flight.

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

### Requirement: Results go through the outbox, keyed by the Exchange
custody-service SHALL write each result through its outbox in the same commit as the transfer's change, keyed by the Exchange ID, or by the Deposit Address for a return with no Exchange (ADR-0014), and send it to the transfer result topic after commit.

#### Scenario: Result published
- **WHEN** a transfer completes
- **THEN** a record keyed by its Exchange ID with the result's fields arrives on the transfer result topic

### Requirement: Consumed topics have bounded retries and a dead-letter topic
Each topic custody-service consumes SHALL be retried a bounded number of times on a transient failure, and a record that cannot be processed SHALL go to that topic's dead-letter topic, where each record is logged at ERROR and counted on `messaging.dlq.messages` tagged with the original topic, the metric the alert watches.

#### Scenario: Unreadable record
- **WHEN** a record on the transfer request topic is not JSON
- **THEN** it reaches the dead-letter topic without retries and `messaging.dlq.messages` counts it

#### Scenario: Vendor stays unavailable
- **WHEN** the vendor answers 503 to every attempt of a request
- **THEN** the request is tried the bounded number of times, then dead-lettered and counted

### Requirement: The network fee of a transfer can be estimated
custody-service SHALL answer on an internal route (`/internal/v1/**`, ADR-0017) the custody vendor's current network fee estimate for one transfer of an Asset, with the Asset the fee is paid in.

#### Scenario: Estimate for BTC
- **WHEN** the fee estimate for BTC is asked and the vendor's rate is 20000 satoshi per kB, with an estimate size of 250 bytes
- **THEN** the answer is a fee of 0.00005 in BTC

#### Scenario: Estimate for an ERC-20 Asset
- **WHEN** the fee estimate for USDC is asked
- **THEN** the answer's fee is in ETH, from the vendor's gas price times the gas configured for USDC

#### Scenario: Unknown Asset
- **WHEN** the fee estimate of an Asset that is not supported is asked
- **THEN** it is refused with 400 and error code `CSW-CUS-0001`

#### Scenario: Vendor unavailable
- **WHEN** the vendor times out, cannot be reached or answers 5xx while the estimate is asked
- **THEN** it is answered 503 with error code `CSW-CUS-0006` (ADR-0019)

#### Scenario: Vendor refuses or breaks the estimate
- **WHEN** the vendor answers the estimate with another 4xx, or without the rate the Asset's network needs
- **THEN** it is answered with a sanitised 500 and error code `CSW-CUS-0004`

### Requirement: Business tests drive transfers through Kafka
Transfers SHALL be covered by business tests that publish requests to the transfer request topic, stub the custody vendor with WireMock, and assert on the vendor calls made and the results published.

#### Scenario: Transfer flows end to end
- **WHEN** the business tests publish a sweep, a refund, a move to and a refund out of the holding wallet, a return of a deposit no Exchange holds, a redelivered request and a refused send
- **THEN** each produces the vendor calls and the result the scenarios above describe, and the redelivered request is sent once

### Requirement: Transfer and release contracts live in the -api module
The transfer request, the transfer result and the Deposit Address release request SHALL be contracts in `custody-service-api`, each on a topic whose name carries its version, and SHALL be checked for binary compatibility by japicmp against the published baseline (ADR-0014).

#### Scenario: Contracts compiled against by both sides
- **WHEN** exchange-service depends on `custody-service-api`
- **THEN** it finds the three contracts and the names of their topics there, and `make check` runs japicmp on the module
