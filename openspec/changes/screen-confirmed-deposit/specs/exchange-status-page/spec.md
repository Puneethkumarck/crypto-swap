# Spec Delta

## ADDED Requirements

### Requirement: Verifying shows its reason and how to contact support
In Verifying the page SHALL say why the Exchange is held, from the reason exchange-service answers, and SHALL say how to contact support: by email to the support address, quoting the Exchange ID, with a link that opens a message to support carrying the Exchange ID. It SHALL name no screening vendor, result or figure. Outside Verifying it SHALL show none of this.

#### Scenario: Deposit held by screening
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page shows the Status Verifying, says the deposit is held for a compliance review before anything moves, and links an email to support whose subject carries the Exchange ID

#### Scenario: Unknown reason
- **WHEN** exchange-service answers Verifying with a reason the page does not know, or with none
- **THEN** the page says the Exchange is held for a review and shows how to contact support, rather than breaking

#### Scenario: Not Verifying
- **WHEN** the Exchange is Confirming
- **THEN** the page shows no review notice and no support link for it

### Requirement: A delayed Exchange says it is taking longer than usual
When exchange-service answers `delayed` true, the page SHALL say that the Exchange is taking longer than usual and that our team has been told, beside the Status it shows. When `delayed` is false or absent it SHALL NOT.

#### Scenario: Delayed
- **WHEN** exchange-service answers Confirming with `delayed` true
- **THEN** the page shows Confirming and says the Exchange is taking longer than usual and our team has been told

#### Scenario: Not delayed
- **WHEN** exchange-service answers Confirming with `delayed` false
- **THEN** the page shows no taking-longer notice
