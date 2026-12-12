## ADDED Requirements

### Requirement: An address screening names an Exchange or an unassigned deposit
`POST /internal/v1/screenings/recipient-address` SHALL take exactly one of `exchangeId` and `unassignedDepositId`, and answer 400 when both or neither are given. The decision SHALL echo the one given. A screening that names an unassigned deposit SHALL be recorded under that deposit and its reference, and SHALL NOT appear in any Exchange's compliance record. A reference on record for another subject, Asset or address SHALL be answered 422 `CSW-CMP-0008` with nothing screened.

#### Scenario: Screening for an unassigned deposit
- **WHEN** exchange-service screens an address with an `unassignedDepositId`, a reference and no `exchangeId`
- **THEN** the address is screened, the result is recorded under the deposit and the reference, and the answer echoes the `unassignedDepositId` with the decision

#### Scenario: Both or neither subject
- **WHEN** a request gives both `exchangeId` and `unassignedDepositId`, or neither
- **THEN** the answer is 400 and nothing is screened

#### Scenario: Reference reused for another subject
- **WHEN** a reference on record for one unassigned deposit is sent for another deposit or an Exchange
- **THEN** the answer is 422 `CSW-CMP-0008` and nothing is screened
