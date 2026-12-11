# Spec Delta

## ADDED Requirements

### Requirement: Notices are decided from the Exchange's own Status
The Notifier SHALL decide whether a notice is due from the Exchange's own Status, its Stage's Status, so that a Status record that reads Verifying for an open extra deposit still sends the approval, Refund Address and Finished notices the Exchange's own progress calls for, each at most once.

#### Scenario: Payout under the overlay
- **WHEN** an Exchange with an email and an open extra deposit record completes its payout, and its Status record reads Verifying
- **THEN** one Finished email is sent, and none again when the last record closes and a Finished record is published
