## MODIFIED Requirements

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
