## MODIFIED Requirements

### Requirement: The claim on a moved deposit does not expire
A Refund Address SHALL be wanted, from the Guest with the action secret or an emailed token and from an operator (#42), in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and the three `HOLDING_POSTING_*` Stages while none is on file and none is held, as in `REFUND_ADDRESS_MISSING`; the guest read SHALL answer refund state `NO_REFUND_ADDRESS` there. A Guest's Refund Address given in those Stages SHALL be checked as any Refund Address is and recorded as held: it SHALL NOT become the Exchange's Refund Address, the Workflow SHALL NOT be told, the guest read SHALL answer refund state `ADDRESS_HELD`, and an ERROR line SHALL say the Exchange waits for an operator. While an address is held, a Guest's other address SHALL be refused with 409 `CSW-EXC-0031`, and the same address under the same `Idempotency-Key` SHALL be answered 200 with nothing changed. A Guest's Refund Address given in `REFUND_ADDRESS_MISSING`, before the move, SHALL be refunded as today. An operator's Refund Address (#42) SHALL NOT be held: it SHALL replace a held address, become the Exchange's Refund Address and tell the Workflow. In `HOLDING_MOVE_FAILED` none SHALL be wanted while an operator is waited for: the Guest's SHALL be refused with 409 `CSW-EXC-0031` and an operator's with 409 `CSW-EXC-0033`, as no Workflow would be told of it.

#### Scenario: Guest gives an address after the move
- **WHEN** a Guest gives a valid Refund Address `bc1qlate` with the action secret to an Exchange in `HOLDING_POSTING_COMPLETED`
- **THEN** the answer is 200 with refund state `ADDRESS_HELD`, the Exchange stays Refund Pending with no Refund Address on file, the Workflow is not told, and no refund is requested

#### Scenario: Address given while the move is in flight
- **WHEN** the Guest gives a Refund Address while the Exchange is in `HOLDING_MOVE_TRIGGERED`
- **THEN** the answer is 200 with refund state `ADDRESS_HELD`, and no refund is requested once the move's Posting result is applied

#### Scenario: Address given before the move
- **WHEN** a Guest gives a valid Refund Address to an Exchange in `REFUND_ADDRESS_MISSING`
- **THEN** the address is saved, the Workflow is told through the outbox, and the deposit is refunded with no move, as today

#### Scenario: Another address while one is held
- **WHEN** the Guest gives `bc1qother` to an Exchange holding `bc1qlate`
- **THEN** the answer is 409 with `CSW-EXC-0031` and `bc1qlate` stays held

#### Scenario: Held address given again
- **WHEN** the Guest posts `bc1qlate` under the same `Idempotency-Key` again while it is held
- **THEN** the answer is 200 with refund state `ADDRESS_HELD` and nothing changes

#### Scenario: Operator sets an address over a held one
- **WHEN** an operator sets Refund Address `bc1qops` on an Exchange in `HOLDING_POSTING_COMPLETED` holding `bc1qlate`
- **THEN** the answer is 200, `bc1qops` is the Exchange's Refund Address, no address is held, and the Workflow is told through the outbox

#### Scenario: Not wanted while the move waits for an operator
- **WHEN** a Guest gives a Refund Address to an Exchange in `HOLDING_MOVE_FAILED`
- **THEN** the answer is 409 with `CSW-EXC-0031`

#### Scenario: Operator refused while the move waits for an operator
- **WHEN** an operator sets a Refund Address on an Exchange in `HOLDING_MOVE_FAILED`
- **THEN** the answer is 409 with `CSW-EXC-0033` and nothing changes

#### Scenario: Operator sets an address after the move
- **WHEN** an operator sets a Refund Address on an Exchange in `HOLDING_POSTING_FAILED` with none on file
- **THEN** the answer is 200 and the Workflow requests the refund from the holding wallet

### Requirement: Business tests play the holding move and a later claim
A business test SHALL drive an Exchange with no Refund Address to Refund Pending, let a short holding-move delay pass, play custody-service's move result and ledger-service's Posting result as Kafka events, see the release published once the cooldown ends, then give a Refund Address with the action secret, see it held, have an operator release it, and play the refund from the holding wallet to Refunded. A second business test SHALL give a late Refund Address, have an operator refuse it, and see the Exchange wait for a Refund Address again with no refund requested.

#### Scenario: Refund Pending through to the holding wallet and a later claim
- **WHEN** the business test runs
- **THEN** the guest read answers `ADDRESS_HELD` before the release, custody-service received one `MOVE_TO_HOLDING` request and one `REFUND_FROM_HOLDING` request, ledger-service received the move's and the refund's Posting requests, the release was published once, and the guest read answers Refunded

#### Scenario: A late address refused
- **WHEN** the business test gives a Refund Address after the move and an operator refuses it
- **THEN** the guest read answers refund state `NO_REFUND_ADDRESS`, custody-service received no `REFUND_FROM_HOLDING` request, and a new Refund Address from the Guest is held again

## ADDED Requirements

### Requirement: An operator releases or refuses a held late Refund Address
`POST /ops/v1/exchanges/{exchangeId}/held-refund-address` SHALL take an operator's decision on a Refund Address held after the move to the holding wallet. It needs an operator's key (ops-console-access), the `Idempotency-Key` header, and a body of an `outcome` (`RELEASE` or `REFUSE`), the `refundAddress` decided (as a Refund Address is checked for form: not blank, at most 128 characters, no whitespace) and a `reason` (not blank, at most 255 characters, well-formed Unicode). It SHALL answer 200 with the Exchange as `GET /ops/v1/exchanges/{exchangeId}` shows it. `RELEASE` SHALL make the held address the Exchange's Refund Address and tell the Workflow through the outbox, which then refunds from the holding wallet. `REFUSE` SHALL drop the held address and the Guest's `Idempotency-Key` for it, so the Exchange waits for a Refund Address again. The decision, the change and the operator action SHALL be written in one transaction (ADR-0026). Each decision SHALL be kept with its key: the same key and body again SHALL answer 200 with the Exchange as it stands and change nothing, and the same key with another body SHALL answer 422 `CSW-EXC-0018`. With no address held in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` or a `HOLDING_POSTING_*` Stage, or a held address other than the one named, it SHALL answer 409 `CSW-EXC-0039` and change nothing.

#### Scenario: Release
- **WHEN** operator `ops-alice` posts `RELEASE` of `bc1qlate` with reason `Ownership checked` and `Idempotency-Key: held-1` for an Exchange in `HOLDING_POSTING_COMPLETED` holding `bc1qlate`
- **THEN** the answer is 200 with Refund Address `bc1qlate` and no held address, and the Workflow is told through the outbox

#### Scenario: Refuse
- **WHEN** an operator posts `REFUSE` of `bc1qlate` for an Exchange holding it
- **THEN** the answer is 200 with no Refund Address and no held address, nothing is published, and the guest read answers refund state `NO_REFUND_ADDRESS`

#### Scenario: A new address after a refusal
- **WHEN** after the refusal the Guest gives `bc1qlate` again under the same `Idempotency-Key`
- **THEN** the answer is 200 and `bc1qlate` is held again

#### Scenario: Released while the move is in flight
- **WHEN** an operator releases a held address on an Exchange in `HOLDING_MOVE_TRIGGERED`
- **THEN** the refund from the holding wallet is requested once the move's Posting result is applied

#### Scenario: Decision replayed
- **WHEN** the operator posts the same decision under `Idempotency-Key: held-1` again, after the release
- **THEN** the answer is 200, nothing is published again, and one operator action is recorded

#### Scenario: Key reused for another decision
- **WHEN** an operator posts `REFUSE` under `Idempotency-Key: held-1`, used for a release
- **THEN** the answer is 422 with `CSW-EXC-0018`

#### Scenario: Another address held
- **WHEN** an operator posts `RELEASE` of `bc1qlate` for an Exchange now holding `bc1qother`
- **THEN** the answer is 409 with `CSW-EXC-0039` and nothing changes

#### Scenario: Nothing held
- **WHEN** an operator posts a decision for an Exchange holding no address, in `REFUND_ADDRESS_MISSING`, `HOLDING_POSTING_COMPLETED` with none held, `HOLDING_MOVE_FAILED`, or `VENUE_RETURN_ADDRESS_MISSING` (released by a `RETURN` order instead)
- **THEN** the answer is 409 with `CSW-EXC-0039`, nothing is published and no operator action is recorded

#### Scenario: Invalid request
- **WHEN** the body has no `outcome`, a blank or over-long `refundAddress` or `reason`, or a `reason` that is not well-formed Unicode, or the `Idempotency-Key` header is missing
- **THEN** the answer is 400 with `CSW-EXC-0001` and nothing changes

#### Scenario: Unknown Exchange
- **WHEN** the Exchange ID names no Exchange
- **THEN** the answer is 404 with `CSW-EXC-0019`

#### Scenario: No operator key
- **WHEN** the request carries no operator key
- **THEN** the answer is 401 with `CSW-EXC-0002`

#### Scenario: Audit write fails
- **WHEN** the operator action cannot be recorded
- **THEN** the decision is rolled back: the address stays held and nothing is published

### Requirement: Business tests release and refuse a late Refund Address
The business tests SHALL post both decisions to the Ops Console route with an operator's key, as the other operator business tests do (the Ops Console routes have no `-client` methods), and compare an error answer's status and `ApiError` whole.

#### Scenario: Release and refusal through the Ops Console route
- **WHEN** the holding-wallet business tests release one late address and refuse another
- **THEN** both decisions answer 200, and a release of an address no longer held answers 409 with `CSW-EXC-0039`
