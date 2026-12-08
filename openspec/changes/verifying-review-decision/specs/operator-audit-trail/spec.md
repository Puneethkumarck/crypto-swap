## ADDED Requirements

### Requirement: A review and a KYC link are read under their Exchange
The actions SHALL include `RELEASE_FROM_REVIEW`, `REFUND_FROM_REVIEW` and `LINK_KYC_DOCUMENT`, each recorded against subject type `EXCHANGE` and the Exchange ID, with the operator and the reason given. `GET /ops/v1/operator-actions?subjectType=EXCHANGE&subject=<exchangeId>` SHALL read them. Neither the document reference nor anything of the screening SHALL be part of the action. A review decision's action SHALL be recorded in the transaction that changes the Exchange (ADR-0026), and a KYC link's action once compliance-service has recorded the link.

#### Scenario: Release read back
- **WHEN** operator `ops-alice` released a held Exchange with reason `Source of funds checked`, and an operator reads `subjectType=EXCHANGE&subject=<its Exchange ID>`
- **THEN** the answer lists one action `RELEASE_FROM_REVIEW` by `ops-alice` with that reason

#### Scenario: Refund and KYC link read back
- **WHEN** an operator linked a KYC document to an Exchange and then refunded it
- **THEN** the answer lists `REFUND_FROM_REVIEW` and then `LINK_KYC_DOCUMENT`, newest first

#### Scenario: Decision whose record cannot be written
- **WHEN** the operator action of a review decision cannot be written
- **THEN** the Exchange is still in `DEPOSIT_HELD` and no signal is scheduled

### Requirement: An action keyed by its request is recorded once
An operator action MAY carry the `Idempotency-Key` of the request that took it. At most one action SHALL be recorded per action, subject and key, and a second attempt to record the same SHALL record nothing and fail nothing. Actions with no key SHALL be recorded as before. The key SHALL not be part of what the read answers.

#### Scenario: Same KYC link recorded twice
- **WHEN** the `LINK_KYC_DOCUMENT` action for an Exchange under key `kyc-1` is recorded twice
- **THEN** the trail holds one such action

#### Scenario: Same key, another Exchange
- **WHEN** `LINK_KYC_DOCUMENT` actions under key `kyc-1` are recorded for two Exchanges
- **THEN** the trail holds one for each
