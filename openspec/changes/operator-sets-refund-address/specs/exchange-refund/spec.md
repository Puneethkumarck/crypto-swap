## ADDED Requirements

### Requirement: An operator sets the Refund Address until the refund is requested
`POST /ops/v1/exchanges/{exchangeId}/refund-address` SHALL take an operator's `Idempotency-Key` (3 to 36 visible ASCII characters), a Refund Address and a reason. It SHALL check the address with custody-service for the Asset sent and put it on file in place of any address there. In the change's transaction it SHALL record operator action `SET_REFUND_ADDRESS` against the Exchange, with the reason. It SHALL answer 200 with the Exchange as operators view it.

#### Scenario: Address set before a refund
- **WHEN** operator `ops-alice` sets a valid Refund Address with reason `Guest lost the link` on an Exchange in `AWAITING_DEPOSIT` that has another Refund Address on file
- **THEN** the answer is 200 with the new address as the Refund Address, the Stage is unchanged, no refund is requested, and one operator action `SET_REFUND_ADDRESS` by `ops-alice` with that reason is recorded against the Exchange

#### Scenario: Address not valid for the Asset sent
- **WHEN** an operator sets an address custody-service judges not valid for the Asset sent
- **THEN** the answer is 400 with error code `CSW-EXC-0016`, nothing changes and no operator action is recorded

#### Scenario: custody-service cannot answer
- **WHEN** custody-service gives no answer when the address is checked
- **THEN** the answer is 503 with error code `CSW-EXC-0020` and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** an operator sets a Refund Address for an ID no Exchange has
- **THEN** the answer is 404 with error code `CSW-EXC-0019`

#### Scenario: Invalid request
- **WHEN** an operator sets a Refund Address without an `Idempotency-Key`, with a key of 2 or 37 characters, with a path ID that is not a UUID, or with an address or reason that is missing, blank, longer than its bound (128 and 255) or not well-formed Unicode, or with an address that holds whitespace
- **THEN** the answer is 400 with error code `CSW-EXC-0001` and nothing is recorded

#### Scenario: Without an operator's key
- **WHEN** the route is called without an operator's key
- **THEN** the answer is 401 with error code `CSW-EXC-0002`

#### Scenario: Recording the action fails
- **WHEN** the operator action cannot be written
- **THEN** the Exchange keeps its Refund Address and no refund is requested

### Requirement: An operator's Refund Address is refused once the refund is requested
The operator's Refund Address SHALL be refused with 409 and error code `CSW-EXC-0033`, calling custody-service for nothing and recording nothing, when a refund transfer is recorded, when the Exchange is in Refund Pending with a Refund Address already given (its refund is being requested), when it is Finished or Expired, or when its deposit is no larger than the network fee (`REFUND_UNAVAILABLE`).

#### Scenario: Refund already requested
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `UNAPPROVED_REFUND_TRIGGERED` or Refunded
- **THEN** the answer is 409 with error code `CSW-EXC-0033`, custody-service is not called and nothing is recorded

#### Scenario: Refund of a given address under way
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` whose Guest has already given one
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

#### Scenario: Nothing to refund
- **WHEN** an operator sets a Refund Address on an Exchange that is Finished, Expired, or in `REFUND_UNAVAILABLE`
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

### Requirement: An Exchange waiting for a Refund Address is refunded to the operator's
When the operator sets the Refund Address on an Exchange in Refund Pending that waits for one (Stage `REFUND_ADDRESS_MISSING`, none on file), exchange-service SHALL tell the Workflow through the outbox in the same transaction, as for a Guest's address, and the Workflow SHALL then request the refund to that address.

#### Scenario: Waiting Exchange refunded
- **WHEN** an operator sets a valid Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` with none on file
- **THEN** the answer is 200 with Status `REFUND_PENDING` and that Refund Address, and the Workflow requests a refund to it

#### Scenario: The Guest's form after the operator
- **WHEN** a Guest gives a Refund Address with the action secret after an operator has set one in Refund Pending
- **THEN** the answer is 409 with error code `CSW-EXC-0031` and the operator's address stays on file

### Requirement: An operator's Refund Address changes state once per key
A request posted again with the same `Idempotency-Key`, address and reason for the same Exchange, whether for its latest or an earlier one, SHALL answer 200 with the Exchange as it stands. It SHALL record nothing, publish nothing and call no other service. The same key with another address or reason SHALL be refused with 422 and error code `CSW-EXC-0018`.

#### Scenario: Replayed request
- **WHEN** an operator posts the same Refund Address twice with the same key on an Exchange waiting for one
- **THEN** both answers are 200, one refund is requested and one operator action is recorded

#### Scenario: Key reused with another address
- **WHEN** an operator posts a Refund Address with a key already used on this Exchange but another address
- **THEN** the answer is 422 with error code `CSW-EXC-0018` and nothing changes

### Requirement: Business tests play an operator's Refund Address to the refund
A business test SHALL drive an Exchange with no Refund Address to Refund Pending, set the Refund Address through the Ops Console route with an operator's key, and assert that the refund is requested to that address.

#### Scenario: Refund after the operator's address
- **WHEN** a business test drives an Exchange with no Refund Address to Refund Pending and an operator sets one
- **THEN** the answer is 200 and custody-service receives a refund transfer request to that address
