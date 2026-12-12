# ops-console-exchanges Specification

## Purpose

TBD - created by archiving change ops-console-exchange-search. Update Purpose after archive.

## Requirements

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

### Requirement: One Exchange can be viewed with its Stage history and deposit
`GET /ops/v1/exchanges/{exchangeId}` SHALL answer 200 with the Exchange: its Exchange ID, Status, Stage, side, send and receive amounts in their Assets, Deposit, Recipient and Refund Addresses, deposit deadline, creation time, whether it waits for an operator because a step took too long, its recorded deposit (the custody vendor's transfer ID, the transaction hash, the amount received, the confirmations reached and those needed) when there is one, and its Stage history, oldest first, each entry with its Stage, time, who changed it and the reason.

#### Scenario: Exchange with a confirmed deposit
- **WHEN** an Exchange's deposit was confirmed and its Posting requested, and an operator views it
- **THEN** the answer is 200 with Status `CONFIRMING`, Stage `DEPOSIT_POSTING_TRIGGERED`, the deposit with its transfer ID, hash, amount and confirmations, and the Stage history `AWAITING_DEPOSIT`, `DEPOSIT_CONFIRMING`, `DEPOSIT_CONFIRMED`, `DEPOSIT_POSTING_TRIGGERED`, each with its time and `system` as who changed it

#### Scenario: Exchange with no deposit
- **WHEN** an operator views a Waiting Exchange
- **THEN** the answer is 200 with Status `WAITING`, Stage `AWAITING_DEPOSIT`, no deposit and one history entry

#### Scenario: Unknown Exchange
- **WHEN** an operator views an Exchange ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`

#### Scenario: Not an Exchange ID
- **WHEN** an operator views `/ops/v1/exchanges/not-a-uuid`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: View without a key
- **WHEN** `GET /ops/v1/exchanges/{exchangeId}` is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: An Exchange's Postings are read from ledger-service
`GET /ops/v1/exchanges/{exchangeId}/postings` SHALL answer 200 with a page of the Exchange's Postings as ledger-service gives them, oldest first: each with its Posting ID, reference, description, time and entries (account, side, Asset and amount), and the page its number, size, total of entries and total of pages. `page` SHALL be 0 to 21474836 (default 0) and `size` 1 to 100 (default 20), outside them 400 `CSW-EXC-0001`. exchange-service SHALL answer 404 `CSW-EXC-0019` for an unknown Exchange without calling ledger-service. When ledger-service gives no answer, its answer breaks off, it answers 5xx, or it answers with a body that cannot be read or lacks a required field, exchange-service SHALL try the read at most three times in all, then answer 503 with `CSW-EXC-0020` (ADR-0019). When ledger-service answers a 4xx, or an answer that names another Exchange, exchange-service SHALL answer a sanitised 500 with `CSW-EXC-0500`.

#### Scenario: Postings of an Exchange
- **WHEN** ledger-service holds two Postings for an Exchange and an operator reads its Postings
- **THEN** the answer is 200 with both Postings, oldest first, each with its entries, and a total of 2

#### Scenario: Page passed on
- **WHEN** an operator reads an Exchange's Postings with `page=1&size=5`
- **THEN** ledger-service is asked for page 1 of size 5, and the answer carries page 1, size 5 and ledger-service's total

#### Scenario: Unknown Exchange
- **WHEN** an operator reads the Postings of an Exchange ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`, and ledger-service is not called

#### Scenario: ledger-service unavailable
- **WHEN** ledger-service answers 503, or the connection is reset, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: ledger-service recovers
- **WHEN** ledger-service answers 503 once and then the Postings
- **THEN** the answer is 200 with the Postings

#### Scenario: ledger-service refuses
- **WHEN** ledger-service answers 400
- **THEN** it is tried once, and the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: Answer about another Exchange
- **WHEN** ledger-service answers with a Posting of another Exchange
- **THEN** the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: ledger-service answer that cannot be used
- **WHEN** ledger-service answers 200 with a Posting that lacks a required field, or with a body that is not JSON, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: Page out of bounds
- **WHEN** an operator reads Postings with `size=101`, `size=0`, `page=-1` or `page=21474837`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`, and ledger-service is not called

#### Scenario: Postings without a key
- **WHEN** the Postings route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: An Exchange's compliance record is read from compliance-service
`GET /ops/v1/exchanges/{exchangeId}/compliance-record` SHALL answer 200 with the Exchange's compliance record as compliance-service gives it: its address screenings (reference, which names the Recipient or Refund Address and is empty for a screening made before references, Asset, address, result, decision, time), deposit screenings (reference, Asset, Deposit Address, transaction hash, amount, result, decision, time), review decisions (idempotency key, outcome, operator, time) and KYC document links (idempotency key, document reference, operator, time), each list oldest first. exchange-service SHALL answer 404 `CSW-EXC-0019` for an unknown Exchange without calling compliance-service. Failures of compliance-service SHALL be answered as for ledger-service: no answer, a broken-off answer, a 5xx, or a body that cannot be read or lacks a required field tried at most three times and then 503 `CSW-EXC-0020`; a 4xx, or an answer about another Exchange, a sanitised 500 `CSW-EXC-0500`.

#### Scenario: Record with screenings and a review
- **WHEN** compliance-service holds a Recipient Address screening, a deposit screening, a review decision and a KYC document link for an Exchange, and an operator reads its compliance record
- **THEN** the answer is 200 with each of them

#### Scenario: Nothing on record
- **WHEN** compliance-service answers empty lists
- **THEN** the answer is 200 with empty lists

#### Scenario: Unknown Exchange
- **WHEN** an operator reads the compliance record of an Exchange ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`, and compliance-service is not called

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service answers 500, or the connection is reset, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: compliance-service refuses
- **WHEN** compliance-service answers 404
- **THEN** it is tried once, and the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: Record of another Exchange
- **WHEN** compliance-service answers with a record of another Exchange ID
- **THEN** the answer is 500 with error code `CSW-EXC-0500`

#### Scenario: compliance-service answer that cannot be used
- **WHEN** compliance-service answers 200 with a record that lacks a list, or with a body that is not JSON, on every try
- **THEN** it is tried three times, and the answer is 503 with error code `CSW-EXC-0020`

#### Scenario: Compliance record without a key
- **WHEN** the compliance record route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: The operator never sees the action secret or its hash
No answer of an Ops Console route SHALL carry the action secret or its hash, under any field name; the search view SHALL not select the hash.

#### Scenario: Search and view carry no hash
- **WHEN** an operator searches for an Exchange and views it
- **THEN** neither answer's body holds the Exchange's action secret hash or a field named for the action secret

### Requirement: Reading an Exchange is not an operator action
Searching, viewing and reading the Postings or compliance record of an Exchange SHALL record no operator action and change nothing.

#### Scenario: View records nothing
- **WHEN** an operator views an Exchange and reads its Postings and compliance record
- **THEN** the operator actions of that Exchange are still none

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

### Requirement: The Exchange view lists a return from the Venue
`GET /ops/v1/exchanges/{exchangeId}` SHALL list a return from the Venue as a transfer of kind `VENUE_RETURN`, after any sweep, from the Exchange's own copy. It SHALL carry its reference, the amount sent and the Refund Address, and its state. Once reported, it SHALL also carry the Venue's withdrawal reference, the hash, the network fee and the amount received, or the failure reason.

#### Scenario: Return completed
- **WHEN** an Exchange's sweep completed, its Venue Order failed and its return completed, and an operator views it
- **THEN** the transfers are the sweep and then the return, of kind `VENUE_RETURN`, to the Refund Address, with state `COMPLETED`, its hash, network fee and amount received

#### Scenario: Return failed
- **WHEN** the return failed
- **THEN** it is listed with state `FAILED` and the reason venue-service gave

### Requirement: A return from the Venue is found by its hash
`GET /ops/v1/exchanges?transactionHash=<hash>` SHALL also match the hash reported for an Exchange's return from the Venue, whole and ignoring letter case, as for its other transfers.

#### Scenario: Search by the return's hash
- **WHEN** an Exchange's return from the Venue completed with hash `0xABC` and an operator searches with `transactionHash=0xabc`
- **THEN** the answer lists that Exchange

### Requirement: The Exchange view shows a held Refund Address
`GET /ops/v1/exchanges/{exchangeId}` SHALL answer `heldRefundAddress`, the Guest's Refund Address held for an operator after the move to the holding wallet or while a return from the Venue waits, and null when none is held.

#### Scenario: Address held
- **WHEN** an operator views an Exchange in `HOLDING_POSTING_COMPLETED` holding `bc1qlate`
- **THEN** the answer has `heldRefundAddress` `bc1qlate` and `refundAddress` null

#### Scenario: Nothing held
- **WHEN** an operator views an Exchange holding no address
- **THEN** `heldRefundAddress` is null

### Requirement: The Exchange view lists its extra deposits
The Ops Console's Exchange view SHALL list each extra deposit with its ID, kind (`IRREGULAR` or `COOLDOWN`), transfer ID, transaction hash, amount and Asset, confirmations reached and needed, state, whether it counts as open, whether it puts the Exchange under review, whether it is below the minimum, whether it is delayed, and its return when one was ordered: attempt, destination, amount sent, amount withheld, state and hash. A `COOLDOWN` record SHALL also list its review actions (decision, re-screen or report, with the operator, the reason, the deposit reference decided and the time), whether a report is due, and when the report was made. The view SHALL also answer the Exchange's own Status beside its Status.

#### Scenario: Exchange with an extra deposit
- **WHEN** an operator views an Exchange that has one extra deposit waiting for a return order
- **THEN** the answer lists it with its kind `IRREGULAR`, its state `DEPOSIT_POSTING_COMPLETED`, counting as open, and no return

#### Scenario: Exchange with a cooldown deposit
- **WHEN** an operator views a Finished Exchange whose cooldown deposit is screening
- **THEN** the answer lists it with its kind `COOLDOWN`, its state `SCREENING_TRIGGERED`, not counting as open, not under review, and the Exchange's Status is Finished

#### Scenario: Exchange with a kept cooldown deposit
- **WHEN** an operator views an Exchange whose cooldown deposit was kept and has no report recorded
- **THEN** the answer lists it in `KEPT`, under review, with its `KEEP` decision, a report due and no time of the report, and the Exchange's Status is Verifying with `ownStatus` Finished

### Requirement: Searching by Verifying finds Exchanges under the overlay
`GET /ops/v1/exchanges?status=VERIFYING` SHALL match every Exchange whose Status reads Verifying, those with an open extra deposit record or a held cooldown deposit included. A search by another Status SHALL match only Exchanges whose Status reads it.

#### Scenario: Search by Verifying
- **WHEN** an Exchange in Exchanging has an open extra deposit record, and an operator searches by Status Verifying and by Status Exchanging
- **THEN** it is in the first answer, with Status Verifying, and not in the second

#### Scenario: Search finds a held cooldown deposit
- **WHEN** a Finished Exchange's cooldown deposit is held, and an operator searches by Status Verifying and by Status Finished
- **THEN** it is in the first answer and not in the second

### Requirement: The extra-deposit view shows a cooldown deposit's holding move and claim
The Exchange view's extra deposits SHALL show, for a cooldown deposit, when it started to wait for a Refund Address, whether it holds the Exchange in Refund Pending (`refundPending`), and its move to the holding wallet and its refund from it as transfers (reference, amount, Asset, hash and network fee once reported), with the new statuses `HOLDING_*` and `NOTHING_TO_REFUND` as they are.

#### Scenario: Moved deposit
- **WHEN** an operator reads an Exchange whose cooldown deposit is in `HOLDING_POSTING_COMPLETED`
- **THEN** the record shows its status, that it waits for a Refund Address, when it started to wait, and its move with reference `{exchangeId}:X{hash}:HOLD:1`, amount and hash

### Requirement: Searching by Refund Pending finds Exchanges under the overlay
A search by Status Refund Pending SHALL find an Exchange whose Stage reads Refund Pending, or that has a cooldown deposit waiting for a Refund Address and no Verifying overlay, and a search by its Stage's own Status SHALL not find the latter.

#### Scenario: Finished Exchange with a deposit waiting
- **WHEN** an operator searches by Refund Pending while a Finished Exchange has a cooldown deposit in `REFUND_ADDRESS_MISSING`
- **THEN** the Exchange is found with Status Refund Pending, and a search by Finished does not find it
