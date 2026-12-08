## MODIFIED Requirements

### Requirement: A dropped unassigned deposit is never recorded or returned
A drop with no Exchange ID SHALL move a `CONFIRMING` unassigned deposit to `DROPPED`, which is final, and a drop before the deposit's first notification SHALL be kept as `DROPPED`. A drop past `CONFIRMING` SHALL record when it came and make the deposit impossible to return. It SHALL reverse the deposit's Posting when that Posting is recorded and no return was asked for; otherwise the status and Ledger record SHALL stay, logged at ERROR.

#### Scenario: Dropped while confirming
- **WHEN** a deposit-dropped notification with no Exchange ID names a `CONFIRMING` unassigned deposit
- **THEN** it moves to `DROPPED` and no Posting request is published

#### Scenario: Drop before the deposit
- **WHEN** a deposit-dropped notification with no Exchange ID arrives before any notification of that transfer and address, and the deposit's notification follows
- **THEN** one unassigned deposit is kept in `DROPPED`, and the later notification changes nothing

#### Scenario: Drop after the Posting
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_FAILED`, `RETURN_TRIGGERED` or any later status of a return
- **THEN** its status stays, nothing is published, the list shows when it was dropped, a return of it answers 409 with `CSW-EXC-0024`, and an ERROR names the unassigned deposit and its transfer

#### Scenario: Drop redelivered
- **WHEN** the same drop is consumed twice
- **THEN** the deposit's drop is recorded once, and at most one reversing Posting request is published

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

### Requirement: Business tests drive an unassigned deposit to its return
exchange-service's business tests SHALL publish custody-service's deposit and deposit-dropped notifications and ledger-service's and custody-service's results on Kafka. They SHALL stub custody-service's address check and fee estimate with WireMock, call the Ops Console routes, and assert on the requests published and the deposit as listed.

#### Scenario: Deposit returned end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, its Posting result, an operator's return, the transfer's completed result and the return's Posting result
- **THEN** the list shows the deposit in `RETURN_POSTING_COMPLETED` with the return's hash, and the deposit Posting, the transfer request and the return Posting are on their topics, keyed by the Deposit Address

#### Scenario: Deposit dropped after its Posting, end to end
- **WHEN** a business test publishes a confirmed BTC deposit with no Exchange ID, its Posting result, a drop of it and the mirror's Posting result
- **THEN** the list shows the deposit in `DROP_POSTING_COMPLETED` with when it was dropped, and the mirror Posting request is on its topic, keyed by the Deposit Address

## ADDED Requirements

### Requirement: A drop after the deposit's Posting is reversed by a mirror Posting
A drop of a deposit whose Posting is recorded and not returned SHALL move it to `DROP_POSTING_TRIGGERED` and publish, through the outbox in the same transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:DEPOSIT_DROPPED` and entries `DEBIT OWED_TO_UNKNOWN_SENDERS` and `CREDIT CUSTODY` for the full amount. A drop while the deposit's Posting is in flight SHALL wait for it to be `POSTED`. The original Posting SHALL never change.

#### Scenario: Dropped after its Posting
- **WHEN** a drop names a 0.01 BTC unassigned deposit in `DEPOSIT_POSTING_COMPLETED`
- **THEN** it moves to `DROP_POSTING_TRIGGERED` and one Posting request is published, keyed by its Deposit Address. The request has the reference `{key}:DEPOSIT_DROPPED` and debits `OWED_TO_UNKNOWN_SENDERS` 0.01 BTC and credits `CUSTODY` 0.01 BTC

#### Scenario: Dropped while its Posting is in flight
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `POSTED` for its deposit Posting
- **THEN** the drop publishes nothing. On `POSTED`, its history shows `DEPOSIT_POSTING_COMPLETED` and then `DROP_POSTING_TRIGGERED`, and the mirror Posting request is published

#### Scenario: Dropped while its Posting is in flight, and the Posting is refused
- **WHEN** a drop names an unassigned deposit in `DEPOSIT_POSTING_TRIGGERED`, and ledger-service then answers `REFUSED`
- **THEN** it moves to `DEPOSIT_POSTING_FAILED`, and no mirror Posting request is published

#### Scenario: Mirror Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the reference `{key}:DEPOSIT_DROPPED`
- **THEN** the deposit moves to `DROP_POSTING_COMPLETED`, or to `DROP_POSTING_FAILED` with an ERROR for an operator

#### Scenario: A reversed deposit cannot be returned
- **WHEN** an operator returns an unassigned deposit in `DROP_POSTING_TRIGGERED`, `DROP_POSTING_COMPLETED` or `DROP_POSTING_FAILED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

### Requirement: A failed return's network fee is recorded in the Ledger
When a return's `FAILED` result carries a network fee, the deposit SHALL move on to `RETURN_FEE_POSTING_TRIGGERED` and exchange-service SHALL publish, in that transaction, a Posting request with no Exchange ID, keyed by the Deposit Address, with reference `{key}:RETURN_FEE_POSTING_TRIGGERED:{attempt}` and entries `DEBIT NETWORK_FEES` and `CREDIT CUSTODY` for the fee. Its result SHALL end it as `RETURN_FEE_POSTING_COMPLETED` or `RETURN_FEE_POSTING_FAILED`, both returnable.

#### Scenario: BTC return failed after it was sent
- **WHEN** the return of a 0.01 BTC deposit fails with a network fee of 0.00004 BTC on its first attempt
- **THEN** one Posting request keyed by the Deposit Address has the reference `{key}:RETURN_FEE_POSTING_TRIGGERED:1` and debits `NETWORK_FEES` 0.00004 BTC and credits `CUSTODY` 0.00004 BTC

#### Scenario: Token return failed after it was sent
- **WHEN** the return of a 100 USDT deposit fails with a network fee of 0.002 ETH
- **THEN** the Posting request debits `NETWORK_FEES` 0.002 ETH and credits `CUSTODY` 0.002 ETH

#### Scenario: Fee Posting recorded or refused
- **WHEN** ledger-service answers `POSTED`, or `REFUSED`, for the fee Posting's reference
- **THEN** the deposit moves to `RETURN_FEE_POSTING_COMPLETED`, or to `RETURN_FEE_POSTING_FAILED` with an ERROR for an operator, the record is not dead-lettered, and an operator can return the deposit again under `{key}:RETURN_TRIGGERED:2`

#### Scenario: Return while the fee Posting is in flight
- **WHEN** an operator returns a deposit in `RETURN_FEE_POSTING_TRIGGERED`
- **THEN** the answer is 409 with error code `CSW-EXC-0024` and nothing is recorded

#### Scenario: Fee Posting result of an earlier attempt
- **WHEN** a fee Posting result names an attempt the deposit no longer waits on
- **THEN** nothing changes and the record is not dead-lettered
