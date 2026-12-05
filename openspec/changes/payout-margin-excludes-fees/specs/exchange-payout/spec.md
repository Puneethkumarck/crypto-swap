# Spec Delta

## MODIFIED Requirements

### Requirement: The payout, its network fee and the Margin are recorded in the Ledger
After a confirmed payout, an Activity SHALL move the Exchange to `PAYOUT_POSTING_TRIGGERED` and publish a Posting request `{exchangeId}:PAYOUT_POSTING_TRIGGERED`, keyed by the Exchange ID, in the receive Asset. Its entries, in this order, each pair for a nonzero figure:
- paid out: `OWED_TO_GUESTS` debit and `VENUE` credit;
- network fee paid: `NETWORK_FEES` debit and `VENUE` credit;
- network fee withheld from the Guest: `OWED_TO_GUESTS` debit and `NETWORK_FEES` credit;
- Venue fees withheld from the Guest, those of every completed Venue Order: `OWED_TO_GUESTS` debit and `VENUE_FEES` credit;
- Margin, the gross proceeds of every order less the amount paid out, the network fee and the Venue fees: `OWED_TO_GUESTS` debit and `MARGIN` credit.

#### Scenario: Payout Posting
- **WHEN** an ETH-to-USDT Exchange with gross proceeds of 1500.25 USDT and a Venue fee of 1.500125 USDT is paid out 1490.256125 USDT with a network fee of 1 USDT
- **THEN** one Posting request `{exchangeId}:PAYOUT_POSTING_TRIGGERED` is published
- **AND** it debits `OWED_TO_GUESTS` and credits `VENUE` 1490.256125 USDT, debits `NETWORK_FEES` and credits `VENUE` 1 USDT, debits `OWED_TO_GUESTS` and credits `NETWORK_FEES` 1 USDT, debits `OWED_TO_GUESTS` and credits `VENUE_FEES` 1.500125 USDT, and debits `OWED_TO_GUESTS` and credits `MARGIN` 7.49375 USDT

#### Scenario: Several orders
- **WHEN** an Exchange's two Venue Orders had proceeds of 3600 and 2400 USDT and Venue fees of 3.6 and 2.4 USDT, and it is paid out 5963.03 USDT with a network fee of 1 USDT
- **THEN** its payout Posting debits `OWED_TO_GUESTS` and credits `VENUE_FEES` 6 USDT, and debits `OWED_TO_GUESTS` and credits `MARGIN` 29.97 USDT

#### Scenario: Nothing left owed to the Guest
- **WHEN** an Exchange's fill Postings and its payout Posting are all recorded
- **THEN** what they debit from `OWED_TO_GUESTS` in the receive Asset equals what the fill Postings credited to it

#### Scenario: Fees the Guest bore net to zero
- **WHEN** an Exchange's fill Postings and its payout Posting are all recorded
- **THEN** `VENUE_FEES` and `NETWORK_FEES` in the receive Asset are each debited as much as they are credited across those Postings

#### Scenario: No network fee
- **WHEN** the Venue reports a fee of zero
- **THEN** the Posting request holds no `NETWORK_FEES` entry

#### Scenario: No Venue fee
- **WHEN** every completed Venue Order of the Exchange had a Venue fee of zero
- **THEN** the Posting request holds no `VENUE_FEES` entry

#### Scenario: Posting Activity run twice
- **WHEN** the Activity that requests the payout Posting runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one Posting request was published

### Requirement: Business tests play the path from creation to Finished
A business test SHALL create an Exchange through the public API and play every result as the acting service would: the deposit, its Posting, the screening, the sweep, the Venue's credit, the sweep Posting, the Venue Orders and their Postings, the withdrawal result and the payout Posting result. It SHALL assert on what the public API answers, the Status topic and every request published.

#### Scenario: Creation to Finished
- **WHEN** a business test plays an Exchange from creation through one filled Venue Order to a completed withdrawal and a recorded payout Posting
- **THEN** every request exchange-service published carries the reference and figures above, the withdrawal request is to the Recipient Address for the payout amount, and the payout Posting holds the payout, the network fee paid, the network fee and Venue fee withheld from the Guest, and the Margin entries
- **AND** the Status topic holds Confirming, Exchanging, Sending and Finished, in that order
- **AND** the public API answers Finished with `delayed` false and the payout's transaction hash and amount paid out

#### Scenario: Failed withdrawal end to end
- **WHEN** a business test publishes a failed withdrawal result for the payout
- **THEN** the public API answers Sending with `delayed` true, no payout appears in the answer, and no payout Posting request is published
