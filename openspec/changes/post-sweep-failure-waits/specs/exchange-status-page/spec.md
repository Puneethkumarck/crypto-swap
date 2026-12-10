# Spec Delta

## ADDED Requirements

### Requirement: A delayed Exchanging or Sending Exchange says the funds are safe
When exchange-service answers Exchanging or Sending with `delayed` true, the taking-longer notice SHALL also say that the Guest's funds are safe. In any other Status the notice SHALL be as before.

#### Scenario: Delayed payout
- **WHEN** exchange-service answers Sending with `delayed` true
- **THEN** the page shows Sending and says the Exchange is taking longer than usual, that our team has been told, and that the funds are safe

#### Scenario: Delayed while confirming
- **WHEN** exchange-service answers Confirming with `delayed` true
- **THEN** the notice does not mention the funds

### Requirement: A return from the Venue says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `EXCHANGE_FAILED` SHALL read that the exchange could not be completed and the deposit is returned. The refund's state SHALL be shown as for any refund.

#### Scenario: Return in flight
- **WHEN** exchange-service answers Failed with `failedReason` `EXCHANGE_FAILED` and a refund `REFUNDING` of 0.5 BTC
- **THEN** the page says the exchange could not be completed and 0.5 BTC is being returned to the Refund Address

### Requirement: A held Refund Address says it is being checked
When exchange-service answers Refund Pending with refund state `ADDRESS_HELD`, the page SHALL say that the Refund Address was received and is being checked before the refund is sent. It SHALL show no Refund Address form.

#### Scenario: Address held
- **WHEN** a Guest opens the private link of an Exchange that exchange-service answers Refund Pending with a refund `ADDRESS_HELD`
- **THEN** the page says the Refund Address was received and is being checked, and shows no form
