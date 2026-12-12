## MODIFIED Requirements

### Requirement: The guest read lists the later deposits
The guest read SHALL carry `laterDeposits`: each cooldown deposit of the Exchange whose Posting was requested and that is not below the minimum, oldest first, with its amount and Asset, when it was received, and its refund state: `CHECKING` while it is screened or under review (never why), `NO_REFUND_ADDRESS` while it waits for a Refund Address with none on file and none held, `ADDRESS_HELD` while the Exchange holds one for an operator, `REFUNDING` from the moment an address serves it until its refund is posted or while a move or an operator stop is under way, `REFUNDED` once its refund is posted, with the amount sent and the transaction hash, and `NOTHING_TO_REFUND` when it settled with nothing to refund. A closed or dropped deposit SHALL be left out. Each later deposit SHALL carry `delayed`, true while its refund is stopped for an operator and its refund state is `REFUNDING`: when the Refund Address screening held or refused the address, when that screening timed out, or when no network fee estimate came back or the estimate is not below the deposit (`REFUND_UNAVAILABLE`), each of which waits for an operator. It SHALL be false while the screening is merely awaited, and in every other state. It SHALL never say why the refund is stopped. The list SHALL be empty, and left out of the body, when there is none.

#### Scenario: A refunded later deposit
- **WHEN** a Finished Exchange's 0.01 BTC cooldown deposit was refunded as 0.0099 BTC with hash `0xrefund`
- **THEN** the guest read answers Finished with one later deposit of 0.01 BTC, refund state `REFUNDED`, amount 0.0099 BTC and hash `0xrefund`

#### Scenario: Under review
- **WHEN** a cooldown deposit is held by screening
- **THEN** its refund state is `CHECKING` and the body names no screening, review or report

#### Scenario: Refund Address screening stopped
- **WHEN** a cooldown deposit's Refund Address screening held or refused the address, or timed out
- **THEN** its refund state is `REFUNDING` with `delayed` true, and the body names no screening, hold or refusal

#### Scenario: No usable fee estimate
- **WHEN** no network fee estimate came back for a cooldown deposit's refund, or the estimate is not below the deposit
- **THEN** its refund state is `REFUNDING` with `delayed` true

#### Scenario: Screening awaited
- **WHEN** a cooldown deposit's Refund Address screening was requested and has not timed out
- **THEN** its refund state is `REFUNDING` with `delayed` false

### Requirement: The status page lists the later deposits and asks for a Refund Address under the overlay
The status page SHALL list `laterDeposits` under the Exchange, each with its amount, when it was received and one line for its refund state: being checked; waiting for a Refund Address; your Refund Address is being checked (for `ADDRESS_HELD`); being returned to your Refund Address; returned, with the amount and the transaction hash and that network fees were deducted; or too small to return after network fees. A later deposit with `delayed` true SHALL also say that its refund is taking longer than usual and that our team has been told, and nothing of why. While the Exchange reads Refund Pending and a later deposit is `NO_REFUND_ADDRESS`, the page SHALL show the Refund Address form, whatever `ownStatus` is, above the Exchange's own details for that `ownStatus` (a Finished Exchange still shows its payout).

#### Scenario: Form under a Finished Exchange
- **WHEN** the guest read answers Refund Pending with `ownStatus` Finished and one later deposit `NO_REFUND_ADDRESS`
- **THEN** the page shows the Refund Address form, the later deposit waiting for a Refund Address, and the Exchange's payout

#### Scenario: Returned deposit listed
- **WHEN** the guest read answers Finished with a later deposit `REFUNDED`
- **THEN** the page lists it as returned with its amount and transaction hash, and shows no form

#### Scenario: Delayed refund
- **WHEN** the guest read answers a later deposit `REFUNDING` with `delayed` true
- **THEN** the page lists it as being refunded and says its refund is taking longer than usual and our team has been told
