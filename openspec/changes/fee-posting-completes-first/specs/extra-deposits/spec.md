## ADDED Requirements

### Requirement: A refused fee Posting is recorded before a return, a close or a drop moves the record on
An extra deposit in `RETURN_FEE_POSTING_FAILED` SHALL NOT count as posted with no return in flight. A return order or a close SHALL be answered 409 `CSW-EXC-0040` until the fee Posting is recorded, and the operator's retry (`…:FEE:{attempt}:{n}`) SHALL stay offered, a drop recorded since included. A drop SHALL be recorded on such a record, and its reversing Posting SHALL be requested once the fee Posting is recorded.

#### Scenario: Return or close while the fee Posting is refused
- **WHEN** an operator orders a return, or a close, of a record in `RETURN_FEE_POSTING_FAILED`
- **THEN** the answer is 409 `CSW-EXC-0040`, nothing is published, and no operator action is recorded

#### Scenario: Return once the retried fee Posting is recorded
- **WHEN** an operator retries the fee Posting and ledger-service answers `POSTED`
- **THEN** the record is `RETURN_FEE_POSTING_COMPLETED`, and a return order is accepted under `…:RETURN:2`

#### Scenario: Dropped while the fee Posting is refused
- **WHEN** custody-service drops the transfer of a record in `RETURN_FEE_POSTING_FAILED`
- **THEN** the drop is recorded, no reversing Posting is requested, and a retry is still offered. Once the retried fee Posting is recorded, the reversing Posting (`…:DROPPED:1`) is requested

#### Scenario: Business test of a drop while the fee Posting is refused
- **WHEN** a business test fails an extra deposit's return with a network fee, refuses its fee Posting, drops the transfer, retries the fee Posting and answers `POSTED`
- **THEN** the reversing Posting request is published under `…:DROPPED:1`, and after its `POSTED` the record is `DROP_POSTING_COMPLETED`
