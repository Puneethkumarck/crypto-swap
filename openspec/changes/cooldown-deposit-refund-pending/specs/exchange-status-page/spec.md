## ADDED Requirements

### Requirement: The guest read lists the later deposits
The guest read SHALL carry `laterDeposits`: each cooldown deposit of the Exchange whose Posting was requested and that is not below the minimum, oldest first, with its amount and Asset, when it was received, and its refund state: `CHECKING` while it is screened or under review (never why), `NO_REFUND_ADDRESS` while it waits for a Refund Address with none on file and none held, `ADDRESS_HELD` while the Exchange holds one for an operator, `REFUNDING` from the moment an address serves it until its refund is posted or while a move or an operator stop is under way, `REFUNDED` once its refund is posted, with the amount sent and the transaction hash, and `NOTHING_TO_REFUND` when it settled with nothing to refund. A closed or dropped deposit SHALL be left out. The list SHALL be empty, and left out of the body, when there is none.

#### Scenario: A refunded later deposit
- **WHEN** a Finished Exchange's 0.01 BTC cooldown deposit was refunded as 0.0099 BTC with hash `0xrefund`
- **THEN** the guest read answers Finished with one later deposit of 0.01 BTC, refund state `REFUNDED`, amount 0.0099 BTC and hash `0xrefund`

#### Scenario: Under review
- **WHEN** a cooldown deposit is held by screening
- **THEN** its refund state is `CHECKING` and the body names no screening, review or report

### Requirement: The status page lists the later deposits and asks for a Refund Address under the overlay
The status page SHALL list `laterDeposits` under the Exchange, each with its amount, when it was received and one line for its refund state: being checked; waiting for a Refund Address; your Refund Address is being checked (for `ADDRESS_HELD`); being returned to your Refund Address; returned, with the amount and the transaction hash and that network fees were deducted; or too small to return after network fees. While the Exchange reads Refund Pending and a later deposit is `NO_REFUND_ADDRESS`, the page SHALL show the Refund Address form, whatever `ownStatus` is, above the Exchange's own details for that `ownStatus` (a Finished Exchange still shows its payout).

#### Scenario: Form under a Finished Exchange
- **WHEN** the guest read answers Refund Pending with `ownStatus` Finished and one later deposit `NO_REFUND_ADDRESS`
- **THEN** the page shows the Refund Address form, the later deposit waiting for a Refund Address, and the Exchange's payout

#### Scenario: Returned deposit listed
- **WHEN** the guest read answers Finished with a later deposit `REFUNDED`
- **THEN** the page lists it as returned with its amount and transaction hash, and shows no form
