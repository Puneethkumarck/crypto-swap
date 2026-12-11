# unclaimed-funds Specification

## Purpose

An unclaimed deposit, one waiting in Refund Pending with no Refund Address, moves to the single holding wallet after a configured delay, so its Deposit Address goes back to the pool, while the Guest's claim on it never expires (ADR-0004, #34).

## Requirements

### Requirement: The holding move is a Workflow timer
While the Workflow waits in `REFUND_ADDRESS_MISSING` for a Refund Address, it SHALL also wait on a durable timer that fires at the time the Exchange entered `REFUND_ADDRESS_MISSING` plus the configured holding-move delay. An Activity SHALL answer that time from the Exchange record. The Refund Address signal before the timer SHALL refund the deposit as today, with no move.

#### Scenario: Timer fires after the delay
- **WHEN** an Exchange entered `REFUND_ADDRESS_MISSING` at 10:00 with a holding-move delay of 7 days and no Refund Address signal arrives, on Temporal's time-skipping test environment
- **THEN** the move is asked for 7 days after 10:00, and not one hour before

#### Scenario: Address given before the timer
- **WHEN** the Refund Address signal arrives 3 days after the Exchange entered `REFUND_ADDRESS_MISSING`
- **THEN** the refund is requested from the Deposit Address as before and no move is asked for

### Requirement: The holding-move delay is configuration
exchange-service SHALL read the holding-move delay from `application.exchange.holding-move-delay`, set by `EXCHANGE_HOLDING_MOVE_DELAY`, 7 days by default, and SHALL refuse to start when it is not positive.

#### Scenario: Default delay
- **WHEN** exchange-service starts with no `EXCHANGE_HOLDING_MOVE_DELAY`
- **THEN** the holding-move delay is 7 days

#### Scenario: Delay not positive
- **WHEN** exchange-service starts with a holding-move delay of zero
- **THEN** start-up fails with "The holding-move delay must be positive"

### Requirement: The move is decided from the Exchange record when the timer fires
When the timer fires, an Activity SHALL decide from the Exchange record. A Refund Address on file, given by a signal not yet received, SHALL be refunded from the Deposit Address as today, with no move. With none, for BTC and ETH it SHALL read custody-service's network-fee estimate for the Asset sent, outside any transaction, as the refund's request does (ADR-0024); USDT and USDC SHALL read none.

#### Scenario: Address on file when the timer fires
- **WHEN** the timer fires for an Exchange whose Guest's Refund Address committed before the Workflow received its signal
- **THEN** no move is requested and the refund is requested to that address from the Deposit Address

#### Scenario: Token read no fee
- **WHEN** the timer fires for a USDT Exchange with no Refund Address on file
- **THEN** custody-service is not asked for a fee estimate

### Requirement: The deposit is moved to the holding wallet less the move's fee
With no Refund Address on file and a deposit larger than twice the fee estimate (the move's and the later refund's), the Activity SHALL, in one transaction through the outbox, move the Exchange to `HOLDING_MOVE_TRIGGERED` (Refund Pending, no Status change), keep its copy of the move, and publish custody-service's `MOVE_TO_HOLDING` request, keyed by the Exchange ID, for the deposit less the fee estimate (USDT and USDC whole).

#### Scenario: BTC deposit moved
- **WHEN** the timer fires for a BTC Exchange with a 0.5 BTC deposit, no Refund Address on file, and custody-service estimates the fee at 0.0001 BTC
- **THEN** one transfer request with purpose `MOVE_TO_HOLDING`, no destination address, 0.4999 BTC and reference `{exchangeId}:HOLDING_MOVE_TRIGGERED` is published, the Exchange is in `HOLDING_MOVE_TRIGGERED`, reads Refund Pending with refund state `NO_REFUND_ADDRESS` and `delayed` false, and no Status change is published

#### Scenario: Token deposit moved whole
- **WHEN** the timer fires for a USDT Exchange with a 100 USDT deposit and no Refund Address on file
- **THEN** one transfer request with purpose `MOVE_TO_HOLDING` for 100 USDT is published

#### Scenario: Activity run twice
- **WHEN** the Activity that requests the move runs again for an Exchange in `HOLDING_MOVE_TRIGGERED`
- **THEN** the Exchange and the outbox are as after its first run, custody-service is not asked for a fee estimate, and it answers the same wait

### Requirement: A deposit too small to move leaves nothing to refund
When the deposit is no larger than twice the fee estimate, the Activity SHALL move nothing: the Exchange SHALL move to `REFUND_UNAVAILABLE`, read as Failed with refund state `NOTHING_TO_REFUND`, publish the Status change to Failed, and log at INFO. Its Deposit Address cooldown SHALL then start and the address be released (deposit-address-cooldown); what is left on the address stays in the Ledger as owed to the Guest.

#### Scenario: Deposit no larger than both fees
- **WHEN** the timer fires for a BTC Exchange with a 0.0002 BTC deposit, no Refund Address, and a fee estimate of 0.0001 BTC
- **THEN** no transfer request is published, the Exchange is in `REFUND_UNAVAILABLE`, reads Failed with refund state `NOTHING_TO_REFUND`, one Status change to Failed is published, and its cooldown starts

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

### Requirement: The move is recorded in the Ledger as owed to the Guest
Once the move is confirmed, an Activity SHALL move the Exchange to `HOLDING_POSTING_TRIGGERED` and publish ledger-service's Posting request `{exchangeId}:HOLDING_POSTING_TRIGGERED`: `HOLDING_WALLET` debit and `CUSTODY` credit of the amount moved, `OWED_TO_GUESTS` debit and `NETWORK_FEES` credit of the fee withheld, and `NETWORK_FEES` debit and `CUSTODY` credit of the fee reported, in its Asset; zero figures left out.

#### Scenario: Move Posting requested
- **WHEN** a 0.5 BTC deposit's move of 0.4999 BTC is confirmed with a fee of 0.00009 BTC
- **THEN** one Posting request is published with `HOLDING_WALLET` debit 0.4999, `CUSTODY` credit 0.4999, `OWED_TO_GUESTS` debit 0.0001, `NETWORK_FEES` credit 0.0001, `NETWORK_FEES` debit 0.00009 and `CUSTODY` credit 0.00009, all in BTC

#### Scenario: Token move Posting
- **WHEN** a 100 USDT move is confirmed with a fee of 0.002 ETH
- **THEN** the Posting request holds `HOLDING_WALLET` debit and `CUSTODY` credit of 100 USDT and `NETWORK_FEES` debit and `CUSTODY` credit of 0.002 ETH, and no `OWED_TO_GUESTS` entry

### Requirement: The move Posting's result is applied with a timeout
ledger-service's result SHALL be applied once: recorded moves the Exchange to `HOLDING_POSTING_COMPLETED`; refused moves it to `HOLDING_POSTING_FAILED` and logs at ERROR for an operator. Past the Posting timeout with no result the Exchange SHALL move to `HOLDING_POSTING_FAILED` at ERROR, and a late recorded result SHALL complete it. Either way the coins are in the holding wallet, so the Exchange reads Refund Pending with `delayed` false and goes on as below.

#### Scenario: Posting recorded
- **WHEN** ledger-service records the move's Posting
- **THEN** the Exchange is in `HOLDING_POSTING_COMPLETED` and its cooldown starts

#### Scenario: Posting refused
- **WHEN** ledger-service refuses the move's Posting
- **THEN** the Exchange is in `HOLDING_POSTING_FAILED` with `delayed` false, an ERROR line names the reference, and its cooldown starts

### Requirement: The Deposit Address is released once the deposit is moved
Once the move Posting's result is applied, the Workflow SHALL start the Deposit Address cooldown and release the address when it ends (deposit-address-cooldown), while it goes on waiting for the Refund Address with no deadline. The Workflow SHALL complete only once the cooldown has settled and, if a Refund Address was given, its refund is recorded or stopped.

#### Scenario: Address released with no claim
- **WHEN** the move's Posting is recorded and the cooldown of 7 days passes with no Refund Address and no other transfer, on Temporal's time-skipping test environment
- **THEN** the release is published once, the Exchange stays in `HOLDING_POSTING_COMPLETED`, and the Workflow is still running

#### Scenario: Claim after the release
- **WHEN** the Refund Address signal arrives 30 days after the address was released
- **THEN** the refund from the holding wallet is requested and no second cooldown starts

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

### Requirement: A claim after the move is refunded from the holding wallet
On the Refund Address signal after the move's Posting result, the refund's Activity SHALL read the fee estimate for BTC and ETH and request `REFUND_FROM_HOLDING` of the amount moved less it to the Refund Address, moving the Exchange to `HOLDING_REFUND_TRIGGERED` (Refund Pending, no Status change). An amount moved no larger than the fee SHALL end in `REFUND_UNAVAILABLE`, and a fee read failed for good in `REFUND_FAILED`, each publishing the Status change to Failed.

#### Scenario: Refund from the holding wallet
- **WHEN** a Refund Address is given for an Exchange whose 0.4999 BTC is in the holding wallet and the fee estimate is 0.0001 BTC
- **THEN** one transfer request with purpose `REFUND_FROM_HOLDING` for 0.4998 BTC to that address and reference `{exchangeId}:HOLDING_REFUND_TRIGGERED` is published, the Exchange is in `HOLDING_REFUND_TRIGGERED` and reads Refund Pending, and no Status change is published

#### Scenario: Nothing left to refund after the move
- **WHEN** a Refund Address is given for an Exchange whose 0.0001 BTC is in the holding wallet and the fee estimate is 0.0001 BTC
- **THEN** no transfer request is published, the Exchange is in `REFUND_UNAVAILABLE`, reads Failed with refund state `NOTHING_TO_REFUND`, and one Status change to Failed is published

#### Scenario: Request run twice
- **WHEN** the Activity that requests the refund from the holding wallet runs again
- **THEN** the Exchange and the outbox are as after its first run

### Requirement: The refund from the holding wallet completes as any refund and is posted against the holding wallet
The refund's result, timeout and Posting SHALL follow exchange-refund: confirmed moves it to Refunded (`REFUND_COMPLETED`, publishing the Status change), failed or timed out to `REFUND_FAILED` for an operator. Its Posting SHALL hold `OWED_TO_GUESTS` debit of the amount moved, `HOLDING_WALLET` credit of the amount sent, `NETWORK_FEES` credit of the fee withheld, and `NETWORK_FEES` debit and `HOLDING_WALLET` credit of the fee reported. No second cooldown SHALL start.

#### Scenario: Refunded from the holding wallet
- **WHEN** custody-service confirms the 0.4998 BTC refund from the holding wallet with a fee of 0.00008 BTC
- **THEN** the Exchange is Refunded, one Status change to Refunded is published, and the Posting request holds `OWED_TO_GUESTS` debit 0.4999, `HOLDING_WALLET` credit 0.4998, `NETWORK_FEES` credit 0.0001, `NETWORK_FEES` debit 0.00008 and `HOLDING_WALLET` credit 0.00008, all in BTC

#### Scenario: Ledger nets to zero for the Guest
- **WHEN** the deposit, move and refund Postings of one Exchange are summed
- **THEN** `OWED_TO_GUESTS` for that Exchange is zero

### Requirement: Business tests play the holding move and a later claim
A business test SHALL drive an Exchange with no Refund Address to Refund Pending, let a short holding-move delay pass, play custody-service's move result and ledger-service's Posting result as Kafka events, see the release published once the cooldown ends, then give a Refund Address with the action secret, see it held, have an operator release it, and play the refund from the holding wallet to Refunded. A second business test SHALL give a late Refund Address, have an operator refuse it, and see the Exchange wait for a Refund Address again with no refund requested.

#### Scenario: Refund Pending through to the holding wallet and a later claim
- **WHEN** the business test runs
- **THEN** the guest read answers `ADDRESS_HELD` before the release, custody-service received one `MOVE_TO_HOLDING` request and one `REFUND_FROM_HOLDING` request, ledger-service received the move's and the refund's Posting requests, the release was published once, and the guest read answers Refunded

#### Scenario: A late address refused
- **WHEN** the business test gives a Refund Address after the move and an operator refuses it
- **THEN** the guest read answers refund state `NO_REFUND_ADDRESS`, custody-service received no `REFUND_FROM_HOLDING` request, and a new Refund Address from the Guest is held again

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

### Requirement: Business tests release and refuse a late Refund Address
The business tests SHALL post both decisions to the Ops Console route with an operator's key, as the other operator business tests do (the Ops Console routes have no `-client` methods), and compare an error answer's status and `ApiError` whole.

#### Scenario: Release and refusal through the Ops Console route
- **WHEN** the holding-wallet business tests release one late address and refuse another
- **THEN** both decisions answer 200, and a release of an address no longer held answers 409 with `CSW-EXC-0039`

### Requirement: An address for a stopped move is refunded from the Deposit Address
In `HOLDING_MOVE_FAILED`, once a Refund Address is on file (released or set by an operator), the Workflow SHALL request the refund from the Deposit Address, as before a move (exchange-refund), when the move failed or was never requested: the coins never moved. While the move has no result, the refund SHALL wait for it; a late completed move SHALL lead to the refund from the holding wallet.

#### Scenario: Refund from the Deposit Address after a failed move
- **WHEN** the move of a 0.5 BTC deposit failed, an operator sets Refund Address `bc1qops`, and the fee estimate is 0.0001 BTC
- **THEN** the Exchange moves to `REFUND_TRIGGERED` and custody-service is sent a `REFUND` of 0.4999 BTC to `bc1qops` under `{exchangeId}:REFUND_TRIGGERED`, and no `REFUND_FROM_HOLDING`

#### Scenario: Address while the move has no result
- **WHEN** the move timed out with no result, an operator sets a Refund Address, and the move is later reported completed
- **THEN** no refund is requested until the move's result arrives, and then the refund from the holding wallet is requested once the move's Posting result is applied
