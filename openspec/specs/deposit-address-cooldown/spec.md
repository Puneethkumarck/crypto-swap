# deposit-address-cooldown Specification

## Purpose

How an Exchange keeps its Deposit Address through a cooldown once it is finished with it, and then asks custody-service to return the address to the pool, so addresses are reused and their number stays bounded (ADR-0004, ADR-0008, ADR-0024).

## Requirements

### Requirement: The cooldown starts when the Exchange is finished with its address
The Workflow SHALL start the cooldown once the payout's Posting result is applied (Finished), once the refund's Posting result is applied (Refunded), when an Expired Exchange's late-deposit window ends with no deposit recorded, once the Posting result of an unclaimed deposit's move to the holding wallet is applied, and when the holding-move timer finds the deposit too small to move (`REFUND_UNAVAILABLE`, unclaimed-funds). A refund from the holding wallet SHALL start no second cooldown. An Activity SHALL record when the cooldown ends, the time of its injected clock plus the configured cooldown, and SHALL answer that time. No Stage SHALL change and no Status change SHALL be published.

#### Scenario: Cooldown from Finished
- **WHEN** the Workflow of an Exchange applies `POSTED` for its payout Posting at 10:00, with a cooldown of 7 days
- **THEN** the Exchange records a cooldown ending 7 days after 10:00, stays in `PAYOUT_POSTING_COMPLETED` and reads as Finished, and no Status change is published

#### Scenario: Cooldown from a refused payout Posting
- **WHEN** the Workflow applies `REFUSED` for the payout Posting
- **THEN** the Exchange stays in `PAYOUT_POSTING_FAILED`, reads as Finished, and records a cooldown

#### Scenario: Cooldown from Refunded
- **WHEN** the Workflow applies the result of the refund's Posting
- **THEN** the Exchange stays in `REFUND_POSTING_COMPLETED` or `REFUND_POSTING_FAILED`, reads as Refunded, and records a cooldown

#### Scenario: Cooldown from the end of the late-deposit window
- **WHEN** 7 days pass after an Exchange's deposit deadline with no deposit, on Temporal's time-skipping test environment
- **THEN** the Exchange stays Expired and records a cooldown, and the Workflow is still running

#### Scenario: No cooldown while the Exchange stops for an operator or waits
- **WHEN** a Workflow ends because a Posting was refused, screening held the deposit, the sweep, a Venue Order, the payout or the refund failed or could not be requested, or there is nothing to refund other than at the holding-move timer, or it waits for a Refund Address before the holding-move timer
- **THEN** no cooldown is recorded and no release is requested

#### Scenario: Start Activity run twice
- **WHEN** the Activity that starts the cooldown runs again for the same Exchange, a day later
- **THEN** the Exchange is as after its first run and the Activity answers the same end

#### Scenario: Start refused in another Stage
- **WHEN** the Activity that starts the cooldown runs for an Exchange in `SWEEP_TRIGGERED`, or for an Expired Exchange whose late-deposit window has not ended
- **THEN** it records nothing and fails, and is retried

#### Scenario: Cooldown after the move to the holding wallet
- **WHEN** the Workflow applies the result of the Posting of an unclaimed deposit's move to the holding wallet
- **THEN** the Exchange stays in `HOLDING_POSTING_COMPLETED` or `HOLDING_POSTING_FAILED`, reads as Refund Pending, records a cooldown, and the Workflow still waits for the Refund Address

#### Scenario: Cooldown when the deposit is too small to move
- **WHEN** the holding-move timer finds the deposit no larger than twice the fee estimate
- **THEN** the Exchange is in `REFUND_UNAVAILABLE` and records a cooldown

### Requirement: The cooldown is configuration
The cooldown SHALL be read from `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, 7 days by default. The service SHALL refuse to start when it is not positive.

#### Scenario: Default cooldown
- **WHEN** `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN` is not set
- **THEN** the cooldown is 7 days

#### Scenario: Invalid cooldown
- **WHEN** `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN` is `PT0S`
- **THEN** the service does not start

### Requirement: The cooldown's end releases the Deposit Address through the outbox
When the cooldown's durable timer fires, no other transfer keeps the address and no extra deposit record of the Exchange keeps it, an Activity SHALL, in one transaction, record when the release was requested and publish through the outbox, keyed by the Exchange ID, custody-service's release request for the Exchange ID on its Deposit Address release topic. The Workflow SHALL then complete. Before the end, which a settled cooldown deposit may have moved later, the Activity SHALL record nothing, publish nothing and log at INFO, and the Workflow SHALL complete; the deposit's Workflow then releases the address. When an extra deposit record keeps the address at the end, the Activity SHALL instead hold the address for that record's transfer, request no release, and the Workflow SHALL complete.

#### Scenario: Cooldown ends
- **WHEN** an Exchange's cooldown of 7 days ends, on Temporal's time-skipping test environment, with no other transfer seen
- **THEN** one release request carrying the Exchange ID is published on `custody.deposit-address-releases.v1`, keyed by the Exchange ID, the Exchange records the time of the release, its Stage and Status are unchanged, and the Workflow completes

#### Scenario: Cooldown still running
- **WHEN** 6 days and 23 hours of an Exchange's 7-day cooldown have passed
- **THEN** no release request is published and the Workflow is still running

#### Scenario: Release asked for before the end
- **WHEN** the Activity that releases the address runs for an Exchange whose cooldown has not ended, and a settled cooldown deposit moved its end
- **THEN** the Exchange is unchanged, nothing is published, an INFO line says the end has not come, and the Activity completes

#### Scenario: Worker clock behind the timer
- **WHEN** the Activity that releases the address runs before the cooldown's end, and no cooldown deposit moved the end
- **THEN** the Activity fails without changing the Exchange, and its retry releases the address once the end has come

#### Scenario: End moved by a cooldown deposit
- **WHEN** the Activity that releases the address runs for an Exchange whose cooldown end a settled cooldown deposit moved later
- **THEN** the Exchange is unchanged, nothing is published, and the Workflow completes

#### Scenario: An extra deposit is open at the end
- **WHEN** the cooldown ends while an extra deposit record of the Exchange keeps the address, one the Exchange's Workflow never received a report of
- **THEN** the Exchange records the address as held for that record's transfer, no release request is published, and the Workflow completes

### Requirement: Each address is released once
Run again for an Exchange whose release was requested, the Activity that releases the address SHALL change nothing and publish nothing.

#### Scenario: Release Activity run twice
- **WHEN** the Activity that releases the address runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one release request was published

### Requirement: Another transfer keeps the address for an operator
A deposit report that reaches the Exchange's Workflow for a transfer other than the Exchange's recorded deposit, in the Exchange's own Asset, with no extra deposit record and not dropped since, SHALL keep the address. Since such a transfer now opens a cooldown deposit when it is notified, this covers only a report the Workflow reads between the late-deposit window's end and the cooldown's start. When the cooldown ends, or at once when the report arrives during it, an Activity SHALL record that transfer on the cooldown, request no release, and log at ERROR, with the Exchange ID and the transfer ID, that an operator must return the deposit. The Workflow SHALL then complete. A transfer that has an extra deposit record never keeps the address this way.

#### Scenario: Report read before the cooldown started
- **WHEN** the Workflow of an Expired Exchange, between its late-deposit window's end and its cooldown's start, reads a deposit report of a new transfer `T2` in its own Asset
- **THEN** the Exchange records `T2` as keeping the address, no release request is published, an ERROR line names the Exchange ID and `T2`, and the Workflow completes

#### Scenario: Deposit during the cooldown
- **WHEN** a Finished Exchange in its cooldown receives a deposit notification of a new transfer `T2` in its own Asset
- **THEN** a cooldown deposit record is opened for `T2`, which keeps the address until it is settled, and the Exchange's Workflow does not record `T2` as keeping the address

#### Scenario: Deposit later than 7 days after expiry
- **WHEN** an Expired Exchange whose late-deposit window has ended receives a deposit notification in its own Asset during its cooldown
- **THEN** the deposit is not recorded as the Exchange's deposit, the Exchange stays Expired, a cooldown deposit record is opened for it, and no release request is published while it keeps the address

#### Scenario: Other transfer reported while the deposit was confirming
- **WHEN** the Workflow receives a deposit report of another transfer `T2` in the Exchange's Asset while the Exchange's deposit `T1` is still confirming, `T2` is not reported again, and `T1` then reaches its confirmations
- **THEN** `T2` gets an extra deposit record when `T1` is confirmed, and does not keep the address through `transfersKeepingTheAddress`

#### Scenario: Late transfer the Expired Exchange did not take
- **WHEN** the Workflow of an Expired Exchange receives, inside its late-deposit window, a deposit report it does not take as its deposit because it is in another Asset, and the window then ends
- **THEN** the Exchange stays Expired, the transfer has an extra deposit record and does not keep the address through `transfersKeepingTheAddress`, and the address is held for the record at the cooldown's end while it counts as open

#### Scenario: Transfer dropped before the cooldown ends
- **WHEN** a cooldown deposit is dropped before it is posted, during the cooldown
- **THEN** it no longer keeps the address, and the address is released when the cooldown ends

#### Scenario: Second deposit before the cooldown
- **WHEN** the Workflow of an Exchange whose deposit is confirmed receives a deposit report of another transfer in its own Asset while the payout is in flight, and the Exchange then reaches Finished
- **THEN** that transfer has an extra deposit record, does not keep the address through `transfersKeepingTheAddress`, and the address is held for the record at the cooldown's end while it counts as open

#### Scenario: Report of the Exchange's own deposit
- **WHEN** the Workflow in the cooldown receives another report of the transfer recorded as the Exchange's deposit
- **THEN** it is ignored and the address is released when the cooldown ends

#### Scenario: Hold Activity run twice
- **WHEN** the Activity that records the transfer keeping the address runs again for the same Exchange
- **THEN** the Exchange is as after its first run, nothing is published, and no release is requested later

### Requirement: The release asks for no result
The release request SHALL carry the Exchange ID as its idempotent reference and SHALL NOT be waited for: no result is consumed and no timeout applies (ADR-0029). custody-service's consumer frees the address once, never one assigned to another Exchange since, and dead-letters a request it cannot apply, for an operator.

#### Scenario: Nothing waited for
- **WHEN** the release request is published
- **THEN** the Workflow completes without waiting for any signal

### Requirement: Business tests play the cooldown
The business tests SHALL run the cooldown on the Temporal dev server with a cooldown of a few seconds, and SHALL assert on the release request exchange-service publishes on custody-service's release topic, on what the public API answers and on the Status topic.

#### Scenario: Expired Exchange's address released end to end
- **WHEN** a business test creates an Exchange with a deposit window, a late-deposit window and a cooldown of a few seconds each, and sends no deposit
- **THEN** the public API answers Expired, and one release request carrying the Exchange ID, keyed by it, is published on `custody.deposit-address-releases.v1`

#### Scenario: Finished Exchange's address released end to end
- **WHEN** a business test plays an Exchange to Finished, its payout Posting recorded, with a cooldown of a few seconds
- **THEN** the public API answers Finished, no Status change follows Finished, and one release request carrying the Exchange ID is published

#### Scenario: Deposit during the cooldown end to end
- **WHEN** a business test plays a deposit notification of a new transfer to an Exchange in its cooldown
- **THEN** no release request carrying the Exchange ID is published within twice the cooldown, and the public API answers as before the deposit
