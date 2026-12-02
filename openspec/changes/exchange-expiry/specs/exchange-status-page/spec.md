# Spec Delta

## MODIFIED Requirements

### Requirement: Opened with the Exchange ID alone, the page is read-only
Opened with only the Exchange ID, the page SHALL offer no action on the Exchange and SHALL say that acting on the Exchange needs the private link saved when it was created or the link in our email (ADR-0009). A link that leaves the page to start a new Exchange is not an action on this one. The page SHALL NOT read, store or send an action secret.

#### Scenario: Read-only notice
- **WHEN** a Guest opens `/exchanges/{exchangeId}` for an Exchange that exists
- **THEN** the page shows the Status, no button or form, and says the saved private link or the link in our email is needed to act on the Exchange

## ADDED Requirements

### Requirement: Expired shows a way to start a new Exchange
In Expired, the page SHALL say that no deposit arrived before the deadline, so the Exchange has expired, and SHALL link to the exchange form with the Exchange's pair already chosen, so the Guest can start a new Exchange. It SHALL show no deposit instructions and SHALL keep reading the Exchange, which a late deposit can still move. Outside Expired it SHALL show neither the notice nor the link.

#### Scenario: Expired
- **WHEN** exchange-service answers Expired for an Exchange that sends BTC for ETH
- **THEN** the page shows the Status "Expired", says no deposit arrived before the deadline, links "Start a new Exchange" to `/?send=btc&receive=eth`, and shows no Deposit Address

#### Scenario: Not Expired
- **WHEN** exchange-service answers Waiting
- **THEN** the page shows no link to start a new Exchange

#### Scenario: Late deposit after Expired
- **WHEN** the page shows Expired and exchange-service then answers Confirming
- **THEN** the page shows Confirming without a reload and no longer shows the link to start a new Exchange
