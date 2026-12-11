## MODIFIED Requirements

### Requirement: The Guest gives a Refund Address with the action secret
exchange-service SHALL answer `POST /v1/guest/exchanges/{exchangeId}/refund-address`, a public route, with a body of the Refund Address and the action secret and a required `Idempotency-Key` header, a random (version 4) UUID as at creation, since the address starts the refund (Architecture standard, Idempotency keys). It SHALL check, in this order: the action secret against the stored hash; whether this key already gave a Refund Address; that a Refund Address is wanted (Stage `REFUND_ADDRESS_MISSING`, or after the move to the holding wallet `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` or one of the three `HOLDING_POSTING_*` Stages (unclaimed-funds), none on file and none held; or, whatever the Stage, while a cooldown deposit of the Exchange waits for a Refund Address and could be told (cooldown-deposit-refund-pending), none on file and none held); the address for the Asset sent, through custody-service, as at creation. It SHALL then save the address with the key and answer 200 with the Exchange as the guest read does; after the move to the holding wallet, or after any move of a deposit of the Exchange (cooldown-deposit-refund-pending), the address SHALL instead be held for an operator with the key (unclaimed-funds), the Workflow not told, and the answer SHALL carry refund state `ADDRESS_HELD`. A repeat with the same key and address SHALL answer 200 with the Exchange as it is, ask custody-service nothing and publish nothing; the same key with another address SHALL answer 422 with `CSW-EXC-0018`.

#### Scenario: Refund Address given
- **WHEN** a Guest posts a valid BTC address and the Exchange's action secret for a BTC Exchange in Refund Pending
- **THEN** the answer is 200 with Status `REFUND_PENDING`, `refund` state `REFUNDING` with no amount, `delayed` false and no Refund Address in the body, and the Exchange holds the address

#### Scenario: Address not valid for the Asset sent
- **WHEN** custody-service judges the posted address not valid for the Asset sent
- **THEN** the answer is 400 with `CSW-EXC-0016`, the Exchange is unchanged and nothing is published

#### Scenario: custody-service unavailable
- **WHEN** custody-service cannot answer the address check
- **THEN** the answer is 503 with `CSW-EXC-0020`, and the Exchange is unchanged

#### Scenario: Retry with the same key
- **WHEN** the Guest's first request saved the address but its answer was lost, and the Guest sends the same address with the same `Idempotency-Key`
- **THEN** the answer is 200 with the Exchange as it is, custody-service is asked once in all, and one refund transfer is requested

#### Scenario: Same key, another address
- **WHEN** a request carries the `Idempotency-Key` of the address on file with another address
- **THEN** the answer is 422 with `CSW-EXC-0018` and the Exchange is unchanged

#### Scenario: No key
- **WHEN** the request carries no `Idempotency-Key`, or one that is not a random UUID
- **THEN** the answer is 400 with `CSW-EXC-0001`, custody-service is not asked, and the Exchange is unchanged

#### Scenario: No Refund Address wanted
- **WHEN** the action secret is right and the Exchange is in none of those Stages (`HOLDING_MOVE_FAILED` among them), or a Refund Address is already on file or held there, given with another key
- **THEN** the answer is 409 with `CSW-EXC-0031`, custody-service is not asked, and the Exchange is unchanged

#### Scenario: Unknown Exchange
- **WHEN** the Exchange ID names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Malformed body
- **WHEN** the Refund Address is blank or longer than 128 characters
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

### Requirement: An operator's Refund Address is refused once the refund is requested
The operator's Refund Address SHALL be refused with 409 and error code `CSW-EXC-0033`, calling custody-service for nothing and recording nothing, when a refund transfer is recorded, when the Exchange is in Refund Pending with a Refund Address already given (its refund is being requested), when it is Finished or Expired, or when its deposit is no larger than the network fee (`REFUND_UNAVAILABLE`), unless a cooldown deposit of the Exchange waits for a Refund Address and could be told (cooldown-deposit-refund-pending), with none on file.

#### Scenario: Refund already requested
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_TRIGGERED`, `REFUND_COMPLETED`, `UNAPPROVED_REFUND_TRIGGERED` or Refunded
- **THEN** the answer is 409 with error code `CSW-EXC-0033`, custody-service is not called and nothing is recorded

#### Scenario: Refund of a given address under way
- **WHEN** an operator sets a Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` whose Guest has already given one
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

#### Scenario: Nothing to refund
- **WHEN** an operator sets a Refund Address on an Exchange that is Finished, Expired, or in `REFUND_UNAVAILABLE`, with no cooldown deposit waiting for one
- **THEN** the answer is 409 with error code `CSW-EXC-0033` and nothing changes

#### Scenario: Finished Exchange with a deposit waiting
- **WHEN** an operator sets a Refund Address on a Finished Exchange with a cooldown deposit in `REFUND_ADDRESS_MISSING`
- **THEN** the answer is 200, the address is on file, and the deposit's return to it is requested
