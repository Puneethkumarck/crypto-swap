# exchange-payout Specification

## Purpose

How exchange-service pays an Exchange out once its conversion ends: the proceeds less our Margin and the fees we pay are withdrawn from the Venue to the Recipient Address through venue-service, the result reaches the Exchange Workflow as a signal, and the payout, its network fee and the Margin are recorded in the Ledger (ADR-0002, ADR-0014, ADR-0024).

## Requirements

### Requirement: The payout is requested once the conversion ends
Once the conversion ends, an Activity SHALL move the Exchange to `PAYOUT_TRIGGERED`, record the payout transfer and publish a withdrawal request through the outbox, all in one transaction. The request is keyed by the Exchange ID and carries the Exchange ID, the reference `{exchangeId}:PAYOUT_TRIGGERED`, the receive Asset, the payout amount and the Recipient Address.

#### Scenario: Payout requested after the last fill Posting
- **WHEN** the Workflow of an ETH-to-USDT Exchange receives `POSTED` for the Posting of a Venue Order that left no tradable remainder
- **THEN** the Exchange is in `PAYOUT_TRIGGERED` and reads as Sending
- **AND** one withdrawal request is published on venue-service's withdraw command topic, keyed by the Exchange ID, with the reference `{exchangeId}:PAYOUT_TRIGGERED`, USDT, the payout amount and the Exchange's Recipient Address

#### Scenario: Request Activity run twice
- **WHEN** the Activity that requests the payout runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one withdrawal request and one Status change to Sending were published

#### Scenario: Not at the end of the conversion
- **WHEN** the Activity that requests the payout runs for an Exchange whose last Venue Order left a tradable remainder
- **THEN** nothing is changed or published and the Activity fails, to be retried

### Requirement: The payout amount is the net proceeds less the Margin
The payout amount SHALL be the gross proceeds of every completed Venue Order less their Venue fees, times one less the configured Margin rate, rounded down to the receive Asset's decimals and to at most 8 decimal places. The Venue takes its network fee out of the amount withdrawn, so the Guest receives the payout amount less that fee.

#### Scenario: One order
- **WHEN** an ETH-to-USDT Exchange's only Venue Order had proceeds of 1500.25 USDT and a Venue fee of 1.500125 USDT, and the Margin rate is 0.005
- **THEN** the payout amount is 1491.256125 USDT

#### Scenario: Several orders
- **WHEN** an Exchange's two Venue Orders had proceeds of 3600 and 2400 USDT and Venue fees of 3.6 and 2.4 USDT, and the Margin rate is 0.005
- **THEN** the payout amount is 5964.03 USDT

#### Scenario: Finer than the Venue withdraws
- **WHEN** a BTC-to-ETH Exchange's net proceeds times one less the Margin rate is 15.123456789123 ETH
- **THEN** the payout amount is 15.12345678 ETH

### Requirement: A payout that would not be positive stops for an operator
When the payout amount is not positive, the Activity SHALL record no payout transfer and publish no request. It SHALL move the Exchange to `PAYOUT_FAILED`, which reads as Sending with `delayed` true, publish the Status change and log at ERROR that it waits for an operator. The Workflow SHALL complete (#40).

#### Scenario: Nothing sold
- **WHEN** the conversion of an Exchange ended with no proceeds, its whole amount booked as Margin
- **THEN** the Exchange is in `PAYOUT_FAILED`, reads as Sending with `delayed` true, has no payout transfer, no withdrawal request is published, and the Workflow completes

#### Scenario: Stop run twice
- **WHEN** the Activity that stops such an Exchange runs again
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: venue-service's withdrawal results reach the Workflow as signals
exchange-service SHALL consume venue-service's withdrawal results from `venue-withdrawal-status-notifications` (behind `RESOURCE_NAME_PREFIX`). It SHALL signal the Workflow of the result's Exchange ID with the reference, the outcome, the Venue's withdrawal reference, the transaction hash, the network fee and the failure reason. A closed Workflow SHALL have the result logged and dropped. A Workflow not yet started, or an unreachable Temporal, SHALL have it delivered again.

#### Scenario: Result for a running Workflow
- **WHEN** a withdrawal result for an Exchange whose Workflow is running is consumed
- **THEN** that Workflow receives the result's reference, outcome, hash and fee

#### Scenario: Workflow closed
- **WHEN** a withdrawal result names an Exchange whose Workflow has closed
- **THEN** it is logged and dropped, changes nothing and is not dead-lettered

### Requirement: The withdrawal result consumer has bounded retries and a dead-letter topic
The consumer SHALL try a record a bounded number of times, then send it to `{topic}-dlq`. These records SHALL go there at once:
- one that is not the contract's JSON;
- one that lacks its Exchange ID, reference, amount or outcome;
- a completed result without its transaction hash or fee;
- one whose amount is not positive, or whose fee is negative, in another Asset than the amount, or not below the amount.

Every record there SHALL be logged at ERROR and counted on `messaging.dlq.messages`.

#### Scenario: Completed without a hash
- **WHEN** a completed withdrawal result has no transaction hash
- **THEN** it is sent to the dead-letter topic without being retried and no Workflow is signalled

#### Scenario: Fee in another Asset
- **WHEN** a completed withdrawal of USDT reports its fee in ETH
- **THEN** it is sent to the dead-letter topic without being retried

#### Scenario: Unreadable result
- **WHEN** a record on the withdrawal result topic is not JSON
- **THEN** it is sent to the dead-letter topic without being retried, and `messaging.dlq.messages` for that topic rises by one

### Requirement: exchange-service keeps its own copy of the payout transfer
The Exchange SHALL keep its payout transfer: the reference, the amount requested, the Recipient Address and its state (`REQUESTED`, `COMPLETED` or `FAILED`); once venue-service reports it, the Venue's withdrawal reference, and for a completed one the transaction hash, the network fee and the amount paid out (the amount requested less the fee), or for a failed one the failure reason. The copy SHALL be written in the transaction that changes it.

#### Scenario: Requested
- **WHEN** the payout of 1491.256125 USDT is requested
- **THEN** the stored payout transfer holds its reference, 1491.256125 USDT, the Recipient Address and state `REQUESTED`

#### Scenario: Completed
- **WHEN** venue-service reports that payout completed with hash `0xabc` and a fee of 1 USDT
- **THEN** the stored payout transfer is `COMPLETED` with the Venue's withdrawal reference, hash `0xabc`, the fee 1 USDT and 1490.256125 USDT paid out

#### Scenario: Read back
- **WHEN** an Exchange with a completed payout transfer is read back from the database
- **THEN** the payout transfer is as stored, with every figure in its Asset

### Requirement: A confirmed payout finishes the Exchange
When the Workflow receives a completed result for the payout's reference, an Activity SHALL record it on the payout transfer and move the Exchange to `PAYOUT_COMPLETED`, which reads as Finished, publishing the Status change. The guest read SHALL answer `delayed` false.

#### Scenario: Confirmed
- **WHEN** the Workflow waiting on the payout receives a completed result for its reference
- **THEN** the Exchange is in `PAYOUT_COMPLETED`, reads as Finished with `delayed` false, and one Status change to Finished is published

#### Scenario: Apply Activity run twice
- **WHEN** the Activity that applies the completed result runs again
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: A failed payout stops the Exchange for an operator
When the Workflow receives a failed result for the payout's reference, an Activity SHALL record the payout transfer as failed with its reason and move the Exchange to `PAYOUT_FAILED`. It SHALL log at ERROR that the Exchange waits for an operator. The Exchange SHALL read as Sending with `delayed` true. No Posting and no second withdrawal SHALL be requested, and the Workflow SHALL complete (#40).

#### Scenario: Withdrawal refused
- **WHEN** venue-service reports the payout failed with the reason `Binance refused the withdrawal with 400 and code -4026`
- **THEN** the Exchange is in `PAYOUT_FAILED`, the stored payout transfer is `FAILED` with that reason, the Exchange reads as Sending with `delayed` true, and nothing more is published

### Requirement: The payout wait has a timeout, then an operator
The wait for the payout's result SHALL end after `EXCHANGE_PAYOUT_TIMEOUT`, 2 hours by default; the service SHALL refuse to start when it is zero or negative. Past it, an Activity SHALL move the Exchange to `PAYOUT_FAILED` and log at ERROR that it waits for an operator. The guest read SHALL answer Sending with `delayed` true. The Workflow SHALL keep waiting and apply a later result as before the timeout.

#### Scenario: No result in time
- **WHEN** no result for the payout arrives within the payout timeout, on Temporal's time-skipping test environment
- **THEN** the Exchange is in `PAYOUT_FAILED`, reads as Sending with `delayed` true, the stored payout transfer is still `REQUESTED`, and the Workflow is still running

#### Scenario: Late confirmed payout
- **WHEN** a completed result for the payout arrives after the timeout
- **THEN** the Exchange moves to `PAYOUT_COMPLETED` and on, as for a result in time, and reads as Finished with `delayed` false

#### Scenario: Late failed payout
- **WHEN** a failed result for the payout arrives after the timeout
- **THEN** the Exchange stays in `PAYOUT_FAILED`, the stored payout transfer becomes `FAILED`, and nothing more is published

#### Scenario: Invalid timeout
- **WHEN** `EXCHANGE_PAYOUT_TIMEOUT` is zero or negative
- **THEN** the service does not start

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

### Requirement: The payout Posting's result completes the Exchange or alerts an operator
ledger-service's result for the payout Posting SHALL reach the Workflow by its reference, within `EXCHANGE_POSTING_TIMEOUT`. `POSTED` SHALL move the Exchange to `PAYOUT_POSTING_COMPLETED`. `REFUSED`, or no result in time, SHALL move it to `PAYOUT_POSTING_FAILED` and log at ERROR for an operator; a later `POSTED` still completes the step. The Guest's coins have arrived, so every payout Posting Stage SHALL read as Finished with `delayed` false. Once the result is applied, `POSTED` or `REFUSED`, the Deposit Address cooldown SHALL start (deposit-address-cooldown).

#### Scenario: Recorded
- **WHEN** the Workflow waiting on the payout Posting receives `POSTED` for its reference
- **THEN** the Exchange is in `PAYOUT_POSTING_COMPLETED`, reads as Finished with `delayed` false, and its cooldown starts

#### Scenario: Refused
- **WHEN** it receives `REFUSED` for that reference
- **THEN** the Exchange is in `PAYOUT_POSTING_FAILED`, reads as Finished with `delayed` false, an ERROR line names the Exchange, and its cooldown starts

#### Scenario: No result in time
- **WHEN** no result for the payout Posting arrives within the Posting timeout
- **THEN** the Exchange is in `PAYOUT_POSTING_FAILED`, and a later `POSTED` moves it to `PAYOUT_POSTING_COMPLETED`

### Requirement: Payout results are applied once
The Workflow SHALL apply only the first result whose reference is the payout's, or the payout Posting's, while it waits on it. A result for another reference, a redelivered result, or a result after one was applied SHALL change nothing. A result that arrives before the Workflow waits on its reference SHALL be kept and applied when it does.

#### Scenario: Same withdrawal result consumed twice
- **WHEN** the same completed withdrawal result is consumed twice
- **THEN** the Exchange passes `PAYOUT_COMPLETED` once, one Status change to Finished and one payout Posting request are published

#### Scenario: Result for another reference
- **WHEN** the Workflow waiting on the payout receives a withdrawal result under another reference
- **THEN** it changes nothing and keeps waiting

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
