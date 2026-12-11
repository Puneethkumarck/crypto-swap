## ADDED Requirements

### Requirement: The Exchange view shows a held Refund Address
`GET /ops/v1/exchanges/{exchangeId}` SHALL answer `heldRefundAddress`, the Guest's Refund Address held for an operator after the move to the holding wallet or while a return from the Venue waits, and null when none is held.

#### Scenario: Address held
- **WHEN** an operator views an Exchange in `HOLDING_POSTING_COMPLETED` holding `bc1qlate`
- **THEN** the answer has `heldRefundAddress` `bc1qlate` and `refundAddress` null

#### Scenario: Nothing held
- **WHEN** an operator views an Exchange holding no address
- **THEN** `heldRefundAddress` is null
