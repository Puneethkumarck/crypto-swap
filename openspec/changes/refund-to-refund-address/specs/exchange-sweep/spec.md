## MODIFIED Requirements

### Requirement: A clear deposit is swept to the Venue's funding address
After a proceed decision, once the amount received is found within the pair's limits (exchange-refund), an Activity SHALL read the Venue's funding address for the deposit's Asset from venue-service, then in one transaction through the outbox move the Exchange to `SWEEP_TRIGGERED`, record its sweep transfer and publish a sweep request to custody-service, keyed by the Exchange ID: purpose `SWEEP_TO_VENUE`, the Asset, the amount received, the funding address and the reference `{exchangeId}:SWEEP_TRIGGERED`. An amount received outside the pair's limits SHALL NOT be swept.

#### Scenario: Sweep requested
- **WHEN** the Workflow of a BTC Exchange whose 0.5 BTC deposit was screened receives proceed for its screening reference, the pair's limits are 0.0001 to 100 BTC, and venue-service gives the funding address `F` for BTC
- **THEN** one transfer request is published on custody-service's transfer request topic, keyed by the Exchange ID, with purpose `SWEEP_TO_VENUE`, the Exchange ID, BTC, 0.5, destination `F` and the reference `{exchangeId}:SWEEP_TRIGGERED`

#### Scenario: Amount received other than the amount to send, within the limits
- **WHEN** a BTC Exchange created to send 0.5 BTC receives 0.49 BTC, within the pair's limits, and screening lets it proceed
- **THEN** the sweep request is for 0.49 BTC, the amount received

#### Scenario: Amount outside the limits not swept
- **WHEN** the amount received is above the pair's maximum
- **THEN** no sweep request is published and venue-service is not asked for the funding address

#### Scenario: Funding address read for the deposit's Asset
- **WHEN** the sweep of a USDT Exchange is requested
- **THEN** venue-service is asked for the funding address of USDT, and the request names that address

#### Scenario: Venue unavailable for a while
- **WHEN** venue-service cannot give the funding address (it answers 503, or does not answer) and then gives it on a later attempt
- **THEN** no Stage changes and nothing is published until it answers, and the sweep is then requested as above

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the sweep runs again for the same Exchange
- **THEN** the Exchange and the outbox are as after its first run, one transfer request was published, and venue-service is not asked again
