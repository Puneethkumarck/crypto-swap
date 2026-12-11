## MODIFIED Requirements

### Requirement: Verifying shows its reason and how to contact support
In Verifying the page SHALL say why the Exchange is held, from the reason exchange-service answers, and SHALL say how to contact support: by email to the support address, quoting the Exchange ID, with a link that opens a message to support carrying the Exchange ID. It SHALL name no screening vendor, result or figure. For a later deposit under review (`DEPOSIT_REVIEW`) it SHALL say only that the deposit is under review: not why, not that compliance or screening is involved, and not what will happen to it. Outside Verifying it SHALL show none of this.

#### Scenario: Deposit held by screening
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page shows the Status Verifying, says the deposit is held for a compliance review before anything moves, and links an email to support whose subject carries the Exchange ID

#### Scenario: Later deposit under review
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_REVIEW` and `ownStatus` Finished
- **THEN** the page says a later deposit to this address is under review, names no compliance review, screening, refund or return, and links an email to support whose subject carries the Exchange ID

#### Scenario: Unknown reason
- **WHEN** exchange-service answers Verifying with a reason the page does not know, or with none
- **THEN** the page says the Exchange is held for a review and shows how to contact support, rather than breaking

#### Scenario: Not Verifying
- **WHEN** the Exchange is Confirming
- **THEN** the page shows no review notice and no support link for it
