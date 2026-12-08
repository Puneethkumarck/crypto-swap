## ADDED Requirements

### Requirement: A refund after a review says why
Wherever the page shows why an Exchange cannot complete (Failed and Refund Pending), `failedReason` `REVIEW_REFUSED` SHALL read that after a review the deposit cannot be exchanged and is returned. The refund's state SHALL be shown as for any refund. The page SHALL name no screening vendor, result or figure.

#### Scenario: Refund after a review, in flight
- **WHEN** exchange-service answers Failed with `failedReason` `REVIEW_REFUSED` and a refund `REFUNDING` of 0.4999 BTC
- **THEN** the page says that after a review the deposit cannot be exchanged and is being returned, with the amount sent

#### Scenario: Refund after a review, no Refund Address
- **WHEN** exchange-service answers Refund Pending with `failedReason` `REVIEW_REFUSED` and a refund `NO_REFUND_ADDRESS`, opened with the private link
- **THEN** the page gives the review as the reason and shows the Refund Address form

#### Scenario: Verifying still tells the Guest how to send documents
- **WHEN** exchange-service answers Verifying with the reason `DEPOSIT_SCREENING`
- **THEN** the page says how to send documents to support by email and links an email whose subject carries the Exchange ID
