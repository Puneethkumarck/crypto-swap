# Spec Delta

## MODIFIED Requirements

### Requirement: Exchanges can be searched and listed
`GET /ops/v1/exchanges` SHALL answer 200 with the Exchanges that match every filter given, newest first (by creation time, then by storage key), a page at a time: `page` from 0 to 21474836 (default 0) and `size` from 1 to 100 (default 20). The filters SHALL be `exchangeId` (an Exchange ID), `status` (a Status), `address` (matching the Deposit Address, the Recipient Address or the Refund Address) and `transactionHash` (matching the hash of the Exchange's recorded deposit, or the hash reported for any of its transfers: its sweep, its payout, its move to the holding wallet or its refund). With no filter, every Exchange SHALL be listed. `address` and `transactionHash` SHALL match the whole value, ignoring letter case; a transfer with no hash reported SHALL match no `transactionHash`. A Status SHALL match every Exchange whose current Stage maps to it. Each entry SHALL carry the Exchange ID, Status, Stage, the send and receive Assets and amounts, the Deposit, Recipient and Refund Addresses, the deposit's transaction hash when a deposit is recorded, and the creation time; the page SHALL carry its number, size, total of entries and total of pages. The list SHALL be read from a database view, never by loading whole Exchanges.

#### Scenario: Search by Exchange ID
- **WHEN** an operator searches with the `exchangeId` of one of three Exchanges
- **THEN** the answer is 200 with that Exchange alone, and a total of 1

#### Scenario: Search by Status
- **WHEN** one Exchange is Waiting and another is Confirming, and an operator searches with `status=CONFIRMING`
- **THEN** the answer lists the Confirming Exchange and not the Waiting one

#### Scenario: Status no Stage has yet
- **WHEN** an operator searches with `status=FINISHED`
- **THEN** the answer is 200 with no entries and a total of 0

#### Scenario: Search by any of the three addresses
- **WHEN** an operator searches with `address` set to an Exchange's Deposit Address, then to its Recipient Address, then to its Refund Address
- **THEN** each answer lists that Exchange

#### Scenario: Address in another letter case
- **WHEN** an operator searches with an Exchange's Recipient Address written in upper case
- **THEN** the answer lists that Exchange

#### Scenario: Part of an address
- **WHEN** an operator searches with the first ten characters of a Deposit Address
- **THEN** the answer is 200 with no entries

#### Scenario: Search by transaction hash
- **WHEN** an Exchange has recorded a deposit and an operator searches with its transaction hash, in the letter case it was recorded or in upper case
- **THEN** the answer lists that Exchange with its transaction hash

#### Scenario: Search by a transfer's transaction hash
- **WHEN** one Exchange's sweep, another's payout, a third's move to the holding wallet and a fourth's refund have each reported a transaction hash, and an operator searches with each hash in turn, in the letter case it was reported or in upper case
- **THEN** each answer lists the one Exchange whose transfer carries that hash, with its deposit's transaction hash

#### Scenario: A transfer with no hash yet
- **WHEN** an Exchange's sweep is requested and has reported no hash, and an operator searches with `transactionHash=null`
- **THEN** the answer is 200 with no entries

#### Scenario: Filters combined
- **WHEN** an operator searches with an Exchange's Recipient Address and `status=EXPIRED` while that Exchange is Waiting
- **THEN** the answer is 200 with no entries

#### Scenario: Newest first, paged
- **WHEN** three Exchanges exist and an operator lists them with `size=2&page=1`
- **THEN** the answer holds the oldest Exchange, page 1, size 2, a total of 3 entries and 2 pages

#### Scenario: Invalid search
- **WHEN** an operator searches with an `exchangeId` that is not a UUID, a `status` that is not a Status, an empty or 129-character `address` or `transactionHash`, `size=0`, `size=101`, `page=-1` or `page=21474837`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: Search without a key
- **WHEN** `GET /ops/v1/exchanges` is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

## ADDED Requirements

### Requirement: The Exchange view shows its Venue Orders
`GET /ops/v1/exchanges/{exchangeId}` SHALL answer the Exchange's Venue Orders from exchange-service's own copies, in the order requested and empty before the first: each with its number, reference, amount in the Asset sent, the Asset to receive and state (`REQUESTED`, `COMPLETED` or `FAILED`), and once completed the Venue's order reference, the amounts sold, left unfilled and still tradable, the proceeds and the Venue fee; once failed, the reason.

#### Scenario: Orders of a converted Exchange
- **WHEN** an Exchange's first Venue Order completed with a tradable remainder and its second, for that remainder, completed, and an operator views it
- **THEN** the answer lists both orders, number 1 then 2, each with its reference, amount, Asset to receive, state `COMPLETED`, Venue order reference, sold, unfilled, tradable remainder, proceeds and Venue fee

#### Scenario: Order still in flight
- **WHEN** an Exchange's first Venue Order is requested and venue-service has not answered, and an operator views it
- **THEN** the answer lists that order with state `REQUESTED`, its reference, amount and Asset to receive, and no figures of a result

#### Scenario: Failed order
- **WHEN** an Exchange's Venue Order failed and an operator views it
- **THEN** the answer lists that order with state `FAILED` and the reason venue-service gave

#### Scenario: No order yet
- **WHEN** an operator views a Waiting Exchange
- **THEN** the answer's Venue Orders are an empty list

### Requirement: The Exchange view shows its transfers
`GET /ops/v1/exchanges/{exchangeId}` SHALL answer the Exchange's transfers from its own copies, in the order requested (`SWEEP`, `PAYOUT`, `HOLDING_MOVE`, then `REFUND` or, after a move, `REFUND_FROM_HOLDING`), empty when there are none. Each SHALL carry its kind, reference, amount, the amount withheld (refunds and moves), its destination (none for a move), state and, once reported, hash and network fee; a payout also its withdrawal reference, amount received and failure reason.

#### Scenario: Swept and paid-out Exchange
- **WHEN** an Exchange's sweep completed and its payout completed, and an operator views it
- **THEN** the answer lists the sweep (to the Venue's funding address, with its hash and network fee) and then the payout (to the Recipient Address, with the Venue's withdrawal reference, its hash, network fee and the amount the Guest received), each with its reference, amount and state `COMPLETED`

#### Scenario: Sweep in flight
- **WHEN** an Exchange's sweep is requested and custody-service has not answered, and an operator views it
- **THEN** the answer lists the sweep with state `REQUESTED`, its reference, amount and destination, and no hash or network fee

#### Scenario: Failed payout
- **WHEN** an Exchange's payout failed and an operator views it
- **THEN** the payout is listed with state `FAILED` and the reason venue-service gave, and no hash

#### Scenario: Refund to the Refund Address
- **WHEN** an Exchange's deposit was refunded to its Refund Address and an operator views it
- **THEN** the answer lists one transfer of kind `REFUND` to the Refund Address, with the amount sent, the amount withheld, its hash and network fee

#### Scenario: Move to the holding wallet and a later refund
- **WHEN** an Exchange's deposit was moved to the holding wallet and a refund from it was then requested, and an operator views it
- **THEN** the answer lists the move (kind `HOLDING_MOVE`, no destination, the amount moved and withheld, its hash) and then the refund (kind `REFUND_FROM_HOLDING`, to the Refund Address, state `REQUESTED`)

#### Scenario: No transfer yet
- **WHEN** an operator views a Waiting Exchange
- **THEN** the answer's transfers are an empty list
