# Spec Delta

## MODIFIED Requirements

### Requirement: The first deposit moves the Exchange to Confirming
When the Workflow of a Waiting Exchange, or of an Expired Exchange within its late-deposit window, receives a deposit in the Asset the Exchange expects, an Activity SHALL record the deposit on the Exchange (transfer ID, transaction hash, amount received, confirmations reached and required) and SHALL move the Exchange to Status Confirming, in one transaction with the Status change's outbox entry. From there a late deposit is processed like any other.

#### Scenario: Deposit seen
- **WHEN** a deposit notification reports 0.5 BTC with 0 confirmations for a Waiting Exchange that sends BTC
- **THEN** the Exchange reads as Confirming, with the deposit's transaction hash, 0.5 BTC received, 0 confirmations reached and 2 needed

#### Scenario: Amount differs from the amount to send
- **WHEN** the deposit's amount differs from the Exchange's amount to send
- **THEN** the Exchange records the amount actually received and moves to Confirming

#### Scenario: Deposit after the deadline
- **WHEN** a deposit notification arrives after the Exchange's deposit deadline has passed and the Exchange reads as Expired, within its late-deposit window
- **THEN** the Exchange reads as Confirming with the deposit, and one Status change to Confirming is published after the one to Expired

#### Scenario: Late deposit in another Asset
- **WHEN** an Expired Exchange that sends BTC receives a deposit notification in ETH within its late-deposit window
- **THEN** the Exchange stays Expired and records no deposit
