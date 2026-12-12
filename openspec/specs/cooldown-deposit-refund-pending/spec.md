# cooldown-deposit-refund-pending Specification

## Purpose

A cooldown deposit with no Refund Address on file waits in Refund Pending for one, is moved to the holding wallet after the holding-move delay so its Deposit Address can be released, and is refunded from there once an operator releases the address the Guest gives (#170).

## Requirements

### Requirement: A cooldown deposit with no Refund Address waits in Refund Pending
When a screened cooldown deposit is due a refund and the Exchange has no Refund Address on file, its record SHALL move to `REFUND_ADDRESS_MISSING` and wait, with no ERROR line. The record SHALL store when it started to wait (`awaitingAddressSince`) and keep the Deposit Address. From a record's first entry into `REFUND_ADDRESS_MISSING` until it settles (refunded, closed, dropped or nothing to refund), through the holding states below and an address given meanwhile, the Exchange SHALL read Refund Pending on top of its Stage's Status, with `ownStatus` the Stage's own, unless a Verifying overlay applies (extra-deposits). A Status change SHALL be published when the first such record starts and when the last settles, and only then; a Verifying overlay that starts or ends while a record waits SHALL publish the Status that results.

#### Scenario: Finished Exchange with a deposit waiting
- **WHEN** a Finished Exchange with no Refund Address receives a 0.01 BTC cooldown deposit that screening lets proceed
- **THEN** the record is `REFUND_ADDRESS_MISSING`, the Exchange reads Refund Pending with `ownStatus` Finished, one Refund Pending record is published on the Status topic, no ERROR line is written, and nothing is sent

#### Scenario: Verifying wins
- **WHEN** an Exchange has one cooldown deposit waiting for a Refund Address and another held by screening
- **THEN** it reads Verifying with `verifyingReason` `DEPOSIT_REVIEW`, and when the held one settles it reads Refund Pending and one Refund Pending record is published

#### Scenario: Second deposit waiting
- **WHEN** a second cooldown deposit starts to wait while one already waits
- **THEN** no further Status change is published

#### Scenario: Refunded, the Status returns
- **WHEN** the last waiting record's refund is posted
- **THEN** the Exchange reads its Stage's Status again and one record of it is published on the Status topic, and no second Finished email is sent

### Requirement: One Refund Address serves every waiting deposit
The Exchange's Refund Address, once given by the Guest (exchange-refund) or set by an operator, SHALL be the one Refund Address for every record waiting on it. In the transaction that puts it on file, exchange-service SHALL tell the Workflow of each waiting record through the outbox, and tell the Exchange's own Workflow only when its Stage waits for an address. Each told record SHALL then have the address screened (refund-screening) and, once screening proceeds, be refunded to it: a record not yet moved from the Deposit Address as a screened cooldown deposit is (extra-deposits), a moved one from the holding wallet. An operator SHALL also be able to set another Refund Address while a record's refund screening is in `REFUND_SCREENING_FAILED` or a delayed `REFUND_SCREENING_TRIGGERED`, unless the Exchange's own refund is under way for the address on file; the same transaction SHALL tell the Workflow of each record in `REFUND_SCREENING_TRIGGERED` or `REFUND_SCREENING_FAILED`.

#### Scenario: Two deposits waiting
- **WHEN** a Guest gives Refund Address `bc1qguest` with the action secret to a Finished Exchange with two cooldown deposits in `REFUND_ADDRESS_MISSING`, and both screenings proceed
- **THEN** the answer is 200, `bc1qguest` is on file, both records' Workflows are told, and two returns to `bc1qguest` are requested

#### Scenario: Address given by an operator
- **WHEN** an operator sets Refund Address `bc1qops` on an Expired Exchange with one cooldown deposit waiting, and its screening proceeds
- **THEN** the answer is 200, the record's Workflow is told, and its return to `bc1qops` is requested

#### Scenario: Deposit after the address
- **WHEN** a cooldown deposit is screened after the Exchange's Refund Address was given for an earlier one
- **THEN** that address is screened afresh and the deposit is refunded to it without waiting for an address

#### Scenario: Another address after a refused screening
- **WHEN** a record's refund screening of `bc1qold` stopped it in `REFUND_SCREENING_FAILED` and an operator sets Refund Address `bc1qnew` on its Finished Exchange
- **THEN** the answer is 200, `bc1qnew` is on file, the record's Workflow is told, and `bc1qnew` is screened under the next number

#### Scenario: No other address while the Exchange's own refund is under way
- **WHEN** a record's refund screening stopped it and the Exchange's own refund to the address on file is under way
- **THEN** an operator's Refund Address is refused as it was before

### Requirement: The holding move of a waiting deposit is a Workflow timer
While a record waits in `REFUND_ADDRESS_MISSING`, its Workflow SHALL also wait on a durable timer that fires at `awaitingAddressSince` plus the holding-move delay (`EXCHANGE_HOLDING_MOVE_DELAY`, unclaimed-funds). A Refund Address given before the timer SHALL refund the record with no move. When the timer fires, an Activity SHALL decide from the record: a Refund Address on file not yet acted on SHALL refund it from the Deposit Address with no move; with none, for BTC and ETH it SHALL read custody-service's network-fee estimate for the Asset outside any transaction (ADR-0024), and USDT and USDC SHALL read none.

#### Scenario: Timer fires after the delay
- **WHEN** a record entered `REFUND_ADDRESS_MISSING` at 10:00 with a holding-move delay of 7 days and no Refund Address is given, on Temporal's time-skipping test environment
- **THEN** the move is asked for 7 days after 10:00, and not one hour before

#### Scenario: Address given before the timer
- **WHEN** the Refund Address is given 3 days after the record started to wait
- **THEN** its return is requested from the Deposit Address and no move is asked for

### Requirement: The waiting deposit is moved to the holding wallet less the move's fee
With no Refund Address on file and an amount larger than twice the fee estimate (the move's and the later refund's), the Activity SHALL, in one transaction through the outbox, move the record to `HOLDING_MOVE_TRIGGERED`, keep its copy of the move, and publish custody-service's `MOVE_TO_HOLDING` request for the amount less the fee estimate (USDT and USDC whole), from the Deposit Address, with reference `{exchangeId}:X{hash}:HOLD:{N}`. No Status change SHALL be published. An amount no larger than twice the fee estimate SHALL move nothing: the record SHALL settle in `NOTHING_TO_REFUND`, log at INFO, and restart the cooldown as a settled record does (extra-deposits); what is left stays in the Ledger as owed to the Guest.

#### Scenario: BTC deposit moved
- **WHEN** the timer fires for a 0.01 BTC record with no Refund Address on file and a fee estimate of 0.0001 BTC
- **THEN** one transfer request with purpose `MOVE_TO_HOLDING`, no destination address, 0.0099 BTC and reference `{exchangeId}:X{hash}:HOLD:1` is published, the record is `HOLDING_MOVE_TRIGGERED`, and the Exchange still reads Refund Pending with no Status change

#### Scenario: Token deposit moved whole
- **WHEN** the timer fires for a 50 USDT record with no Refund Address on file
- **THEN** one transfer request with purpose `MOVE_TO_HOLDING` for 50 USDT is published and no fee estimate is read

#### Scenario: Too small to move
- **WHEN** the timer fires for a 0.0002 BTC record with a fee estimate of 0.0001 BTC
- **THEN** no transfer request is published, the record is `NOTHING_TO_REFUND`, and it no longer counts as waiting

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the move runs again for a record in `HOLDING_MOVE_TRIGGERED`
- **THEN** the record and the outbox are as after its first run, and no fee estimate is read

### Requirement: The move's fee read, result and Posting have bounds, timeouts and an operator
The move's fee read SHALL be read once per wake-up, as the refund's is (extra-deposits): when custody-service refuses it, gives an unusable answer or cannot be reached, the record SHALL stop in `HOLDING_MOVE_FAILED` at ERROR naming the Exchange ID and the transfer ID, with a retry offered. custody-service's result SHALL be applied once: completed records the hash and fee and moves the record to `HOLDING_MOVE_COMPLETED`; failed records it and moves it to `HOLDING_MOVE_FAILED` at ERROR. Past `EXCHANGE_REFUND_TIMEOUT` with no result the record SHALL stay `HOLDING_MOVE_TRIGGERED`, marked delayed with a retry offered (#39), and keep waiting, and a late result SHALL still be applied. Once completed, the record SHALL move to `HOLDING_POSTING_TRIGGERED` and request ledger-service's Posting `{exchangeId}:X{hash}:HELD:{N}`, with the entries of unclaimed-funds' move Posting for its amounts. Its result SHALL be applied once: recorded moves it to `HOLDING_POSTING_COMPLETED`, refused to `HOLDING_POSTING_FAILED` at ERROR, after which the coins are in the holding wallet and the record goes on. Past the Posting timeout it SHALL stay `HOLDING_POSTING_TRIGGERED`, delayed with a retry offered (#39), keeping the Deposit Address, and a late recorded result SHALL complete it.

#### Scenario: Fee estimate unavailable
- **WHEN** custody-service answers the fee estimate with 503 when the move is due
- **THEN** no transfer request is published, the record is `HOLDING_MOVE_FAILED` with a retry offered, and an ERROR line names the Exchange ID and the transfer ID

#### Scenario: Move confirmed and posted
- **WHEN** custody-service reports the 0.0099 BTC move completed with hash `0xabc` and a fee of 0.00009 BTC, and ledger-service records its Posting
- **THEN** the Posting request held `HOLDING_WALLET` debit 0.0099, `CUSTODY` credit 0.0099, `OWED_TO_GUESTS` debit 0.0001, `NETWORK_FEES` credit 0.0001, `NETWORK_FEES` debit 0.00009 and `CUSTODY` credit 0.00009, all in BTC, and the record is `HOLDING_POSTING_COMPLETED`

#### Scenario: Move failed
- **WHEN** custody-service reports the move failed
- **THEN** the record is `HOLDING_MOVE_FAILED`, an ERROR line names the Exchange ID, the transfer ID and the reference, and the record still keeps the address

#### Scenario: Late result after the timeout
- **WHEN** no result arrives within the refund timeout and the move is later reported completed
- **THEN** the record stays `HOLDING_MOVE_TRIGGERED`, delayed with a retry offered, at the timeout, and moves on to `HOLDING_MOVE_COMPLETED` and its Posting when the result arrives

#### Scenario: Activities run twice
- **WHEN** an Activity that applies a result or records a timeout runs again
- **THEN** the record is as after its first run

### Requirement: The Deposit Address is released once the deposit is moved
A record SHALL keep the Deposit Address until its move Posting's result is applied. That transaction SHALL restart the cooldown as a settled cooldown deposit does (extra-deposits), and the record's Workflow SHALL, at the cooldown's end, run the release Activity of extra-deposits, while it goes on waiting for a Refund Address with no deadline. The record SHALL stay open until it is refunded, closed or settles as nothing to refund.

#### Scenario: Address released while the claim stays open
- **WHEN** a record's move Posting is recorded and the cooldown of 7 days passes with no Refund Address and no other transfer, on Temporal's time-skipping test environment
- **THEN** the release is published once, the record stays `HOLDING_POSTING_COMPLETED`, the Exchange reads Refund Pending, and the record's Workflow is still running

### Requirement: A claim after the move is refunded from the holding wallet
When a Refund Address reaches a record in `HOLDING_POSTING_COMPLETED`, the record SHALL have the address screened (refund-screening) first. Once screening proceeds, the Activity that applies it SHALL read the fee estimate for BTC and ETH and request `REFUND_FROM_HOLDING` of the amount moved less it to the screened address with reference `{exchangeId}:X{hash}:CLAIM:{N}`, moving the record to `HOLDING_REFUND_TRIGGERED` with no Status change. An amount moved no larger than the fee SHALL settle the record in `NOTHING_TO_REFUND`. A fee read refused, unusable or unreachable SHALL stop it in `HOLDING_REFUND_FAILED` at ERROR. The result SHALL be applied once: completed moves it to `HOLDING_REFUND_COMPLETED` and requests the Posting `{exchangeId}:X{hash}:CLAIMED:{N}` with unclaimed-funds' refund-from-holding entries; failed moves it to `HOLDING_REFUND_FAILED` at ERROR, and an operator's retry screens the address again before the next `CLAIM`; past `EXCHANGE_REFUND_TIMEOUT` with no result it stays `HOLDING_REFUND_TRIGGERED`, delayed with a retry offered (#39), and a late result is still applied. The Posting recorded SHALL settle the record (`HOLDING_REFUND_POSTING_COMPLETED`); refused SHALL stop it in `HOLDING_REFUND_POSTING_FAILED` at ERROR; past the Posting timeout it stays `HOLDING_REFUND_POSTING_TRIGGERED`, delayed with a retry offered, and a late recorded result settles it. A refund posted SHALL NOT restart the cooldown again.

#### Scenario: Refund from the holding wallet
- **WHEN** a Refund Address is given for a record whose 0.0099 BTC is in the holding wallet, its screening proceeds, the fee estimate is 0.0001 BTC, and custody-service confirms the 0.0098 BTC refund with a fee of 0.00008 BTC
- **THEN** one transfer request with purpose `REFUND_FROM_HOLDING` for 0.0098 BTC to that address and reference `{exchangeId}:X{hash}:CLAIM:1` was published, and the Posting request holds `OWED_TO_GUESTS` debit 0.0099, `HOLDING_WALLET` credit 0.0098, `NETWORK_FEES` credit 0.0001, `NETWORK_FEES` debit 0.00008 and `HOLDING_WALLET` credit 0.00008, all in BTC

#### Scenario: Ledger nets to zero for the Guest
- **WHEN** the deposit, move and refund Postings of one cooldown deposit are summed
- **THEN** `OWED_TO_GUESTS` for that deposit is zero

#### Scenario: Nothing left after the move
- **WHEN** a Refund Address is given for a record whose 0.0001 BTC is in the holding wallet, its screening proceeds, and the fee estimate is 0.0001 BTC
- **THEN** no transfer request is published and the record is `NOTHING_TO_REFUND`

### Requirement: A Refund Address after any move is held for an operator
Once a move to the holding wallet has been requested for any deposit of the Exchange (its own deposit in a `HOLDING_*` Stage, or any record in a holding state, `HOLDING_MOVE_FAILED` included), a Guest's Refund Address given while a record waits SHALL be held for an operator as unclaimed-funds holds a late address: checked, recorded as held with its key, not on file, no Workflow told, the answer carrying refund state `ADDRESS_HELD`. Before any move it SHALL go on file and serve every waiting record. `POST /ops/v1/exchanges/{exchangeId}/held-refund-address` SHALL decide an address held this way as it does the Exchange's own (unclaimed-funds): `RELEASE` SHALL put it on file and tell every waiting record's Workflow (and the Exchange's own when its Stage waits), `REFUSE` SHALL drop it. An operator's Refund Address SHALL never be held. An address SHALL never be both on file and held.

#### Scenario: Address after one deposit moved
- **WHEN** a Guest gives `bc1qlate` to an Exchange with one record in `HOLDING_POSTING_COMPLETED` and another in `REFUND_ADDRESS_MISSING`
- **THEN** the answer is 200 with refund state `ADDRESS_HELD`, no Refund Address is on file, and neither record's Workflow is told

#### Scenario: Release serves every waiting deposit
- **WHEN** an operator releases `bc1qlate` for that Exchange
- **THEN** `bc1qlate` is on file, the moved record's refund is requested from the holding wallet, and the other record's return from the Deposit Address

#### Scenario: Own deposit moved earlier
- **WHEN** a Guest gives a Refund Address to an Exchange in `HOLDING_POSTING_COMPLETED` whose cooldown deposit waits in `REFUND_ADDRESS_MISSING`
- **THEN** the address is held for an operator

### Requirement: A failed move stops that deposit only
A record in `HOLDING_MOVE_FAILED` SHALL wait for an operator and SHALL NOT be told of a Refund Address. A Refund Address SHALL still be wanted for the Exchange while another record waits and could be told; it SHALL be held (by the requirement above). When every waiting record is in `HOLDING_MOVE_FAILED` and the Exchange's own Stage does not want an address, a Guest's address SHALL be refused with 409 `CSW-EXC-0031` and an operator's with 409 `CSW-EXC-0033`. An operator's retry (#39) of a record in `HOLDING_MOVE_FAILED` SHALL return it to `REFUND_ADDRESS_MISSING`, whose holding-move time has passed, so its Workflow wakes at once, reads the fee again and requests the move under the next reference; a close SHALL close the record, which leaves its amount on the address and in the Ledger as owed to the Guest.

#### Scenario: Another deposit still takes the address
- **WHEN** a Guest gives a Refund Address to an Exchange with one record in `HOLDING_MOVE_FAILED` and another in `REFUND_ADDRESS_MISSING`
- **THEN** the answer is 200 with refund state `ADDRESS_HELD`

#### Scenario: Only failed moves wait
- **WHEN** a Guest gives a Refund Address to a Finished Exchange whose one waiting record is in `HOLDING_MOVE_FAILED`
- **THEN** the answer is 409 with `CSW-EXC-0031` and nothing changes

#### Scenario: Retry of a failed move
- **WHEN** an operator retries a record in `HOLDING_MOVE_FAILED` after the fee read failed for good
- **THEN** the record is `REFUND_ADDRESS_MISSING`, its Workflow wakes at once, the fee is read again and the move is requested with reference `{exchangeId}:X{hash}:HOLD:1`, or `HOLD:2` when an earlier move was requested

### Requirement: Cooldown deposits stopped before this change join the wait
A cooldown deposit record already in `REFUND_ADDRESS_MISSING` when this change is deployed SHALL wait as above, with `awaitingAddressSince` the time the migration ran. Its Exchange SHALL count it for the Refund Pending overlay and the search from then. No Status change SHALL be published at the migration; the next change of the Exchange's Status publishes as usual. Its Workflow, recorded before the timer existed, SHALL wait for a Refund Address or an operator as before and start the holding-move timer on its next change.

#### Scenario: Row waiting at deploy
- **WHEN** the migration runs over a record in `REFUND_ADDRESS_MISSING` that stopped 10 days earlier
- **THEN** its `awaitingAddressSince` is the migration's time, the Exchange reads Refund Pending, and no move is requested at deploy

### Requirement: Business tests play the wait, the move and a later claim
A business test SHALL drive a Finished Exchange with no Refund Address to a cooldown deposit waiting in Refund Pending, give a Refund Address with the action secret, and see the deposit refunded and the Exchange read Finished again. A second SHALL let a short holding-move delay pass, play custody-service's move result and ledger-service's Posting result as Kafka events, see the release published once the cooldown ends, then give a Refund Address, see it held, have an operator release it, and play the refund from the holding wallet to the deposit's settlement.

#### Scenario: Refund Pending, then refunded on the Guest's address
- **WHEN** the first business test runs
- **THEN** the guest read answered Refund Pending with `ownStatus` Finished and the deposit in `laterDeposits` with refund state `NO_REFUND_ADDRESS`, custody-service received one `RETURN_DEPOSIT` request to the Guest's address, and the guest read answers Finished with the deposit `REFUNDED`

#### Scenario: Moved, released, claimed
- **WHEN** the second business test runs
- **THEN** custody-service received one `MOVE_TO_HOLDING` and one `REFUND_FROM_HOLDING` request, ledger-service received the move's and the refund's Posting requests, the release was published once, the guest read answered `ADDRESS_HELD` before the operator's release, and the deposit reads `REFUNDED`

### Requirement: The Refund Address email names the later deposit
When the Exchange starts to read Refund Pending because of a cooldown deposit, and its own Stage wants no Refund Address, the Refund Address email and a reissued action link SHALL say that a later deposit to the Exchange's deposit address arrived after it ended and will be refunded, instead of giving the Exchange's own refund reason. A record in `HOLDING_POSTING_FAILED` SHALL wait for an operator's retry of the move Posting before a claim is requested, so the Ledger records the move before the refund from the holding wallet. After an operator's order changes a record, its Workflow SHALL take the next step at once.

#### Scenario: Later deposit's email
- **WHEN** an Expired Exchange with no Refund Address starts to read Refund Pending for a cooldown deposit
- **THEN** the Refund Address email says a later deposit arrived after the Exchange ended and links to the status page with an action token

#### Scenario: No claim over a refused move Posting
- **WHEN** a Refund Address is on file for a record in `HOLDING_POSTING_FAILED`
- **THEN** no claim is requested until an operator's retry records the move Posting
