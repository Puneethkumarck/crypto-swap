## ADDED Requirements

### Requirement: A notice with a token says its link works for a limited time
An approval-needed or Refund-Address-needed notice SHALL say that its link works for a limited time, without naming the lifetime, and that after that the private link the Guest saved when creating the Exchange still works.

#### Scenario: Token link's limited time
- **WHEN** an approval-needed or Refund-Address-needed notice is sent
- **THEN** its text says the link works for a limited time, names no lifetime, and points to the saved private link for after that
