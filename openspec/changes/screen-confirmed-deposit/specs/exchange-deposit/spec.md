# Spec Delta

## MODIFIED Requirements

### Requirement: The Exchange stays in Confirming until the confirmations are reached
A later notification for the recorded transfer with more confirmations SHALL update the confirmations reached. While they are below the required count the Exchange SHALL stay in Confirming. Once they reach it, the Exchange SHALL record that its deposit is confirmed, still in Status Confirming until screening is done (exchange-deposit-screening), and its Workflow SHALL wait for no more deposit notifications.

#### Scenario: Confirmations rise
- **WHEN** an Exchange in Confirming with 0 of 12 confirmations receives a notification of the same transfer with 5
- **THEN** it reads as Confirming with 5 of 12 confirmations and publishes no Status change

#### Scenario: Confirmations reached
- **WHEN** an Exchange in Confirming with 5 of 12 confirmations receives a notification of the same transfer with 12
- **THEN** it reads as Confirming with 12 of 12 confirmations, its deposit is confirmed, and no Status change is published

#### Scenario: Reached at first sight
- **WHEN** a Waiting Exchange's first deposit notification already has the required confirmations
- **THEN** the Exchange moves to Confirming with its deposit confirmed, and one Status change to Confirming is published

#### Scenario: Notification after confirmation
- **WHEN** a notification with more confirmations arrives after the deposit is confirmed, whether it is being screened, screened or held
- **THEN** nothing changes

## ADDED Requirements

### Requirement: A confirmed deposit is recorded in the Ledger as owed to the Guest
When an Exchange's deposit is confirmed, the same transaction SHALL publish a Posting request to ledger-service through the outbox, keyed by the Exchange ID, with the reference `{exchangeId}:DEPOSIT_CONFIRMED`, the description `Deposit received`, and two entries in the deposit's Asset for the amount received: a debit of `CUSTODY` and a credit of `OWED_TO_GUESTS`. exchange-service SHALL NOT wait for the Posting's result.

#### Scenario: Deposit-received Posting
- **WHEN** a BTC Exchange's deposit of 0.5 BTC reaches its confirmations
- **THEN** one Posting request is published on ledger-service's request topic, keyed by the Exchange ID, with the reference `{exchangeId}:DEPOSIT_CONFIRMED`, a debit of `CUSTODY` 0.5 BTC and a credit of `OWED_TO_GUESTS` 0.5 BTC

#### Scenario: No Posting before confirmation
- **WHEN** an Exchange's deposit has fewer confirmations than it needs
- **THEN** no Posting request is published

#### Scenario: Redelivered notification posts once
- **WHEN** the deposit notification that confirmed a deposit is consumed again
- **THEN** no second Posting request is published
