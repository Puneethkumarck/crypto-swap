## MODIFIED Requirements

### Requirement: The Guest gives a Refund Address with the action secret
exchange-service SHALL answer `POST /v1/guest/exchanges/{exchangeId}/refund-address`, a public route, with a body of the Refund Address and the action secret and a required `Idempotency-Key` header, a random (version 4) UUID as at creation, since the address starts the refund (Architecture standard, Idempotency keys). It SHALL check, in this order: the action secret against the stored hash; whether this key already gave a Refund Address; that a Refund Address is wanted (Stage `REFUND_ADDRESS_MISSING`, or after the move to the holding wallet `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` or one of the three `HOLDING_POSTING_*` Stages (unclaimed-funds), none on file); the address for the Asset sent, through custody-service, as at creation. It SHALL then save the address with the key and answer 200 with the Exchange as the guest read does. A repeat with the same key and address SHALL answer 200 with the Exchange as it is, ask custody-service nothing and publish nothing; the same key with another address SHALL answer 422 with `CSW-EXC-0018`.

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
- **WHEN** the action secret is right and the Exchange is in none of those Stages (`HOLDING_MOVE_FAILED` among them), or a Refund Address is already on file there given with another key
- **THEN** the answer is 409 with `CSW-EXC-0031`, custody-service is not asked, and the Exchange is unchanged

#### Scenario: Unknown Exchange
- **WHEN** the Exchange ID names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: Malformed body
- **WHEN** the Refund Address is blank or longer than 128 characters
- **THEN** the answer is 400 with `CSW-EXC-0001` and the Exchange is unchanged

### Requirement: The Workflow waits for the Refund Address, then refunds
In `REFUND_ADDRESS_MISSING` the Workflow SHALL wait for the Refund Address signal until the holding-move timer fires, and then moves the deposit to the holding wallet and goes on waiting with no deadline, as the Guest's claim does not expire (ADR-0004, unclaimed-funds). On the signal it SHALL request the refund again, now reading the fee estimate: the refund is sent, or the Exchange moves to `REFUND_UNAVAILABLE` or `REFUND_FAILED`, as for an Exchange with a Refund Address at creation, each publishing the Status change to Failed. A refund after a decline or a timeout in Awaiting Approval (exchange-approval) is sent in `UNAPPROVED_REFUND_TRIGGERED` instead, which stays Refund Pending and publishes no Status change; its other ways out are as above. A second signal SHALL change nothing.

#### Scenario: Refund sent once the address is given
- **WHEN** the Workflow of a BTC Exchange in `REFUND_ADDRESS_MISSING` receives the Refund Address signal and custody-service estimates the fee at 0.0001 BTC for a 0.5 BTC deposit
- **THEN** one transfer request is published for 0.4999 BTC to the address given with the reference `{exchangeId}:REFUND_TRIGGERED`, the Exchange is in `REFUND_TRIGGERED` and reads as Failed, and one Status change to Failed is published

#### Scenario: Refunded after the address is given
- **WHEN** that refund is then confirmed and its Posting recorded
- **THEN** the Exchange is in `REFUND_POSTING_COMPLETED`, reads as Refunded, and its cooldown starts

#### Scenario: Nothing to refund once the address is given
- **WHEN** the deposit is no larger than the fee estimate read once the address is given
- **THEN** no transfer request is published, the Exchange is in `REFUND_UNAVAILABLE`, reads as Failed with refund state `NOTHING_TO_REFUND`, and the Workflow completes

#### Scenario: Waiting with no signal
- **WHEN** no Refund Address signal arrives, on Temporal's time-skipping test environment, until one hour before the holding-move timer fires
- **THEN** the Exchange is still in `REFUND_ADDRESS_MISSING`, no move is requested, and the Workflow is still running

#### Scenario: Signal received twice
- **WHEN** the Workflow receives the Refund Address signal twice
- **THEN** one refund is requested

#### Scenario: Other stops still complete
- **WHEN** the refund request ends the Exchange in `REFUND_UNAVAILABLE` or `REFUND_FAILED` before any Refund Address was asked for
- **THEN** the Workflow completes without waiting for a signal

#### Scenario: Refund after a decline sent once the address is given
- **WHEN** the Workflow of an Exchange declined in Awaiting Approval and waiting in `REFUND_ADDRESS_MISSING` receives the Refund Address signal
- **THEN** one transfer request is published with the reference `{exchangeId}:UNAPPROVED_REFUND_TRIGGERED`, the Exchange is in `UNAPPROVED_REFUND_TRIGGERED` and reads as Refund Pending, and no Status change is published

### Requirement: An Exchange waiting for a Refund Address is refunded to the operator's
When the operator sets the Refund Address on an Exchange in Refund Pending that waits for one (Stage `REFUND_ADDRESS_MISSING`, or one of the holding Stages in which a Guest's address is wanted (unclaimed-funds), none on file), exchange-service SHALL tell the Workflow through the outbox in the same transaction, as for a Guest's address, and the Workflow SHALL then request the refund to that address, from the holding wallet once the deposit was moved there.

#### Scenario: Waiting Exchange refunded
- **WHEN** an operator sets a valid Refund Address on an Exchange in `REFUND_ADDRESS_MISSING` with none on file
- **THEN** the answer is 200 with Status `REFUND_PENDING` and that Refund Address, and the Workflow requests a refund to it

#### Scenario: The Guest's form after the operator
- **WHEN** a Guest gives a Refund Address with the action secret after an operator has set one in Refund Pending
- **THEN** the answer is 409 with error code `CSW-EXC-0031` and the operator's address stays on file
