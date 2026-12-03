## RENAMED Requirements

- FROM: `### Requirement: The Ledger has seven accounts`
- TO: `### Requirement: The Ledger has eight accounts`

## MODIFIED Requirements

### Requirement: The Ledger has eight accounts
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

Every entry of a Posting SHALL name one of these accounts.

#### Scenario: Unknown account
- **WHEN** a Posting request names an account that is not in the list
- **THEN** the request is not posted and goes to the dead-letter topic

#### Scenario: Owed to unknown senders
- **WHEN** a Posting request debits `CUSTODY` 0.5 ETH and credits `OWED_TO_UNKNOWN_SENDERS` 0.5 ETH, and balances are read
- **THEN** it is posted, and `OWED_TO_UNKNOWN_SENDERS` in ETH is `0.500000000000000000`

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
