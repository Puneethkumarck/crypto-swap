## ADDED Requirements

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
