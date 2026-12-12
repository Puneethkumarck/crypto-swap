# unassigned-deposits Specification

## Purpose

exchange-service keeps every deposit custody-service reports at an address no Exchange holds as an unassigned deposit. It records the deposit in the Ledger and lets an operator return it to the sender, so such coins are never left unhandled (#3, story 80).

## Requirements

### Requirement: A deposit to an address no Exchange holds is kept as an unassigned deposit
exchange-service SHALL keep each deposit notification that carries no Exchange ID as one unassigned deposit per vendor transfer ID and Deposit Address. It SHALL record the transaction hash, the amount in its Asset, the confirmations, and the confirmations its Asset needs (`DEPOSIT_CONFIRMATIONS_*`). Later notifications SHALL only raise the confirmations.

#### Scenario: First notification
- **WHEN** a deposit notification with no Exchange ID reports 0.5 ETH with 0 confirmations at a Deposit Address
- **THEN** one unassigned deposit is kept, in status `CONFIRMING`, with the transfer ID, Deposit Address, hash, 0.5 ETH, 0 confirmations and the 12 ETH needs

#### Scenario: Confirmations rise
- **WHEN** a later notification of the same transfer and address reports 3 confirmations
- **THEN** the unassigned deposit has 3 confirmations and stays `CONFIRMING`

#### Scenario: Notification redelivered
- **WHEN** the same notification is consumed twice, or a notification reports fewer confirmations than recorded
- **THEN** there is still one unassigned deposit and nothing changes

#### Scenario: One transfer credits two addresses
- **WHEN** notifications with no Exchange ID report one transfer ID at two Deposit Addresses
- **THEN** two unassigned deposits are kept, one per address

#### Scenario: Notification for an Exchange
- **WHEN** a deposit notification carries an Exchange ID
- **THEN** no unassigned deposit is kept

### Requirement: A confirmed unassigned deposit is recorded in the Ledger
When an unassigned deposit reaches the confirmations its Asset needs, exchange-service SHALL publish through its outbox, in the same transaction, a Posting request with no Exchange ID. The request SHALL carry the Deposit Address, be keyed by it, and use the reference `{key}:DEPOSIT_POSTING_TRIGGERED`, where `{key}` is 40 hexadecimal characters derived from the transfer ID and the Deposit Address. Its entries SHALL be `DEBIT CUSTODY` and `CREDIT OWED_TO_UNKNOWN_SENDERS`, each for the amount received.

#### Scenario: Confirmations reached
- **WHEN** a notification brings a BTC unassigned deposit of 0.01 BTC to the 2 confirmations BTC needs
- **THEN** it moves to `DEPOSIT_POSTING_TRIGGERED`, and one Posting request keyed by its Deposit Address debits `CUSTODY` 0.01 BTC and credits `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC

#### Scenario: Confirmed at first sight
- **WHEN** the first notification of a deposit already has the confirmations its Asset needs
- **THEN** the unassigned deposit is kept and its Posting request is published in the same transaction

#### Scenario: Posted
- **WHEN** ledger-service's result `POSTED` for that reference is consumed
- **THEN** the unassigned deposit moves to `DEPOSIT_POSTING_COMPLETED`

#### Scenario: Refused
- **WHEN** ledger-service's result `REFUSED` for that reference is consumed
- **THEN** the unassigned deposit moves to `DEPOSIT_POSTING_FAILED`, an ERROR is logged naming it as waiting for an operator, and it cannot be returned

#### Scenario: Result redelivered or stale
- **WHEN** a Posting result names a reference the unassigned deposit is not waiting on, or is consumed again after it was applied
- **THEN** nothing changes and the record is not dead-lettered

#### Scenario: Confirmations rise after the Posting
- **WHEN** a notification reports more confirmations for a deposit whose Posting was requested
- **THEN** nothing changes and no second Posting request is published

### Requirement: A dropped unassigned deposit is never recorded or returned
A drop with no Exchange ID SHALL move a `CONFIRMING` unassigned deposit to `DROPPED`, which is final, and a drop before the deposit's first notification SHALL be kept as `DROPPED`. A drop past `CONFIRMING` SHALL record when it came and make the deposit impossible to return. It SHALL reverse the deposit's Posting when that Posting is recorded and no return was asked for. When the deposit's return went out (custody-service reported it completed), before or after the drop, it SHALL record a pending write-off of the deposit (write-offs). Otherwise the status and Ledger record SHALL stay, logged at ERROR.

#### Scenario: Dropped while confirming
- **WHEN** a deposit-dropped notification with no Exchange ID names a `CONFIRMING` unassigned deposit
- **THEN** it moves to `DROPPED` and no Posting request is published

#### Scenario: Drop before the deposit
- **WHEN** a deposit-dropped notification with no Exchange ID arrives before any notification of that transfer and address, and the deposit's notification follows
- **THEN** one unassigned deposit is kept in `DROPPED`, and the later notification changes nothing

#### Scenario: Drop after the Posting
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_FAILED`, `RETURN_TRIGGERED` or any later status of a return
- **THEN** its status stays, nothing is published, the list shows when it was dropped, a return of it answers 409 with `CSW-EXC-0024`, and an ERROR names the unassigned deposit and its transfer. When its return went out, a pending write-off is also recorded

#### Scenario: Drop redelivered
- **WHEN** the same drop is consumed twice
- **THEN** the deposit's drop is recorded once, and at most one reversing Posting request is published

### Requirement: Operators list unassigned deposits
`GET /ops/v1/unassigned-deposits` SHALL answer 200 with unassigned deposits, newest first, a page at a time: `page` from 0 to 21474836 (default 0), `size` from 1 to 100 (default 20). It SHALL read a database view. An entry SHALL carry the unassigned deposit's ID, the vendor's transfer ID, Deposit Address, Asset, amount, hash, confirmations reached and needed, status, first-seen time, when it was reported dropped, if it was, and its latest return, if any.

#### Scenario: Deposits listed
- **WHEN** two unassigned deposits are kept and an operator lists them
- **THEN** the answer is 200 with both, the newer first, each identified by its vendor transfer ID, with a total of 2

#### Scenario: Returned deposit shows its hash
- **WHEN** an unassigned deposit's return has completed and an operator lists it
- **THEN** its entry carries the return's destination address, amount, transaction hash and network fee, and a status at or after `RETURN_COMPLETED`

#### Scenario: Paged
- **WHEN** three unassigned deposits are kept and an operator lists them with `size=2&page=1`
- **THEN** the answer holds the oldest one, page 1, size 2, a total of 3 entries and 2 pages

#### Scenario: Page out of bounds
- **WHEN** an operator lists with `size=0`, `size=101`, `page=-1` or `page=21474837`
- **THEN** the answer is 400 with error code `CSW-EXC-0001`

#### Scenario: List without a key
- **WHEN** the list route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

### Requirement: An operator returns an unassigned deposit to an address they give
`POST /ops/v1/unassigned-deposits/{unassignedDepositId}/return` SHALL take an `Idempotency-Key` (3 to 36 visible ASCII characters), a destination address and a reason. It SHALL return a deposit whose Posting is recorded, or whose last return failed. In one transaction it SHALL move the deposit to `RETURN_TRIGGERED`, publish a `RETURN_DEPOSIT` transfer request keyed by the Deposit Address, and record the operator action. It SHALL answer 200 with the deposit.

#### Scenario: Return requested
- **WHEN** operator `ops-alice` returns a `DEPOSIT_POSTING_COMPLETED` USDT deposit of 100 USDT to a valid Ethereum address, with reason `Sender asked for it back`
- **THEN** the answer is 200 with the deposit in `RETURN_TRIGGERED`, and one transfer request is published. It has purpose `RETURN_DEPOSIT`, no Exchange ID, Asset `USDT_ERC20`, amount 100, that destination, the deposit's transfer ID and Deposit Address, and reference `{key}:RETURN_TRIGGERED:1`, keyed by the Deposit Address. One operator action `RETURN_UNASSIGNED_DEPOSIT` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason.

#### Scenario: Address not valid for the Asset
- **WHEN** an operator returns an ETH deposit to an address custody-service judges not valid for ETH
- **THEN** the answer is 400 with error code `CSW-EXC-0026`, nothing changes, no request is published and no operator action is recorded

#### Scenario: Not returnable now
- **WHEN** an operator returns an unassigned deposit in `CONFIRMING`, `DROPPED`, `DEPOSIT_POSTING_TRIGGERED`, `DEPOSIT_POSTING_FAILED`, `RETURN_TRIGGERED` or any later status of a completed return
- **THEN** the answer is 409 with error code `CSW-EXC-0024`, custody-service is not called and nothing is recorded

#### Scenario: Unknown unassigned deposit
- **WHEN** an operator returns an ID no unassigned deposit has
- **THEN** the answer is 404 with error code `CSW-EXC-0023`

#### Scenario: Invalid return request
- **WHEN** an operator returns without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with a destination or reason that is missing, blank, longer than its bound (128 and 255) or not well-formed Unicode
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Return without a key
- **WHEN** the return route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the unassigned deposit stays as it was and no transfer request is published

### Requirement: The return sends the deposit less its fee, or the whole token amount
For BTC and ETH the return SHALL send the deposit less custody-service's current network fee estimate for its Asset, and SHALL be refused when the deposit is no larger than that estimate. For USDT and USDC it SHALL send the whole deposit and SHALL NOT ask for an estimate; custody-service pays the ETH fee.

#### Scenario: BTC less the estimate
- **WHEN** a 0.01 BTC deposit is returned while custody-service estimates a BTC fee of 0.00005 BTC
- **THEN** the transfer request's amount is 0.00995 BTC

#### Scenario: Token amount whole
- **WHEN** a 100 USDC deposit is returned
- **THEN** the transfer request's amount is 100 USDC, and no fee estimate is asked

#### Scenario: Deposit no larger than the fee
- **WHEN** a 0.00005 BTC deposit is returned while the estimate is 0.00005 BTC
- **THEN** the answer is 400 with error code `CSW-EXC-0025`, nothing changes and no operator action is recorded

#### Scenario: Estimate unavailable
- **WHEN** custody-service gives no answer, answers 5xx, or answers with a fee that is missing, not positive, in another Asset or with more decimals than its Asset has, on every try
- **THEN** it is tried three times, the answer is 503 with error code `CSW-EXC-0020`, and nothing changes

#### Scenario: Estimate refused
- **WHEN** custody-service answers the estimate with a 4xx
- **THEN** the answer is a sanitised 500 with error code `CSW-EXC-0500`, and nothing changes

### Requirement: A return request changes state once per key
A return posted again with the same `Idempotency-Key`, destination and reason for the same unassigned deposit, whether for its current return or an earlier attempt, SHALL answer 200 with the deposit as it stands. It SHALL publish nothing, record nothing and call no other service. The same key with another destination or reason SHALL be refused with 422 and `CSW-EXC-0018`. Two returns at once SHALL send one request.

#### Scenario: Replayed return
- **WHEN** an operator posts the same return twice with the same key
- **THEN** both answers are 200, one transfer request is published and one operator action is recorded

#### Scenario: Key reused with another destination
- **WHEN** an operator posts a return with a key already used for any of this deposit's returns but another destination
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

#### Scenario: Two keys at once
- **WHEN** two returns with different keys are posted for the same deposit at the same moment
- **THEN** one is applied, and the other answers 409 and publishes nothing

### Requirement: custody-service's transfer result settles the return
exchange-service SHALL consume `custody.transfer-results.v1`. A `RETURN_DEPOSIT` result with no Exchange ID whose reference is the return the deposit waits on SHALL settle it. `COMPLETED` records the hash and network fee, moves to `RETURN_COMPLETED` and requests the return's Posting. `FAILED` records the reason and moves to `RETURN_FAILED`; when it carries a network fee, it then requests that fee's Posting. Any other result SHALL change nothing and SHALL NOT be dead-lettered.

#### Scenario: Return completed
- **WHEN** a `COMPLETED` result for the deposit's current return reference arrives, with a hash and a network fee of 0.00004 BTC
- **THEN** the deposit records the hash and fee, its history shows `RETURN_COMPLETED` and then `RETURN_POSTING_TRIGGERED`, and the return's Posting request is published

#### Scenario: Return failed
- **WHEN** a `FAILED` result with reason "The custody vendor reports the send as failed" and no network fee arrives for the current return
- **THEN** the deposit moves to `RETURN_FAILED` with that reason in its history, no Posting request is published, and an operator can return it again

#### Scenario: Returned again after a failure
- **WHEN** an operator returns a `RETURN_FAILED` deposit with a new key
- **THEN** the transfer request's reference is `{key}:RETURN_TRIGGERED:2`

#### Scenario: Result of another kind
- **WHEN** a transfer result carries an Exchange ID, another purpose, or the reference of an earlier attempt, or arrives again after it was applied
- **THEN** nothing changes and the record is not dead-lettered

#### Scenario: Result names no unassigned deposit
- **WHEN** a `RETURN_DEPOSIT` result with no Exchange ID names a reference no unassigned deposit has
- **THEN** it is dead-lettered without retries and counted on `messaging.dlq.messages`

#### Scenario: Failed send that paid a fee
- **WHEN** a `FAILED` result carries a network fee
- **THEN** the deposit records the fee, its history shows `RETURN_FAILED` and then `RETURN_FEE_POSTING_TRIGGERED`, and the fee's Posting request is published

### Requirement: A completed return is recorded in the Ledger
The return's Posting request SHALL carry the Deposit Address, no Exchange ID, the reference `{key}:RETURN_POSTING_TRIGGERED:{attempt}`, and be keyed by the Deposit Address. It SHALL debit `OWED_TO_UNKNOWN_SENDERS` the deposit and credit `CUSTODY` the amount sent. Any amount withheld SHALL be credited to `NETWORK_FEES`. A reported fee SHALL debit `NETWORK_FEES` and credit `CUSTODY` in the fee's Asset. `POSTED` and `REFUSED` SHALL end it as `RETURN_POSTING_COMPLETED` or `RETURN_POSTING_FAILED` (logged at ERROR).

#### Scenario: BTC return posted
- **WHEN** a 0.01 BTC deposit returned as 0.00995 BTC completes with a fee of 0.00004 BTC
- **THEN** the Posting request has five entries, all in BTC:
  - debit `OWED_TO_UNKNOWN_SENDERS` 0.01;
  - credit `CUSTODY` 0.00995;
  - credit `NETWORK_FEES` 0.00005;
  - debit `NETWORK_FEES` 0.00004;
  - credit `CUSTODY` 0.00004.

#### Scenario: Token return posted
- **WHEN** a 100 USDT return completes with a fee of 0.002 ETH
- **THEN** the Posting request debits `OWED_TO_UNKNOWN_SENDERS` 100 USDT and credits `CUSTODY` 100 USDT, and debits `NETWORK_FEES` 0.002 ETH and credits `CUSTODY` 0.002 ETH

#### Scenario: No fee reported
- **WHEN** a return completes without a network fee
- **THEN** the Posting request has no fee entries, and a WARN names the deposit

#### Scenario: Return Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the return's Posting reference
- **THEN** the deposit moves to `RETURN_POSTING_COMPLETED`, or to `RETURN_POSTING_FAILED` with an ERROR for an operator

### Requirement: The transfer-result consumer has bounded retries and a dead-letter topic
The consumer of `custody.transfer-results.v1` SHALL try a record a bounded number of times and then send it to `custody.transfer-results.v1-dlq`, keyed as it was read. A record that is not the contract's JSON, or a return result with no Exchange ID that lacks its reference, outcome, or (when completed) its hash, SHALL go there at once. Every dead letter SHALL be logged at ERROR and counted on `messaging.dlq.messages`.

#### Scenario: Unreadable record
- **WHEN** a record on the transfer result topic is not JSON
- **THEN** it is sent to `custody.transfer-results.v1-dlq` without being retried, and `messaging.dlq.messages` for that topic rises by one

#### Scenario: Completed return without a hash
- **WHEN** a `COMPLETED` `RETURN_DEPOSIT` result with no Exchange ID has no transaction hash
- **THEN** it is sent to the dead-letter topic without being retried and the deposit does not change

### Requirement: Business tests drive an unassigned deposit to its return
exchange-service's business tests SHALL publish custody-service's deposit and deposit-dropped notifications and ledger-service's and custody-service's results on Kafka. They SHALL stub custody-service's address check and fee estimate with WireMock, call the Ops Console routes, and assert on the requests published and the deposit as listed.

#### Scenario: Deposit returned end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, its Posting result, an operator's return, the transfer's completed result and the return's Posting result
- **THEN** the list shows the deposit in `RETURN_POSTING_COMPLETED` with the return's hash, and the deposit Posting, the transfer request and the return Posting are on their topics, keyed by the Deposit Address

#### Scenario: Deposit dropped after its Posting, end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, its Posting result, a drop of it and the mirror's Posting result
- **THEN** the list shows the deposit in `DROP_POSTING_COMPLETED` with when it was dropped, and the mirror Posting request is on its topic, keyed by the Deposit Address

### Requirement: A drop after the deposit's Posting is reversed by a mirror Posting
A drop of a deposit whose Posting is recorded and whose coins have not left in a return SHALL move it to `DROP_POSTING_TRIGGERED` and publish, through the outbox in the same transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:DEPOSIT_DROPPED` and entries `DEBIT OWED_TO_UNKNOWN_SENDERS` and `CREDIT CUSTODY` for the full amount. It SHALL do so from `DEPOSIT_POSTING_COMPLETED`, `RETURN_FAILED` and `RETURN_FEE_POSTING_COMPLETED`. A drop while the deposit's Posting or a fee Posting is in flight or refused, or while a return is in flight, SHALL be recorded and SHALL publish the mirror Posting only once the deposit reaches one of those states. The original Posting SHALL never change.

#### Scenario: Dropped after its Posting
- **WHEN** a drop names a 0.01 BTC unassigned deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** it moves to `DROP_POSTING_TRIGGERED` and one Posting request is published, keyed by its Deposit Address. The request has the reference `{key}:DEPOSIT_DROPPED` and debits `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and credits `CUSTODY` 0.01 BTC

#### Scenario: Dropped after a failed return
- **WHEN** a drop names an unassigned deposit in `RETURN_FAILED`, or in `RETURN_FEE_POSTING_COMPLETED`
- **THEN** it moves to `DROP_POSTING_TRIGGERED` and the mirror Posting request is published

#### Scenario: Dropped while its Posting is in flight
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `POSTED` for its deposit Posting
- **THEN** the drop publishes nothing. On `POSTED`, its history shows `DEPOSIT_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

#### Scenario: Dropped while its Posting is in flight, and the Posting is refused
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `REFUSED`
- **THEN** it moves to `DEPOSIT_POSTING_FAILED`, and no mirror Posting request is published

#### Scenario: Dropped while a fee Posting is in flight or refused
- **WHEN** a drop names an unassigned deposit in `RETURN_FEE_POSTING_TRIGGERED` or `RETURN_FEE_POSTING_FAILED`
- **THEN** the drop is recorded and publishes nothing. Once ledger-service answers `POSTED` for the fee Posting, or for an operator's retry of it, its history shows `RETURN_FEE_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

#### Scenario: Dropped while a return is in flight, and the return fails
- **WHEN** a drop names an unassigned deposit in `RETURN_TRIGGERED`, and custody-service then reports the return `FAILED` with no network fee
- **THEN** its history shows `RETURN_FAILED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published. With a network fee, the fee Posting is requested first and the mirror Posting follows once the fee Posting is recorded

#### Scenario: Mirror Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the reference `{key}:DEPOSIT_DROPPED`
- **THEN** the deposit moves to `DROP_POSTING_COMPLETED`, or to `DROP_POSTING_FAILED` with an ERROR for an operator

#### Scenario: A reversed deposit cannot be returned
- **WHEN** an operator returns an unassigned deposit in `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

### Requirement: A failed return's network fee is recorded in the Ledger
When a return's `FAILED` result carries a network fee, the deposit SHALL move on to `RETURN_FEE_POSTING_TRIGGERED` and exchange-service SHALL publish, in that transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}` and entries `DEBIT NETWORK_FEES` and `CREDIT CUSTODY` for the fee. Its result SHALL end it as `RETURN_FEE_POSTING_COMPLETED`, which is returnable, or `RETURN_FEE_POSTING_FAILED`, which is not: a refused fee Posting SHALL be retried by an operator and recorded before the deposit can be returned again.

#### Scenario: BTC return failed after it was sent
- **WHEN** the return of a 0.01 BTC deposit fails with a network fee of 0.00004 BTC on its first attempt
- **THEN** one Posting request keyed by the Deposit Address has the reference `{key}:RETURN_FEE_POSTING_TRIGGERED:1` and debits `NETWORK_FEES` 0.00004 BTC and credits `CUSTODY` 0.00004 BTC

#### Scenario: Token return failed after it was sent
- **WHEN** the return of a 100 USDT deposit fails with a network fee of 0.002 ETH
- **THEN** the Posting request debits `NETWORK_FEES` 0.002 ETH and credits `CUSTODY` 0.002 ETH

#### Scenario: Fee Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the fee Posting's reference
- **THEN** the deposit moves to `RETURN_FEE_POSTING_COMPLETED`, and an operator can return the deposit again under `{key}:RETURN_TRIGGERED:2`; or it moves to `RETURN_FEE_POSTING_FAILED` with an ERROR for an operator, and a return order is answered 409 with error code `CSW-EXC-0024` until the fee Posting is recorded. Either way the record is not dead-lettered

#### Scenario: Return while the fee Posting is in flight
- **WHEN** an operator returns a deposit in `RETURN_FEE_POSTING_TRIGGERED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

#### Scenario: Fee Posting result of an earlier attempt
- **WHEN** a fee Posting result names an attempt the deposit no longer waits on
- **THEN** nothing changes and the record is not dead-lettered

### Requirement: An operator retries a refused Posting of an unassigned deposit
`POST /ops/v1/unassigned-deposits/{unassignedDepositId}/posting-retry` SHALL take an `Idempotency-Key` (3 to 36 visible ASCII characters) and a reason. It SHALL be offered only from `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED`, `DROP_POSTING_FAILED` and `RETURN_FEE_POSTING_FAILED`, a drop recorded since included. In one transaction it SHALL move the deposit back to the matching `*_POSTING_TRIGGERED`, publish that Posting's request and record the operator action, then answer 200 with the deposit.

#### Scenario: Deposit Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DEPOSIT_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DEPOSIT_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_POSTING_TRIGGERED:2`, debiting `CUSTODY` 0.01 BTC and crediting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Return Posting retried
- **WHEN** an operator retries a deposit in `RETURN_POSTING_FAILED` after its first return
- **THEN** the deposit moves to `RETURN_POSTING_TRIGGERED` and the return's Posting request is published under `{key}:RETURN_POSTING_TRIGGERED:1:2`, with the entries the return's Posting has

#### Scenario: Drop Posting retried
- **WHEN** operator `ops-alice` retries a 0.01 BTC deposit in `DROP_POSTING_FAILED` with reason `Ledger fixed`
- **THEN** the answer is 200 with the deposit in `DROP_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published with no Exchange ID and reference `{key}:DEPOSIT_DROPPED:2`, debiting `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and crediting `CUSTODY` 0.01 BTC. One operator action `RETRY_UNASSIGNED_POSTING` by `ops-alice` is recorded against subject type `UNASSIGNED_DEPOSIT` and the deposit's ID, with that reason

#### Scenario: Fee Posting retried
- **WHEN** operator `ops-alice` retries a deposit in `RETURN_FEE_POSTING_FAILED` whose first return failed with a network fee of 0.00004 BTC
- **THEN** the answer is 200 with the deposit in `RETURN_FEE_POSTING_TRIGGERED`. One Posting request keyed by its Deposit Address is published under `{key}:RETURN_FEE_POSTING_TRIGGERED:1:2`, debiting `NETWORK_FEES` 0.00004 BTC and crediting `CUSTODY` 0.00004 BTC, and one operator action `RETRY_UNASSIGNED_POSTING` is recorded

#### Scenario: Retried Posting recorded
- **WHEN** ledger-service answers `POSTED` for the retried reference
- **THEN** the deposit moves to `DEPOSIT_POSTING_COMPLETED`, `RETURN_POSTING_COMPLETED`, `DROP_POSTING_COMPLETED` or `RETURN_FEE_POSTING_COMPLETED`, and a deposit or fee Posting recorded this way can be returned

#### Scenario: Retried Posting refused again
- **WHEN** ledger-service answers `REFUSED` for the retried reference
- **THEN** the deposit moves back to its `*_POSTING_FAILED` status with an ERROR for an operator, and the next retry is published under the next number (`…:3`)

#### Scenario: Not offered in this status
- **WHEN** an operator retries an unassigned deposit in any status other than `DEPOSIT_POSTING_FAILED`, `RETURN_POSTING_FAILED`, `DROP_POSTING_FAILED` and `RETURN_FEE_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0038`, nothing is published and no operator action is recorded

#### Scenario: Unknown unassigned deposit
- **WHEN** an operator retries an ID no unassigned deposit has
- **THEN** the answer is 404 with error code `CSW-EXC-0023`

#### Scenario: Invalid retry request
- **WHEN** an operator retries without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with a reason that is missing, blank, longer than 255 characters or not well-formed Unicode
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Retry without a key
- **WHEN** the retry route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the unassigned deposit stays as it was and no Posting request is published

#### Scenario: Dropped while its Posting was refused
- **WHEN** an operator retries the deposit Posting of a deposit in `DEPOSIT_POSTING_FAILED` that custody-service has since reported dropped, and ledger-service answers `POSTED`
- **THEN** its history shows `DEPOSIT_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

### Requirement: A retried Posting is sent under a new numbered reference
Each retry SHALL rebuild the Posting's entries from the deposit as it stands. The deposit Posting's n-th retry SHALL use `{key}:DEPOSIT_POSTING_TRIGGERED:{n+1}`. The return Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_POSTING_TRIGGERED:{attempt}:{n+1}`. The fee Posting's n-th retry within a return attempt SHALL use `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}:{n+1}`. The drop Posting's n-th retry SHALL use `{key}:DEPOSIT_DROPPED:{n+1}`. A Posting's first request SHALL keep its reference unchanged.

#### Scenario: Retries of the two Postings are numbered apart
- **WHEN** a deposit's Posting was retried once and its first return's Posting is then retried
- **THEN** the return Posting's retry uses `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: A later return attempt numbers its own retries
- **WHEN** the Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_POSTING_TRIGGERED:2:2`

#### Scenario: A fee numbers its retries apart from the return Posting's
- **WHEN** the fee Posting of a deposit's second return is retried for the first time
- **THEN** it uses `{key}:RETURN_FEE_POSTING_TRIGGERED:2:2`

#### Scenario: A drop numbers its retries apart from the deposit Posting's
- **WHEN** a deposit whose Posting was retried once is dropped, and its refused drop Posting is then retried
- **THEN** the drop Posting's retry uses `{key}:DEPOSIT_DROPPED:2`

#### Scenario: Result for the earlier reference
- **WHEN** after a retry, a Posting result names the reference the deposit was refused under before
- **THEN** nothing changes and the record is not dead-lettered

### Requirement: A Posting retry changes state once per key
A retry posted again with an `Idempotency-Key` that any earlier retry of the same deposit used, with the same reason, SHALL answer 200 with the deposit as it stands, and publish and record nothing. The same key with another reason SHALL be refused with 422 and `CSW-EXC-0018`. Two retries at once SHALL publish one request.

#### Scenario: Replayed retry
- **WHEN** an operator posts the same retry twice with the same key
- **THEN** both answers are 200, one Posting request is published and one operator action is recorded

#### Scenario: Replayed after the deposit moved on
- **WHEN** a retry is posted again with its key after its Posting was recorded
- **THEN** the answer is 200 with the deposit as it stands, and nothing is published

#### Scenario: Key reused with another reason
- **WHEN** an operator posts a retry with a key an earlier retry of this deposit used, with another reason
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

#### Scenario: Two keys at once
- **WHEN** two retries with different keys are posted for the same deposit at the same moment
- **THEN** one is applied, and the other answers 409 and publishes nothing

### Requirement: Business tests retry a refused Posting to completion
exchange-service's business tests SHALL drive a refused deposit Posting, a refused return Posting and a refused drop Posting through the retry route to completion, and SHALL show a retry refused from another status.

#### Scenario: Deposit Posting refused, retried and recorded end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, ledger-service's `REFUSED` for its Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `DEPOSIT_POSTING_COMPLETED`, and the retried Posting request is on its topic under `{key}:DEPOSIT_POSTING_TRIGGERED:2`, keyed by the Deposit Address

#### Scenario: Return Posting refused, retried and recorded end to end
- **WHEN** a business test returns a recorded deposit, publishes the return's completed result, `REFUSED` for the return's Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `RETURN_POSTING_COMPLETED`, and the retried request is on its topic under `{key}:RETURN_POSTING_TRIGGERED:1:2`

#### Scenario: Drop Posting refused, retried and recorded end to end
- **WHEN** a business test publishes a recorded deposit's drop, `REFUSED` for its drop Posting, an operator's retry and `POSTED` for the retried reference
- **THEN** the list shows the deposit in `DROP_POSTING_COMPLETED`, the retried request is on its topic under `{key}:DEPOSIT_DROPPED:2`, and the operator actions read under the deposit list one `RETRY_UNASSIGNED_POSTING`

#### Scenario: Retry refused end to end
- **WHEN** a business test retries a deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** the answer is 409 with error code `CSW-EXC-0038`

### Requirement: Business tests retry a refused fee Posting before anything moves on
exchange-service's business tests SHALL drive an unassigned deposit's refused fee Posting through the retry route before a new return, and a drop while the fee Posting is refused to its mirror Posting.

#### Scenario: Fee Posting refused, retried, then returned again
- **WHEN** a business test returns a recorded deposit, publishes the return's `FAILED` result with a network fee, `REFUSED` for the fee Posting, a return order, an operator's retry, `POSTED` for `{key}:RETURN_FEE_POSTING_TRIGGERED:1:2` and a second return order
- **THEN** the first return order is answered 409 `CSW-EXC-0024`, and the second is accepted and publishes the transfer request under `{key}:RETURN_TRIGGERED:2`

#### Scenario: Dropped while the fee Posting is refused
- **WHEN** a business test publishes a drop of a deposit in `RETURN_FEE_POSTING_FAILED`, an operator's retry and `POSTED` for the retried fee reference
- **THEN** the mirror Posting request is on its topic under `{key}:DEPOSIT_DROPPED`, and after its `POSTED` the list shows the deposit in `DROP_POSTING_COMPLETED`

### Requirement: An unassigned deposit's return destination is screened before the return is requested
A return request of an unassigned deposit SHALL have its destination screened by compliance-service on the deposit's Asset, naming the unassigned deposit instead of an Exchange, after the request's own checks (replay, returnable, custody-service's validation) and before anything is recorded, under the reference `<depositId>:RETURN_DESTINATION:U` followed by the first 16 hex characters of the SHA-256 of the key and the address joined by a newline. Any decision but proceed SHALL be answered 400 `CSW-EXC-0049` with the message "The return destination cannot be used; give another address or contact support", logged, and recorded as the operator action `RETURN_DESTINATION_REFUSED` against the unassigned deposit; the deposit SHALL stay as it was and nothing SHALL be published.

#### Scenario: Destination clears
- **WHEN** an operator requests the return of a returnable unassigned deposit and screening answers proceed
- **THEN** the return is requested as before

#### Scenario: Destination refused
- **WHEN** screening answers hold or refuse for the destination
- **THEN** the answer is 400 `CSW-EXC-0049`, the deposit is unchanged, nothing is published, and one `RETURN_DESTINATION_REFUSED` action is recorded with the operator and reason

#### Scenario: Replay not screened
- **WHEN** a request already recorded is sent again with the same key and address
- **THEN** the answer is the deposit as it is and nothing is screened

#### Scenario: Business tests cover both outcomes
- **WHEN** the business tests return an unassigned deposit and an extra deposit, once with a destination screening refuses and once with one it clears
- **THEN** the refused return records the refusal and sends nothing, and the cleared one is sent
