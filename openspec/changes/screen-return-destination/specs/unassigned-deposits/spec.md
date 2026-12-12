## ADDED Requirements

### Requirement: An unassigned deposit's return destination is screened before the return is requested
A return request of an unassigned deposit SHALL have its destination screened by compliance-service on the deposit's Asset, naming the unassigned deposit instead of an Exchange, after the request's own checks (replay, returnable, custody-service's validation) and before anything is recorded, under the reference `<depositId>:RETURN_DESTINATION:U` followed by the first 16 hex characters of the SHA-256 of the key and the address joined by a newline. Any decision but proceed SHALL be answered 400 `CSW-EXC-0049` with the message "The return destination cannot be used; give another address or contact support", logged, and recorded as the operator action `RETURN_DESTINATION_REFUSED` against the unassigned deposit; the deposit SHALL stay as it was and nothing SHALL be published.

#### Scenario: Destination clears
- **WHEN** an operator requests the return of a returnable unassigned deposit and screening answers proceed
- **THEN** the return is requested as before

#### Scenario: Destination refused
- **WHEN** screening answers hold or refuse for the destination
- **THEN** the answer is 400 `CSW-EXC-0049`, the deposit is unchanged, nothing is published, and one `RETURN_DESTINATION_REFUSED` action is recorded with the operator and reason

#### Scenario: Replay not screened
- **WHEN** a request already recorded is sent again with the same key and address
- **THEN** the answer is the deposit as it is and nothing is screened

#### Scenario: Business tests cover both outcomes
- **WHEN** the business tests return an unassigned deposit and an extra deposit, once with a destination screening refuses and once with one it clears
- **THEN** the refused return records the refusal and sends nothing, and the cleared one is sent
