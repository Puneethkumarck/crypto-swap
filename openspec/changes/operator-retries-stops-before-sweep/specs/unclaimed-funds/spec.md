## MODIFIED Requirements

### Requirement: The move's fee read is retried within a bound, then the Exchange stops for an operator
A refusal or an unusable answer from custody-service's fee estimate SHALL not be retried; any other failure SHALL be tried at most 10 times. Past that, unless an earlier attempt requested the move, the Exchange SHALL stop in `HOLDING_MOVE_FAILED` with no move transfer, read Refund Pending with `delayed` true, and log at ERROR for an operator; the Workflow SHALL wait for an operator's retry or a Refund Address (exchange-operator-recovery).

#### Scenario: Fee estimate unavailable
- **WHEN** custody-service answers the fee estimate with 503 on every try while the move is requested
- **THEN** it is tried 10 times, no transfer request is published, the Exchange is in `HOLDING_MOVE_FAILED` with `delayed` true, an ERROR line names the Exchange ID, and the Workflow is still running

#### Scenario: Move requested by an earlier attempt
- **WHEN** the move's request fails for good after an earlier attempt of it committed
- **THEN** the Exchange stays in `HOLDING_MOVE_TRIGGERED` and the Workflow waits for the move's result

### Requirement: The move's result is applied once, with a timeout, then an operator
custody-service's result for the move SHALL be applied once, with no Status change: completed records the hash and fee on the Exchange's copy and moves it to `HOLDING_MOVE_COMPLETED`; failed records it and moves it to `HOLDING_MOVE_FAILED` (`delayed` true) at ERROR, where the Workflow waits for an operator's retry or a Refund Address. Past the refund timeout (`EXCHANGE_REFUND_TIMEOUT`) it SHALL move to `HOLDING_MOVE_FAILED` at ERROR and keep waiting; a late result is still applied.

#### Scenario: Move confirmed
- **WHEN** custody-service reports the move completed with hash `0xabc` and a fee of 0.00009 BTC
- **THEN** the Exchange is in `HOLDING_MOVE_COMPLETED` and its move records `0xabc` and the fee

#### Scenario: Move failed
- **WHEN** custody-service reports the move failed
- **THEN** the Exchange is in `HOLDING_MOVE_FAILED`, reads Refund Pending with `delayed` true, an ERROR line names the Exchange ID and the reference, and the Workflow is still running

#### Scenario: Late result after the timeout
- **WHEN** no result arrives within the refund timeout and the move is later reported completed
- **THEN** the Exchange moves to `HOLDING_MOVE_FAILED` at the timeout and to `HOLDING_MOVE_COMPLETED` when the result arrives

#### Scenario: Result applied twice
- **WHEN** the Activity that applies the move's result, or the one that records its timeout, runs again
- **THEN** the Exchange is as after its first run

### Requirement: The claim on a moved deposit does not expire
A Refund Address SHALL be wanted, from the Guest with the action secret or an emailed token and from an operator (#42), in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED` and the three `HOLDING_POSTING_*` Stages while none is on file and none is held, as in `REFUND_ADDRESS_MISSING`; the guest read SHALL answer refund state `NO_REFUND_ADDRESS` there. A Guest's Refund Address given in those Stages SHALL be checked as any Refund Address is and recorded as held: it SHALL NOT become the Exchange's Refund Address, the Workflow SHALL NOT be told, the guest read SHALL answer refund state `ADDRESS_HELD`, and an ERROR line SHALL say the Exchange waits for an operator. While an address is held, a Guest's other address SHALL be refused with 409 `CSW-EXC-0031`, and the same address under the same `Idempotency-Key` SHALL be answered 200 with nothing changed. A Guest's Refund Address given in `REFUND_ADDRESS_MISSING`, before the move, SHALL be refunded as today. An operator's Refund Address (#42) SHALL NOT be held: it SHALL replace a held address, become the Exchange's Refund Address and tell the Workflow. In `HOLDING_MOVE_FAILED` a Guest's Refund Address SHALL be refused with 409 `CSW-EXC-0031`, as the Exchange waits for an operator; an operator's SHALL be taken while none is on file, as in the Stages above, and SHALL lead to the refund from the Deposit Address (exchange-operator-recovery).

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
- **WHEN** an operator sets a Refund Address on an Exchange in `HOLDING_MOVE_FAILED` that already has one on file, its move still without a result
- **THEN** the answer is 409 with `CSW-EXC-0033` and nothing changes

#### Scenario: Operator sets an address while the move waits for an operator
- **WHEN** an operator sets Refund Address `bc1qops` on an Exchange in `HOLDING_MOVE_FAILED` with none on file, holding `bc1qlate`
- **THEN** the answer is 200, `bc1qops` is the Exchange's Refund Address, no address is held, and the Workflow is told through the outbox

#### Scenario: Operator sets an address after the move
- **WHEN** an operator sets a Refund Address on an Exchange in `HOLDING_POSTING_FAILED` with none on file
- **THEN** the answer is 200 and the Workflow requests the refund from the holding wallet

### Requirement: An operator releases or refuses a held late Refund Address
`POST /ops/v1/exchanges/{exchangeId}/held-refund-address` SHALL take an operator's decision on a Refund Address held after the move to the holding wallet was requested. It needs an operator's key (ops-console-access), the `Idempotency-Key` header, and a body of an `outcome` (`RELEASE` or `REFUSE`), the `refundAddress` decided (as a Refund Address is checked for form: not blank, at most 128 characters, no whitespace) and a `reason` (not blank, at most 255 characters, well-formed Unicode). It SHALL answer 200 with the Exchange as `GET /ops/v1/exchanges/{exchangeId}` shows it. `RELEASE` SHALL make the held address the Exchange's Refund Address and tell the Workflow through the outbox, which then refunds from the holding wallet, or, in `HOLDING_MOVE_FAILED`, from the Deposit Address (exchange-operator-recovery). `REFUSE` SHALL drop the held address and the Guest's `Idempotency-Key` for it, so the Exchange waits for a Refund Address again, or, in `HOLDING_MOVE_FAILED`, for the operator's retry of the move. The decision, the change and the operator action SHALL be written in one transaction (ADR-0026). Each decision SHALL be kept with its key: the same key and body again SHALL answer 200 with the Exchange as it stands and change nothing, and the same key with another body SHALL answer 422 `CSW-EXC-0018`. With no address held in `HOLDING_MOVE_TRIGGERED`, `HOLDING_MOVE_COMPLETED`, `HOLDING_MOVE_FAILED` or a `HOLDING_POSTING_*` Stage, or a held address other than the one named, it SHALL answer 409 `CSW-EXC-0039` and change nothing.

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

#### Scenario: Released after the move failed
- **WHEN** an operator releases `bc1qlate` held on an Exchange in `HOLDING_MOVE_FAILED` whose move failed
- **THEN** the answer is 200, the Workflow is told through the outbox, and the refund is requested from the Deposit Address

#### Scenario: Refused after the move failed
- **WHEN** an operator refuses `bc1qlate` held on an Exchange in `HOLDING_MOVE_FAILED`
- **THEN** the answer is 200, nothing is published, no refund is requested, the guest read no longer answers `ADDRESS_HELD`, and the Exchange waits for the operator's retry of the move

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
- **WHEN** an operator posts a decision for an Exchange holding no address, in `REFUND_ADDRESS_MISSING`, `HOLDING_POSTING_COMPLETED` with none held, `HOLDING_MOVE_FAILED` with none held, or `VENUE_RETURN_ADDRESS_MISSING` (released by a `RETURN` order instead)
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

## ADDED Requirements

### Requirement: An address for a stopped move is refunded from the Deposit Address
In `HOLDING_MOVE_FAILED`, once a Refund Address is on file (released or set by an operator), the Workflow SHALL request the refund from the Deposit Address, as before a move (exchange-refund), when the move failed or was never requested: the coins never moved. While the move has no result, the refund SHALL wait for it; a late completed move SHALL lead to the refund from the holding wallet.

#### Scenario: Refund from the Deposit Address after a failed move
- **WHEN** the move of a 0.5 BTC deposit failed, an operator sets Refund Address `bc1qops`, and the fee estimate is 0.0001 BTC
- **THEN** the Exchange moves to `REFUND_TRIGGERED` and custody-service is sent a `REFUND` of 0.4999 BTC to `bc1qops` under `{exchangeId}:REFUND_TRIGGERED`, and no `REFUND_FROM_HOLDING`

#### Scenario: Address while the move has no result
- **WHEN** the move timed out with no result, an operator sets a Refund Address, and the move is later reported completed
- **THEN** no refund is requested until the move's result arrives, and then the refund from the holding wallet is requested once the move's Posting result is applied
