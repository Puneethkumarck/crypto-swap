## RENAMED Requirements

- FROM: `### Requirement: The Ledger has eight accounts`
- TO: `### Requirement: The Ledger has nine accounts`

## MODIFIED Requirements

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
- **THEN** it is posted, its result is published with outcome `POSTED`, and `LOSSES` in BTC is `0.010000000000000000`
