# Spec Delta

## ADDED Requirements

### Requirement: An irregular deposit keeps the Guest's own page usable
When the Exchange reads Verifying with `verifyingReason` `IRREGULAR_DEPOSIT`, the status page SHALL say that a deposit that does not belong to this Exchange is being handled by our team and how to contact support, naming no figure. It SHALL show the panels of the Exchange's `ownStatus` as it would without the overlay: the deposit instructions, the approval, the Refund Address form, the payout, the refund.

#### Scenario: Irregular deposit while Awaiting Approval
- **WHEN** the page shows an Exchange reading Verifying with reason `IRREGULAR_DEPOSIT`, `ownStatus` Awaiting Approval and an `approval`, holding the action secret
- **THEN** it shows the irregular-deposit notice and the Approve and Decline buttons

#### Scenario: Irregular deposit while Waiting
- **WHEN** the page shows an Exchange reading Verifying with reason `IRREGULAR_DEPOSIT` and `ownStatus` Waiting
- **THEN** it shows the irregular-deposit notice and the deposit instructions with the network
