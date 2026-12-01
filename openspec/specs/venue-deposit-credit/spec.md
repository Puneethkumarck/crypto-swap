# venue-deposit-credit Specification

## Purpose

Tells exchange-service when the Venue has credited a deposit swept to it: venue-service records a watch for each request, asks the Venue's deposit history until the credit comes, however late, and reports it through its outbox (ADR-0002, ADR-0021).

## Requirements

### Requirement: A watch request starts one watch
venue-service SHALL consume `WatchDepositCommand` from the topic `${prefix}venue-watch-deposit-commands`, each carrying the Exchange ID, an idempotent reference, the Asset and the hash of the transaction that swept the deposit to the Venue. For a reference it has not seen, venue-service SHALL record an open watch for that transaction and Asset, owned by that Exchange, and acknowledge the record only after the watch is committed. A reference it has seen with the same Exchange ID, Asset and transaction hash SHALL change nothing and start no second watch, whether the first watch is still open or already credited (ADR-0011, ADR-0014).

#### Scenario: New request
- **WHEN** venue-service consumes a valid `WatchDepositCommand` with a reference it has not seen
- **THEN** one open watch is recorded for that Exchange, Asset and transaction hash, and no event is published yet

#### Scenario: Redelivered request while watching
- **WHEN** the same `WatchDepositCommand` is delivered again while its watch is open
- **THEN** there is still exactly one watch for that reference, and the Venue is asked about the transaction once per poll, not once per delivery

#### Scenario: Redelivered request after the credit
- **WHEN** the same `WatchDepositCommand` is delivered again after its deposit was reported credited
- **THEN** no second watch is started and no second `DepositCreditedEvent` is published

#### Scenario: Same reference, different deposit
- **WHEN** a `WatchDepositCommand` arrives with a reference already used for another Exchange, Asset or transaction hash
- **THEN** nothing changes and the record goes to the dead-letter topic without retries

### Requirement: A credited deposit is reported when it happens
venue-service SHALL ask the Venue's deposit history about every open watch at a fixed delay (30 s by default), one replica at a time. A watch SHALL close as credited when the Venue lists the watch's transaction for the watch's coin and network and every such entry is credited (Binance status 1, success, or 6, credited but cannot withdraw). It SHALL then publish `DepositCreditedEvent` with the watch's public ID, the Exchange ID, the reference, the Asset, the transaction hash, the credited amount in the Asset (the sum of those entries) and the time venue-service saw the credit. A watch SHALL have no deadline: a deposit the Venue credits hours or days after the request SHALL be reported when it is credited. The Binance status codes and network names are unverified until the vendor sandbox check (#47).

#### Scenario: Credit on the first poll
- **WHEN** a watch is open and the Venue already lists its transaction as credited
- **THEN** the next poll closes the watch and publishes one `DepositCreditedEvent` with the credited amount

#### Scenario: Late credit
- **WHEN** the Venue does not list the transaction at first, then lists it as pending (status 0) for several polls, then as credited
- **THEN** no event is published while it is absent or pending, and exactly one `DepositCreditedEvent` is published on the poll that finds it credited

#### Scenario: Another coin or network
- **WHEN** the Venue lists the transaction hash only for another coin or another network than the watch's Asset
- **THEN** the watch stays open and no event is published

#### Scenario: Matching hashes regardless of case
- **WHEN** the watch's transaction hash and the Venue's `txId` differ only in letter case
- **THEN** they are treated as the same transaction

#### Scenario: Asked within the Venue's history window
- **WHEN** venue-service asks the Venue's deposit history about a watch
- **THEN** the signed request names the transaction hash and the coin, and a time window that starts a week before the watch was requested and spans less than 90 days

#### Scenario: Venue unavailable during a poll
- **WHEN** the Venue is unavailable, rate-limits us or refuses our credentials while a watch is open
- **THEN** the watch stays open with no failure counted against it, the poll asks about no further watch, and the watches are asked about again on the next poll

#### Scenario: Watches that never credit do not starve the others
- **WHEN** more watches are open than one poll asks about, and the oldest never credit
- **THEN** each poll takes the next page of open watches after the last one asked about, so every open watch is asked about in turn

#### Scenario: A credited entry with no amount
- **WHEN** the Venue lists the watch's transaction as credited but gives no amount
- **THEN** no event is published, the failure is counted against that watch only, and the poll goes on to the next watch

#### Scenario: A credit that cannot be an amount of the Asset
- **WHEN** the Venue reports a credited amount for the watch that is not positive or has more decimal places than the Asset allows
- **THEN** no event is published and the failure is counted against the watch; after the configured number of such failures (5 by default) the watch is marked failed, logged at ERROR, and no longer polled, and marking it failed publishes nothing (ADR-0021)

### Requirement: The deposit watch is the standard aggregate
A deposit watch SHALL be the Architecture standard's aggregate (ADR-0020): an internal ID and a public ID, both made in the domain; changes only through named transitions that return the changed watch with the event to publish, if any; a static state machine that allows exactly WATCHING to CREDITED and WATCHING to FAILED and throws its own exception for any other; an append-only status history with the time, actor and reason of each change; and a map from each internal status to exactly one external status (ADR-0011).

#### Scenario: Allowed transitions
- **WHEN** the watch's state machine is asked for its transitions
- **THEN** it allows exactly WATCHING to CREDITED and WATCHING to FAILED

#### Scenario: Undeclared transition
- **WHEN** a credited or failed watch is credited again or counted as failed again
- **THEN** `DepositWatchStateMachineException` is thrown and nothing changes

#### Scenario: History kept
- **WHEN** a watch is opened and later closed
- **THEN** its stored status history holds WATCHING then the closing status, each with its time and the system as actor, and a failure counted below the limit adds no entry

#### Scenario: External status
- **WHEN** a watch's status is shown outside venue-service
- **THEN** WATCHING shows as PROCESSING, CREDITED as COMPLETED and FAILED as FAILED

### Requirement: Results leave through the outbox, keyed by the Exchange ID
venue-service SHALL write `DepositCreditedEvent` to its outbox in the same transaction that closes the watch, and send it to the topic `${prefix}venue-deposit-watch-status-notifications` only after that transaction commits, with the Exchange ID as the Kafka record key. Business code SHALL never send to the broker itself. A send that keeps failing SHALL be retried with backoff and then counted and logged at ERROR (Architecture standard, ADR-0014).

#### Scenario: Event keyed by the Exchange ID
- **WHEN** a watch for Exchange `X` is reported credited
- **THEN** the record on the result topic has the key `X` and a body naming Exchange `X`

#### Scenario: Watch and event commit together
- **WHEN** the transaction that closes a watch rolls back
- **THEN** the watch stays open and no outbox record for it remains

### Requirement: Bounded retries and a dead-letter topic that raises an alert
The consumer SHALL try a record at most three times in all when processing fails with a transient fault, then move it to `${prefix}venue-watch-deposit-commands-dlq`. A record that can never succeed (an unreadable body, a missing or invalid field, a reference reused for another deposit) SHALL go to the dead-letter topic at once and be logged at ERROR. venue-service SHALL count every record that reaches the dead-letter topic on the counter `messaging.dlq.messages`, tagged `queue` with the topic it came from, so the alert on dead letters can fire.

#### Scenario: Invalid command
- **WHEN** a `WatchDepositCommand` arrives without a transaction hash, with one that is not 64 hexadecimal digits (after `0x` on Ethereum), or with a body that is not JSON
- **THEN** no watch is recorded and the record is on the dead-letter topic after a single attempt

#### Scenario: Transient failure
- **WHEN** recording the watch fails with a transient fault (a lost race on the reference, a database that cannot be reached, a lock timeout) on every attempt
- **THEN** the consumer tries it three times in all and then moves it to the dead-letter topic

#### Scenario: Dead letters on the counter
- **WHEN** a record has been moved to the dead-letter topic
- **THEN** `messaging.dlq.messages` for the commands topic counts at least one on the management port's `/actuator/prometheus`

### Requirement: Contracts are versioned in the -api module
`WatchDepositCommand`, `DepositCreditedEvent` and the topic names SHALL live in `venue-service-api`, so exchange-service publishes the command and reads the event with the same types venue-service uses. They SHALL change only by adding optional fields, with a new type for a breaking change, and japicmp SHALL check them against the published baseline (ADR-0014).

#### Scenario: Contracts in the api module
- **WHEN** `venue-service-api` is built
- **THEN** it contains `WatchDepositCommand`, `DepositCreditedEvent` and the topic names, and depends on no venue-service domain class

#### Scenario: Compatibility gate
- **WHEN** `make check` runs with a published baseline named for `venue-service-api`
- **THEN** a binary-incompatible change to either contract fails the build

### Requirement: The Binance stub can play a late credit
venue-service's test fixtures SHALL stub Binance's deposit-address and deposit-history endpoints as signed requests shaped like Binance's documented answers, and SHALL let a test script the deposit history of a transaction as a sequence of answers, each held for a number of polls, so a business test can show a credit that arrives after several polls.

#### Scenario: Scripted late credit
- **WHEN** a business test scripts a transaction as absent for one poll, pending for two, then credited
- **THEN** the stub answers venue-service's polls in that order and keeps answering credited afterwards
