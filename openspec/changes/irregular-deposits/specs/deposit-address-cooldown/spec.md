# Spec Delta

## MODIFIED Requirements

### Requirement: The cooldown's end releases the Deposit Address through the outbox
When the cooldown's durable timer fires, no other transfer keeps the address and no extra deposit record of the Exchange counts as open, an Activity SHALL, in one transaction, record when the release was requested and publish through the outbox, keyed by the Exchange ID, custody-service's release request for the Exchange ID on its Deposit Address release topic. The Workflow SHALL then complete. Before the end the Activity SHALL record nothing and fail, and be retried. When an extra deposit record counts as open at the end, the Activity SHALL instead hold the address for that record's transfer, request no release, and the Workflow SHALL complete.

#### Scenario: Cooldown ends
- **WHEN** an Exchange's cooldown of 7 days ends, on Temporal's time-skipping test environment, with no other transfer seen
- **THEN** one release request carrying the Exchange ID is published on `custody.deposit-address-releases.v1`, keyed by the Exchange ID, the Exchange records the time of the release, its Stage and Status are unchanged, and the Workflow completes

#### Scenario: Cooldown still running
- **WHEN** 6 days and 23 hours of an Exchange's 7-day cooldown have passed
- **THEN** no release request is published and the Workflow is still running

#### Scenario: Release asked for before the end
- **WHEN** the Activity that releases the address runs for an Exchange whose cooldown has not ended
- **THEN** the Exchange is unchanged, nothing is published, and the Activity fails and is retried

#### Scenario: An extra deposit is open at the end
- **WHEN** the cooldown ends while an extra deposit record of the Exchange counts as open, one the Exchange's Workflow never received a report of
- **THEN** the Exchange records the address as held for that record's transfer, no release request is published, and the Workflow completes

### Requirement: Another transfer keeps the address for an operator
A deposit report of a transfer other than the Exchange's recorded deposit, in the Exchange's own Asset, with no extra deposit record and not dropped since, SHALL keep the address. It is received once the Stage's own Status is Finished, Refunded, or Expired with its late-deposit window ended (#168 refunds it). When the cooldown ends, or at once when the report arrives during it, an Activity SHALL record that transfer on the cooldown, request no release, and log at ERROR, with the Exchange ID and the transfer ID, that an operator must return the deposit. The Workflow SHALL then complete. A transfer that has an extra deposit record never keeps the address this way.

#### Scenario: Deposit during the cooldown
- **WHEN** the Workflow of a Finished Exchange in its cooldown receives a deposit report of a new transfer `T2` in its own Asset
- **THEN** the Exchange records `T2` as keeping the address, no release request is published, an ERROR line names the Exchange ID and `T2`, and the Workflow completes

#### Scenario: Deposit later than 7 days after expiry
- **WHEN** the Workflow of an Expired Exchange whose late-deposit window has ended receives a deposit report in its own Asset during its cooldown
- **THEN** the deposit is not recorded as the Exchange's deposit, the Exchange stays Expired, it records the transfer as keeping the address, and no release request is published

#### Scenario: Second deposit before the cooldown
- **WHEN** the Workflow of an Exchange whose deposit is confirmed receives a deposit report of another transfer in its own Asset while the payout is in flight, and the Exchange then reaches Finished
- **THEN** that transfer has an extra deposit record, does not keep the address through `transfersKeepingTheAddress`, and the address is held for the record at the cooldown's end while it counts as open

#### Scenario: Other transfer reported while the deposit was confirming
- **WHEN** the Workflow receives a deposit report of another transfer `T2` in the Exchange's Asset while the Exchange's deposit `T1` is still confirming, `T2` is not reported again, and `T1` then reaches its confirmations
- **THEN** `T2` gets an extra deposit record when `T1` is confirmed, and does not keep the address through `transfersKeepingTheAddress`

#### Scenario: Late transfer the Expired Exchange did not take
- **WHEN** the Workflow of an Expired Exchange receives, inside its late-deposit window, a deposit report it does not take as its deposit because it is in another Asset, and the window then ends
- **THEN** the Exchange stays Expired, the transfer has an extra deposit record and does not keep the address through `transfersKeepingTheAddress`, and the address is held for the record at the cooldown's end while it counts as open

#### Scenario: Report of the Exchange's own deposit
- **WHEN** the Workflow in the cooldown receives another report of the transfer recorded as the Exchange's deposit
- **THEN** it is ignored and the address is released when the cooldown ends

#### Scenario: Transfer dropped before the cooldown ends
- **WHEN** a deposit report of another transfer in the Exchange's Asset arrives during the cooldown, and custody-service drops that transfer before the cooldown ends
- **THEN** the transfer does not keep the address, and the address is released when the cooldown ends

#### Scenario: Hold Activity run twice
- **WHEN** the Activity that records the transfer keeping the address runs again for the same Exchange
- **THEN** the Exchange is as after its first run, nothing is published, and no release is requested later
