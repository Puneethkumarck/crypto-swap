## ADDED Requirements

### Requirement: A return refused by screening is recorded
A return order whose destination screening does not clear SHALL record one operator action `RETURN_DESTINATION_REFUSED` with the ordering operator, the subject (subject type `EXCHANGE` and the Exchange ID for an extra deposit, `UNASSIGNED_DEPOSIT` and the deposit ID for an unassigned deposit), the order's reason and the time, although nothing else changes. Each refused attempt SHALL be recorded.

#### Scenario: Refused return read back
- **WHEN** a return of an unassigned deposit is refused by screening, and an operator reads `subjectType=UNASSIGNED_DEPOSIT&subject=<depositId>`
- **THEN** the answer lists the `RETURN_DESTINATION_REFUSED` action with the operator and reason
