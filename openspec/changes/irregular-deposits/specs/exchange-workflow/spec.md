# Spec Delta

## ADDED Requirements

### Requirement: The Guest-facing Status is the Stage's Status unless an extra deposit is open
The Exchange's Status SHALL be its Stage's Status, except while an extra deposit record counts as open, when it SHALL be Verifying. The guest read SHALL then also answer `ownStatus`, the Stage's Status, and omit it otherwise. Decisions that depend on the Exchange's own progress (the approval answer, the Refund Address, notices, the late-deposit fit) SHALL use the Stage's Status. Every Stage still maps to exactly one Status.

#### Scenario: Awaiting Approval under the overlay
- **WHEN** an Exchange in `AWAITING_APPROVAL` has an open extra deposit record
- **THEN** the guest read answers Status Verifying, `verifyingReason` `IRREGULAR_DEPOSIT`, `ownStatus` Awaiting Approval and its `approval`, and the Guest's approval is accepted

#### Scenario: No overlay
- **WHEN** an Exchange has no extra deposit record counting as open
- **THEN** the guest read answers its Stage's Status and no `ownStatus`

#### Scenario: Screening hold and overlay
- **WHEN** an Exchange in `DEPOSIT_HELD` also has an open extra deposit record
- **THEN** it reads Verifying with `verifyingReason` `DEPOSIT_SCREENING`
