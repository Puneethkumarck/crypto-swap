# Spec Delta

## ADDED Requirements

### Requirement: The Exchange view lists its extra deposits
The Ops Console's Exchange view SHALL list each extra deposit with its ID, transfer ID, transaction hash, amount and Asset, confirmations reached and needed, state, whether it counts as open, whether it is below the minimum, whether it is delayed, and its return when one was ordered: attempt, destination, amount sent, amount withheld, state and hash. The view SHALL also answer the Exchange's own Status beside its Status.

#### Scenario: Exchange with an extra deposit
- **WHEN** an operator views an Exchange that has one extra deposit waiting for a return order
- **THEN** the answer lists it with its state `DEPOSIT_POSTING_COMPLETED`, counting as open, and no return

### Requirement: Searching by Verifying finds Exchanges under the overlay
`GET /ops/v1/exchanges?status=VERIFYING` SHALL match every Exchange whose Status reads Verifying, those with an open extra deposit record included. A search by another Status SHALL match only Exchanges whose Status reads it.

#### Scenario: Search by Verifying
- **WHEN** an Exchange in Exchanging has an open extra deposit record, and an operator searches by Status Verifying and by Status Exchanging
- **THEN** it is in the first answer, with Status Verifying, and not in the second
