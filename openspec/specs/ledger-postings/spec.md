# ledger-postings Specification

## Purpose

TBD - created by archiving change ledger-postings-and-balances. Update Purpose after archive.

## Requirements

### Requirement: The Ledger has nine accounts
The Ledger SHALL hold exactly these accounts, each with a normal side:

| Account | Holds | Normal side |
| --- | --- | --- |
| `CUSTODY` | Coins at our Deposit Addresses with the custody vendor | debit |
| `VENUE` | Coins in our account on the Venue | debit |
| `HOLDING_WALLET` | Unclaimed funds moved to the holding wallet | debit |
| `NETWORK_FEES` | Network fees we paid | debit |
| `VENUE_FEES` | Venue fees we paid | debit |
| `MARGIN` | Our earnings | credit |
| `OWED_TO_GUESTS` | What we owe Guests: deposits in transit, refunds pending and unclaimed funds | credit |
| `OWED_TO_UNKNOWN_SENDERS` | What we owe the senders of deposits to addresses no Exchange holds, until they are returned | credit |
| `LOSSES` | Coins we lost, written off once an operator approved each entry (ADR-0031) | debit |

Every entry of a Posting SHALL name one of these accounts.

#### Scenario: Unknown account
- **WHEN** a Posting request names an account that is not in the list
- **THEN** the request is not posted and goes to the dead-letter topic

#### Scenario: Owed to unknown senders
- **WHEN** a Posting request debits `CUSTODY` 0.5 ETH and credits `OWED_TO_UNKNOWN_SENDERS` 0.5 ETH, and balances are read
- **THEN** it is posted, and `OWED_TO_UNKNOWN_SENDERS` in ETH is `0.500000000000000000`

#### Scenario: Loss written off
- **WHEN** a Posting request debits `LOSSES` 0.01 BTC and credits `CUSTODY` 0.01 BTC, and balances are read
- **THEN** it is posted, its result is published with outcome `POSTED`, and `LOSSES` in BTC is `0.01000000`

### Requirement: A Posting balances per Asset
A Posting SHALL carry an Exchange ID or, for a deposit no Exchange holds, a Deposit Address (or both), an idempotent reference, a description and two or more entries, each with an account, a side (debit or credit), an Asset and a positive amount. A Posting SHALL be accepted only when, for every Asset it names, its debits equal its credits, and every amount has no more decimal places than its Asset allows. Amounts of different Assets SHALL never be added together.

#### Scenario: Balanced Posting
- **WHEN** a Posting request debits `CUSTODY` 0.5 BTC and credits `OWED_TO_GUESTS` 0.5 BTC
- **THEN** it is posted

#### Scenario: Balanced across two Assets
- **WHEN** a Posting request debits `VENUE` 10 ETH, credits `VENUE` 0.5 BTC, credits `OWED_TO_GUESTS` 10 ETH and debits `OWED_TO_GUESTS` 0.5 BTC
- **THEN** it is posted, because each Asset balances on its own

#### Scenario: Unbalanced Posting
- **WHEN** a Posting request debits `CUSTODY` 0.5 BTC and credits `OWED_TO_GUESTS` 0.4 BTC
- **THEN** it is refused with the reason `UNBALANCED`, and no balance changes

#### Scenario: Balanced in total but not per Asset
- **WHEN** a Posting request debits `CUSTODY` 1 USDT and credits `OWED_TO_GUESTS` 1 USDC
- **THEN** it is refused with the reason `UNBALANCED`

#### Scenario: Too many decimal places
- **WHEN** a Posting request debits `CUSTODY` 0.000000001 BTC and credits `OWED_TO_GUESTS` 0.000000001 BTC
- **THEN** it is refused with the reason `AMOUNT_EXCEEDS_ASSET_DECIMALS`

#### Scenario: Posting with a Deposit Address and no Exchange
- **WHEN** a balanced Posting request carries a Deposit Address and no Exchange ID
- **THEN** it is posted with that Deposit Address and no Exchange ID

### Requirement: Random Postings balance per Asset
jqwik property tests SHALL show, over randomly generated entries, that a Posting is accepted exactly when its debits equal its credits for every Asset, and that after any sequence of accepted Postings the debits minus credits over all accounts is zero for every Asset.

#### Scenario: Property tests run in the build
- **WHEN** `make check` runs
- **THEN** the jqwik properties run with their generated cases, and a Posting rule that let an unbalanced Posting through would fail them

### Requirement: Posting requests are consumed from Kafka and each gets a result
ledger-service SHALL consume Posting requests from the topic `{prefix}ledger-posting-requests`, whose contract `PostingRequestedEvent` lives in `ledger-service-api` (ADR-0014). For each request it processes, it SHALL publish one `PostingProcessedEvent` to `{prefix}ledger-posting-results`, carrying the request's Exchange ID and Deposit Address (each when given), the reference and the outcome: `POSTED` with the Posting's ID, or `REFUSED` with the reason. A refused request SHALL be recorded with its reason.

#### Scenario: Posted request reports its Posting
- **WHEN** a balanced Posting request is published
- **THEN** one `PostingProcessedEvent` with outcome `POSTED`, the request's reference and the new Posting's ID is published, keyed by the Exchange ID

#### Scenario: Refused request reports its reason
- **WHEN** an unbalanced Posting request is published
- **THEN** one `PostingProcessedEvent` with outcome `REFUSED` and reason `UNBALANCED` is published, keyed by the Exchange ID

#### Scenario: Request with no Exchange reports by its Deposit Address
- **WHEN** a balanced Posting request with a Deposit Address and no Exchange ID is published
- **THEN** one `PostingProcessedEvent` with outcome `POSTED`, no Exchange ID and that Deposit Address is published, keyed by the Deposit Address

### Requirement: A redelivered request posts once
A Posting request's reference SHALL be unique across the Ledger. A request whose reference was already processed with the same content SHALL change nothing and publish nothing new, whether it was posted or refused. A request that reuses a reference with different content SHALL change nothing and go to the dead-letter topic.

#### Scenario: Redelivered balanced request
- **WHEN** the same balanced Posting request is delivered twice
- **THEN** one Posting exists for its reference, the balances moved once, and one result was published

#### Scenario: Redelivered refused request
- **WHEN** the same unbalanced Posting request is delivered twice
- **THEN** one refusal is recorded for its reference and one result was published

#### Scenario: Reference reused with different content
- **WHEN** a Posting request arrives with a reference already posted and different entries
- **THEN** no new Posting is made, no result is published, and the request is on the dead-letter topic

### Requirement: Results are written through the outbox
Every `PostingProcessedEvent` SHALL be written to a Namastack outbox in the same transaction as the Posting or refusal it reports, keyed by the Exchange ID or, when the request has none, by the Deposit Address (ADR-0014), and published to Kafka only after that transaction commits. No other code SHALL send to Kafka.

#### Scenario: Rolled-back Posting publishes nothing
- **WHEN** the transaction that records a Posting rolls back
- **THEN** no result is published for it

#### Scenario: Result key
- **WHEN** a result is published
- **THEN** its Kafka record key is the request's Exchange ID, or its Deposit Address when it has no Exchange ID

### Requirement: Failed requests are retried a bounded number of times, then dead-lettered
The Posting request consumer SHALL try a request that fails with a retryable fault at most three times, then move it to the dead-letter topic `{prefix}ledger-posting-requests-dlq`. A request that can never succeed (a payload that breaks the contract or a reused reference) SHALL go to the dead-letter topic without retry. Each record that reaches the dead-letter topic SHALL be logged at ERROR and counted on the metric `messaging.dlq.messages` (tag `queue`, as compliance-service names it), on which the alert is raised.

A request also breaks the contract when it has neither an Exchange ID nor a Deposit Address, its Deposit Address is blank or longer than 128 characters, its reference is longer than 128 characters, its description longer than 255, it has more than 100 entries, or an amount has more than 20 integer digits or 18 decimal places. A transient database fault (a lost connection, a deadlock, a lock timeout) SHALL be retried.

#### Scenario: Retryable fault
- **WHEN** processing a Posting request fails with a retryable fault on every try
- **THEN** it is tried three times and then is on the dead-letter topic

#### Scenario: Fault that can never succeed
- **WHEN** processing a Posting request fails with a fault that is not retryable
- **THEN** it is tried once and then is on the dead-letter topic

#### Scenario: Invalid payload
- **WHEN** a Posting request with neither an Exchange ID nor a Deposit Address, or with a single entry, is published
- **THEN** it is on the dead-letter topic, nothing is posted, no result is published, and `messaging.dlq.messages` has risen by one

#### Scenario: Unreadable payload
- **WHEN** a record that is not JSON is published to the requests topic
- **THEN** it is on the dead-letter topic and `messaging.dlq.messages` has risen by one

### Requirement: Contracts are versioned in the -api module
`PostingRequestedEvent`, `PostingProcessedEvent` and the query responses SHALL live in `ledger-service-api` and be checked by japicmp against `ledgerServiceApiBaselineVersion` (ADR-0014). A breaking change SHALL be published as a new type beside the old one.

#### Scenario: Compatibility check
- **WHEN** `make check` runs and `ledgerServiceApiBaselineVersion` names a published version
- **THEN** japicmp fails on a binary-incompatible change to `ledger-service-api`

### Requirement: Balances are readable per account and Asset
ledger-service SHALL answer `GET /internal/v1/balances` with the balance of every account in every Asset, zero where nothing was posted, optionally narrowed by `account` and `asset` query parameters. A balance SHALL be on the account's normal side, so that positive custody, Venue and holding-wallet balances are what we hold, and positive Margin and what-we-owe-Guests balances are what we earned and what we owe. Each balance SHALL be scaled to its Asset's decimals, so it compares digit for digit with the custody vendor's and the Venue's own balance of that Asset.

#### Scenario: Balances after a deposit
- **WHEN** a Posting debiting `CUSTODY` 0.5 BTC and crediting `OWED_TO_GUESTS` 0.5 BTC has been posted, and balances are read
- **THEN** `CUSTODY` in BTC is `0.50000000` and `OWED_TO_GUESTS` in BTC is `0.50000000`

#### Scenario: Custody falls when coins leave
- **WHEN** after that deposit a Posting debits `VENUE` 0.5 BTC and credits `CUSTODY` 0.5 BTC
- **THEN** `CUSTODY` in BTC is `0.00000000` and `VENUE` in BTC is `0.50000000`

#### Scenario: One account and Asset
- **WHEN** balances are read with `account=VENUE&asset=ETH`
- **THEN** the answer holds exactly one balance, `VENUE` in ETH

#### Scenario: Unknown filter value
- **WHEN** balances are read with `asset=DOGE`
- **THEN** the answer is 400 with `CSW-LED-0001`

### Requirement: The Postings of one Exchange are readable
ledger-service SHALL answer `GET /internal/v1/exchanges/{exchangeId}/postings` with the Postings of that Exchange in the order they were posted, each with its ID, reference, description, time and entries. The list SHALL be paged: `page` from 0, `size` 20 by default and at most 100; a larger size SHALL be refused with 400 and `CSW-LED-0001`.

#### Scenario: Postings of an Exchange
- **WHEN** two Postings were made for an Exchange and one for another, and the first Exchange's Postings are read
- **THEN** the answer holds the two Postings, oldest first, with their entries, and a total of two

#### Scenario: Exchange with no Postings
- **WHEN** the Postings of an Exchange with none are read
- **THEN** the answer is 200 with no Postings and a total of zero

#### Scenario: Page too large
- **WHEN** the Postings of an Exchange are read with `size=101`
- **THEN** the answer is 400 with `CSW-LED-0001`
