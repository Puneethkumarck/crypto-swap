# Spec Delta

## ADDED Requirements

### Requirement: The Exchange view lists a return from the Venue
`GET /ops/v1/exchanges/{exchangeId}` SHALL list a return from the Venue as a transfer of kind `VENUE_RETURN`, after any sweep, from the Exchange's own copy. It SHALL carry its reference, the amount sent and the Refund Address, and its state. Once reported, it SHALL also carry the Venue's withdrawal reference, the hash, the network fee and the amount received, or the failure reason.

#### Scenario: Return completed
- **WHEN** an Exchange's sweep completed, its Venue Order failed and its return completed, and an operator views it
- **THEN** the transfers are the sweep and then the return, of kind `VENUE_RETURN`, to the Refund Address, with state `COMPLETED`, its hash, network fee and amount received

#### Scenario: Return failed
- **WHEN** the return failed
- **THEN** it is listed with state `FAILED` and the reason venue-service gave

### Requirement: A return from the Venue is found by its hash
`GET /ops/v1/exchanges?transactionHash=<hash>` SHALL also match the hash reported for an Exchange's return from the Venue, whole and ignoring letter case, as for its other transfers.

#### Scenario: Search by the return's hash
- **WHEN** an Exchange's return from the Venue completed with hash `0xABC` and an operator searches with `transactionHash=0xabc`
- **THEN** the answer lists that Exchange
