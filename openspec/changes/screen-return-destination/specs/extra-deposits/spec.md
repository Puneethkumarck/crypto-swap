## ADDED Requirements

### Requirement: An extra deposit's return destination is screened before the return is ordered
A return order of an extra deposit SHALL have its destination screened by compliance-service on the deposit's Asset after the order's own checks (replay, returnable, custody-service's validation) and before anything is recorded, under the reference `<exchangeId>:RETURN_DESTINATION:X` followed by the first 16 hex characters of the SHA-256 of the deposit ID, the key and the address joined by newlines. Any decision but proceed SHALL be answered 400 `CSW-EXC-0049` with the message "The return destination cannot be used; give another address or contact support", logged, and recorded as the operator action `RETURN_DESTINATION_REFUSED` against the Exchange; no order SHALL be recorded and nothing SHALL be published.

#### Scenario: Destination clears
- **WHEN** an operator orders the return of a posted extra deposit and screening answers proceed
- **THEN** the return is ordered as before

#### Scenario: Destination refused
- **WHEN** screening answers hold or refuse for the destination
- **THEN** the answer is 400 `CSW-EXC-0049`, the record has no return order, nothing is published, and one `RETURN_DESTINATION_REFUSED` action is recorded with the operator and reason

#### Scenario: Replay not screened
- **WHEN** an order already recorded is sent again with the same key, address and reason
- **THEN** the answer is 200 with the record as it is and nothing is screened

#### Scenario: compliance-service unavailable
- **WHEN** compliance-service gives no answer
- **THEN** the answer is 503 `CSW-EXC-0020` and nothing is recorded
