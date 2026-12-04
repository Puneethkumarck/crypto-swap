## MODIFIED Requirements

### Requirement: A tradable remainder is re-priced with a further Venue Order
After order `n` completes, and its Posting is recorded when it has one, an Activity SHALL request Venue Order `n + 1` when order `n` left a tradable remainder. Order `n + 1` sells that remainder alone, under the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:{n+1}`, and the Exchange moves to `VENUE_ORDER_TRIGGERED` again. Conversion SHALL end when an order leaves no tradable remainder: no further order is requested, and the payout follows (exchange-payout).

#### Scenario: Partly filled order re-priced
- **WHEN** Venue Order 1 of 2 ETH sold 1.2 ETH with a tradable remainder of 0.8 ETH, and its Posting is recorded
- **THEN** Venue Order 2 is requested for 0.8 ETH with the reference `{exchangeId}:VENUE_ORDER_TRIGGERED:2`

#### Scenario: Conversion ends
- **WHEN** Venue Order 2 fills the 0.8 ETH and its Posting is recorded
- **THEN** no third order is requested, and the payout is requested

#### Scenario: Request of the next order run twice
- **WHEN** the Activity that requests Venue Order 2 runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, and one request for order 2 was published

### Requirement: The Status stays Exchanging throughout the conversion
Every Venue Order and fill Posting Stage SHALL read as Exchanging. No Stage change of the conversion SHALL publish a Status change.

#### Scenario: No Status published
- **WHEN** an Exchange goes through two Venue Orders and their Postings
- **THEN** it reads as Exchanging throughout and no Status change is published after the one to Exchanging until the payout is requested

### Requirement: Business tests play the conversion as events
The business tests SHALL take an Exchange through the sweep Posting, then read each Venue Order request exchange-service publishes and publish venue-service's result. They SHALL read each fill Posting request and publish ledger-service's result, each as the acting service would. They SHALL assert on what the public API answers, the requests published and the Status topic.

#### Scenario: Partly filled order re-priced end to end
- **WHEN** a business test plays Venue Order 1 partly filled with a tradable remainder, its Posting, then Venue Order 2 filled with a leftover finer than the step, and its Posting
- **THEN** two Venue Order requests and two Posting requests were published with the references and entries above
- **AND** the next request published is the payout's withdrawal, and no Status change was published between the one to Exchanging and the one to Sending

#### Scenario: Failed order end to end
- **WHEN** a business test publishes a failed result for Venue Order 1
- **THEN** the public API answers Exchanging with `delayed` true and no Posting request is published for the order
