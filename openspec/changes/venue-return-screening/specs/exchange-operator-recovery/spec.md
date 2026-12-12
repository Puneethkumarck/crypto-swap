## MODIFIED Requirements

### Requirement: The return withdraws the deposit to the Refund Address with no Margin
A return with a Refund Address on file SHALL first screen that address (refund-screening). Once screening proceeds, it SHALL move the Exchange to `VENUE_RETURN_TRIGGERED`, Status Failed, `failedReason` `EXCHANGE_FAILED`. It SHALL publish a `WithdrawCommand` to `venue-withdraw-commands` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, for the swept amount rounded down to the Asset's decimals and at most 8, in the send Asset, to the Refund Address. A Workflow started before the screening was added SHALL request the return at once, as before.

#### Scenario: Return of a BTC deposit
- **WHEN** a swept deposit of 0.5 BTC is returned with Refund Address `bc1qrefund`, and screening proceeds
- **THEN** venue-service is sent a withdrawal of 0.5 BTC to `bc1qrefund` under `{exchangeId}:VENUE_RETURN_TRIGGERED`, and the Exchange reads Failed with `failedReason` `EXCHANGE_FAILED`

#### Scenario: More decimals than a withdrawal takes
- **WHEN** a swept deposit of 0.123456789012 ETH is returned
- **THEN** the withdrawal is of 0.12345678 ETH, and the rest stays owed to the Guest in the Ledger

### Requirement: The return's result is applied
A completed withdrawal under the return's reference SHALL record the hash, the network fee the Venue took from the amount and the amount received, and SHALL move the Exchange to `VENUE_RETURN_COMPLETED`, Status Refunded. A failed one, or `EXCHANGE_PAYOUT_TIMEOUT` passed, SHALL move it to `VENUE_RETURN_FAILED`, Status Failed with `delayed` true, where a retry is offered. The retry of a failed return SHALL screen the Refund Address on file first and send to it under the next attempt's reference (refund-screening); the retry of a timed-out return SHALL repeat the same withdrawal.

#### Scenario: Return completed
- **WHEN** venue-service reports the return completed with hash `abc` and fee 0.0001 BTC on 0.5 BTC
- **THEN** the Exchange reads Refunded, and the guest read's `refund` is `REFUNDED` with 0.4999 BTC and hash `abc`

#### Scenario: Return failed, then retried
- **WHEN** venue-service reports the return failed, an operator's retry is carried out and screening proceeds
- **THEN** venue-service is sent the withdrawal again under `{exchangeId}:VENUE_RETURN_TRIGGERED:2`

### Requirement: An operator's Refund Address sends the waiting return at once
In `VENUE_RETURN_ADDRESS_MISSING`, a Refund Address set through `POST /ops/v1/exchanges/{exchangeId}/refund-address` SHALL become the Exchange's Refund Address, replacing any held Guest address. It SHALL signal the Workflow, which SHALL screen it (refund-screening) and, once screening proceeds, request the return to it.

#### Scenario: Operator sets the address
- **WHEN** an operator sets Refund Address `bc1qrefund` on an Exchange in `VENUE_RETURN_ADDRESS_MISSING`, and screening proceeds
- **THEN** the return is requested to `bc1qrefund` and the Exchange reads Failed
